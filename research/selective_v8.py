"""Frozen paired internal evaluation: official VN cm.dev only; no cm.eval access."""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import json
import pickle
import sqlite3
import zipfile

import numpy as np
from threadpoolctl import threadpool_limits
from api.quality import quality_flags
from api.robust import CACHE
from research.features_v7 import extract, decode, transform, select
from research.routed_v7 import ROOT, OUT, sha, train, stats, bootstrap, rate_ci, dump
from research.uncertainty_v7 import predict

MODES=("clean","snr20","ulaw","short")
MODELS={"v6":slice(0,60),"v7":slice(0,164)}


def avg(values):
    return float(np.mean(values)) if len(values) else None


def reliability(y,p):
    if not len(y):
        return dict(brier=None,ece10=None,bins=[])
    bins=[]
    errors=[]
    index=np.minimum((p*10).astype(int),9)
    for i in range(10):
        mask=index==i
        if mask.any():
            bins.append([i,int(mask.sum()),avg(p[mask]),avg(y[mask])])
            errors.append(abs((p[mask]-y[mask]).sum()))
    return dict(brier=avg((p-y)**2),ece10=float(sum(errors)/len(y)),bins=bins)


def summarize(y,p,bad):
    if not np.isfinite(p).all() or (p<0).any() or (p>1).any():
        raise ValueError("Invalid probability")
    result={}
    confident=np.abs(p-.5)>=.1
    for title,keep in (("all",np.ones(len(y),bool)),("quality",~bad),
                       ("margin",confident),("combined",~bad&confident)):
        pred=p>=.5
        result[title]=dict(kept=int(keep.sum()),coverage=avg(keep),
            error=avg((pred!=y)[keep]),recall=avg(pred[keep&y]),fpr=avg(pred[keep&~y]),
            positive_capture=avg((keep&pred)[y]),coverage_real=avg(keep[~y]),
            coverage_spoof=avg(keep[y]),calibration=reliability(y[keep],p[keep]))
    if np.unique(y).size==2:
        result["all"]["metrics"]=stats(y,p)
    return result


def feature_key(x):
    copy=np.array(x[:60],dtype="<f8",copy=True)
    copy[copy==0]=0.
    return sha(copy.tobytes())


def get_inputs():
    with np.load(OUT,allow_pickle=False) as f:
        arrays=dict(f)
    prior=json.loads((ROOT/"routed-v7.json").read_text())
    evidence=json.loads((ROOT/"uncertainty-v7.json").read_text())
    if (sha(OUT.read_bytes())!=evidence["cache"] or
            prior["script"]!=sha((ROOT/"routed_v7.py").read_bytes()) or
            prior["feature_code"]!=sha((ROOT/"features_v7.py").read_bytes())):
        raise ValueError("V7 cache or procedure changed")
    models={}
    for version,sel in MODELS.items():
        model=train(arrays,sel)
        for d in ("VN","LA"):
            x=arrays[d+"_probe_x"][:,0,sel]
            p=predict(*model,np.ascontiguousarray(x))
            actual=stats(arrays[d+"_probe_y"],p)
            for key,value in prior[version][d]["clean"]["metrics"].items():
                if not np.isclose(value,actual[key],rtol=0,atol=1e-10):
                    raise ValueError("Locked model reconstruction drift")
        models[version]=model
    feature_seen={feature_key(x) for d in ("VN","LA") for part in ("train","probe")
                  for x in arrays[d+"_"+part+"_x"][:,0,:]}
    return models,feature_seen,evidence["cache"]


def read_view(raw):
    x=decode(raw)
    h=sha(x[:64000].tobytes())
    rng=np.random.default_rng(int(sha(("v8:"+h).encode())[:16],16))
    views=[transform(x,mode,rng) for mode in MODES]
    return h,np.stack([extract(v) for v in views]),[quality_flags(v) for v in views]


