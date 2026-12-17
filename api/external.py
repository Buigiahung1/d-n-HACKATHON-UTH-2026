"""Pre-locked ASVspoof 2019 LA cm.dev cross-corpus evaluation. No fitting."""
import hashlib,json,random,zipfile,time
from collections import Counter
from pathlib import Path
import numpy as np
from threadpoolctl import threadpool_limits
from api.voice import ROOT,lfcc,decode
from api.quality import tree_score
from api.robust import transform
from api.train_voice import metrics


def evaluate():
    lock=json.loads((ROOT/"external-lock.json").read_text())
    models={}
    for name in ("lfcc-v1","matched-lfcc"):
        raw=(ROOT/(name+".json")).read_bytes()
        assert [hashlib.sha256(raw).hexdigest(),json.loads(raw)["threshold"]]==lock[name]
        models[name]=json.loads(raw)
    source=ROOT/"audio-cache"/"ASV2019-LA.zip"
    if source.exists():
        with source.open("rb") as f:
            if hashlib.file_digest(f,"md5").hexdigest()!="30c98f11d8b2bc21f2c257bfd78bb5c5":
                raise ValueError("Zenodo MD5 mismatch")
    else:
        import runpy
        module=runpy.run_path(str(ROOT/"asv-subset.py"))
        cache=module["CACHE"]
        for key,digest in json.loads((cache/"hashes.json").read_text()).items():
            if not key.isdigit() or hashlib.sha256((cache/key).read_bytes()).hexdigest()!=digest:
                raise ValueError("Cached block differs from download")
        source=module["ReadRanges"]()
    study=json.loads((ROOT/"audio-cache"/"robust-split.json").read_text())
    seen={r[5] for r in study}
    speaker_names={r[1] for r in study}
    methods={r[2] for r in study}
    rng=np.random.default_rng(42)
    ranks=Counter()
    skipped=Counter()
    modes=("clean","snr20","ulaw","short")
    manifest=[]
    predictions=[]
    elapsed=[]
    with zipfile.ZipFile(source) as z:
        protocol=z.read(next(k for k in z.namelist() if ".cm.dev." in k))
        rows=[r.split() for r in protocol.decode().splitlines()]
        random.Random(42).shuffle(rows)
        for speaker,key,_,method,label in rows:
            assert label in ("spoof","bonafide")
            group=speaker,label
            if ranks[group]>=40:
                continue
            try:
                x=decode(z.read("LA/ASVspoof2019_LA_dev/flac/"+key+".flac"))
            except ValueError:
                skipped["invalid"]+=1
                continue
            digest=hashlib.sha256(x[:64000].tobytes()).hexdigest()
            if digest in seen:
                skipped["pcm_overlap"]+=1
                continue
            seen.add(digest)
            ranks[group]+=1
            manifest.append([speaker,key,method,label,digest])
            pred=[]
            for mode in modes:
                a=transform(x,mode,rng)
                t=time.perf_counter_ns()
                v=lfcc(a)
                ref=models["lfcc-v1"]
                q=1/(1+np.exp(-np.clip(((v-ref["mean"])/ref["scale"])@ref["coef"]+ref["bias"],-60,60)))
                t1=time.perf_counter_ns()
                boosted=tree_score(v,models["matched-lfcc"])
                if mode=="clean":
                    elapsed.append([(t1-t)/1e6,(time.perf_counter_ns()-t)/1e6])
                pred.append([q,boosted])
            predictions.append(pred)
    y=np.array([int(r[3]=="spoof") for r in manifest])
    g=np.array([r[0] for r in manifest])
    p=np.array(predictions)
    def stats(labels,scores,t):
        m=metrics(labels,scores,t)
        (tn,fp),(fn,tp)=m["cm"]
        return np.array([m["auc"],m["eer"],*m["prf"],fp/(fp+tn),fn/(fn+tp)])
    groups=[np.flatnonzero(g==k) for k in sorted(set(g))]
    randomizer=np.random.default_rng(42)
    ids=[np.concatenate([groups[i] for i in randomizer.integers(len(groups),size=len(groups))]) for _ in range(1000)]
    ids=[i for i in ids if y[i].min()!=y[i].max()]
    report=dict(n=len(y),speakers=len(groups),classes=np.bincount(y).tolist(),skipped=dict(skipped),
                raw_speaker_id_intersection=len(set(g)&speaker_names),valid=len(ids),
                methods=dict(Counter(r[2] for r in manifest)),new_method_codes=sorted(set(r[2] for r in manifest)-methods),
                ms=np.percentile(elapsed,[50,95],axis=0).tolist(),manifest=manifest)
    for i,(name,model) in enumerate(models.items()):
        report[name]={}
        for j,mode in enumerate(modes):
            v=p[:,j,i]
            t=model["threshold"]
            data=metrics(y,v,t)
            data["rates"]=stats(y,v,t).tolist()
            data["ci"]=np.percentile([stats(y[k],v[k],t) for k in ids],[2.5,97.5],axis=0).tolist()
            report[name][mode]=data
    with (ROOT/"external-asv.json").open("x") as out:
        json.dump(report,out)
    print(len(y),len(groups),report["matched-lfcc"]["clean"]["rates"])


if __name__=="__main__":
    with threadpool_limits(1):
        evaluate()