def sample(feature_seen):
    study=json.loads((ROOT/"voice-study.json").read_text())
    with sqlite3.connect(CACHE.as_uri()+"?mode=ro&immutable=1",uri=True) as db:
        history=db.execute("SELECT id,speaker,pcm FROM features").fetchall()
    ids={r[0] for r in history}|{r[0] for r in study["manifest"]}
    speakers={r[1] for r in history}|{r[1] for r in study["manifest"]}
    pcm={r[2] for r in history}|{r[-1] for r in study["manifest"]}
    pcm.update(r[-1] for r in json.loads((ROOT/"external-asv.json").read_text())["manifest"])
    probe={r[0] for r in select("VN") if r[-1]}
    rejected=Counter()
    examples=[]
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
        protocol=z.read(next(k for k in z.namelist() if ".cm.dev." in k))
        rows=[line.split() for line in protocol.decode().splitlines()]
        eligible={r[0] for r in rows if study["split"].get(r[0]) in ("holdout",None)}
        if eligible&(speakers|probe):
            raise ValueError("Speaker leakage")
        selected=[]
        for s,key,_,method,label in rows:
            if s not in eligible:
                continue
            if key in ids:
                rejected["known_id"]+=1
                continue
            if label not in ("bonafide","spoof"):
                raise ValueError("Unexpected VN protocol label")
            ids.add(key)
            info=z.getinfo(f"LA/ASVspoof2019_LA_dev/flac/{key}.flac")
            selected.append((info,s,label,method))
        selected.sort(key=lambda row:row[0].header_offset)
        with ThreadPoolExecutor(3) as pool:
            for start in range(0,len(selected),32):
                jobs=[(s,l,m,pool.submit(read_view,z.read(info))) for info,s,l,m in selected[start:start+32]]
                for s,l,m,job in jobs:
                    try:
                        digest,features,flags=job.result()
                    except ValueError:
                        rejected["decode_or_feature_error"]+=1
                        continue
                    k=feature_key(features[0])
                    if digest in pcm or k in feature_seen:
                        rejected["pcm" if digest in pcm else "lfcc"]+=1
                        continue
                    pcm.add(digest)
                    feature_seen.add(k)
                    examples.append((s,l=="spoof",features,flags,digest,study["split"].get(s) is None,m))
    return examples,dict(protocol=sha(protocol),total=len(rows),candidate_speakers=len(eligible),
        v7_probe_speakers=len(probe),overlap_probe=len(probe&eligible),overlap_prior=len(speakers&eligible),
        excluded=dict(rejected),eligible_clips=len(selected)+rejected["known_id"])


def run():
    if (ROOT/"selective-lock-v8.json").exists() or (ROOT/"selective-v8.json").exists():
        raise FileExistsError("One-time study already locked")
    models,seen,cache=get_inputs()
    lock=dict(cache=cache,script=sha(Path(__file__).read_bytes()),
        quality_code=sha((ROOT.parent/"api/quality.py").read_bytes()),
        models={v:sha(pickle.dumps(m,protocol=5)) for v,m in models.items()},
        design="All official VN cm.dev speakers in pilot holdout or absent from cm.train; exclude prior IDs, PCM, features. No cm.eval. V7 minus V6. No tuning.",
        modes=MODES,threshold=.5,margin=.1,primary="clean AUC and snr20 AUC; report all remaining comparisons descriptively")
    dump("selective-lock-v8.json",lock)
    rows,audit=sample(seen)
    groups,labels,features,flags,digests,new,methods=zip(*rows)
    groups,y,x,new=map(np.asarray,(groups,labels,features,new))
    result=dict(audit=audit,manifest=sha("".join(digests).encode()),methods=dict(Counter(methods)))
    for name,mask in (("all",np.ones(len(y),bool)),("reserve",~new),("new_id",new)):
        count=int(mask.sum())
        entry=result[name]=dict(n=count,spoof=int(y[mask].sum()),speakers=len(set(groups[mask])))
        if count==0:
            continue
        for i,mode in enumerate(MODES):
            batch=x[mask,i,:]
            bad=np.array([bool(f[i]) for f in flags])[mask]
            tab=entry[mode]=dict(flags=dict(Counter(a for f,ok in zip(flags,mask) if ok for a in f[i])))
            scores=[]
            for version,sel in MODELS.items():
                p=predict(*models[version],np.ascontiguousarray(batch[:,sel]))
                scores.append(p)
                tab[version]=summarize(y[mask],p,bad)
            if entry["speakers"]>1 and len(set(y[mask]))==2:
                _,idx=np.unique(groups[mask],return_inverse=True)
                delta=bootstrap(y[mask],idx,scores)
                tab["delta"]=dict(auc_ci95=delta["ci95_mix_minus_target"],valid=delta["valid"],
                                  **rate_ci(idx,y[mask],*scores))
    dump("selective-v8.json",result)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
