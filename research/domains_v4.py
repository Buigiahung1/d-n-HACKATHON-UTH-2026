"""Development-only transfer experiment. Reads train partitions only."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import random
import sqlite3
import zipfile

import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from threadpoolctl import threadpool_limits

from api.robust import ROOT, CACHE, decode, lfcc, transform
from research.paired_v3 import stats, dump


SEED = 20261216
UNSEEN = {"A05","A06"}
MODES = ("clean","snr20","ulaw","rate")
TRAIN_AUG = ["snr10","snr20","snr30","room","ulaw","rate","gain","shift","clip"]


def weights(domains, y):
    _, inverse, counts = np.unique(2*domains + y,return_inverse=True,return_counts=True)
    if len(counts) != 2*len(np.unique(domains)):
        raise ValueError("Each domain must contain both labels")
    return len(y)/(len(counts)*counts[inverse])


def sha(b):
    return hashlib.sha256(b).hexdigest()


def data(domain):
    if domain=="VN":
        with sqlite3.connect(CACHE.as_uri()+"?mode=ro&immutable=1",uri=True) as db:
            rows=db.execute("SELECT speaker,id,method,label,pcm,clean,extra FROM features "
                            "WHERE part='train' ORDER BY id").fetchall()
    else:
        with zipfile.ZipFile(ROOT/"audio-cache/ASV2019-LA.zip") as z:
            protocol=z.read("LA/ASVspoof2019_LA_cm_protocols/ASVspoof2019.LA.cm.train.trn.txt")
            rows=[(s,k,m,l,None,None,None) for s,k,_,m,l in
                  (line.split() for line in protocol.decode().splitlines())]
    speakers=sorted({row[0] for row in rows})
    rng=random.Random(SEED)
    held=set(rng.sample(speakers,round(len(speakers)/4)))
    rng.shuffle(rows)
    return rows,held


def prepare(domain, occupied):
    rows,held=data(domain)
    archive=ROOT/("VoiceSpoof-VN.zip" if domain=="VN" else "audio-cache/ASV2019-LA.zip")
    train,probe=[],[]
    counts=Counter()
    skipped=Counter()
    with zipfile.ZipFile(archive) as z:
        for s,k,m,l,h,c,a in rows:
            if l not in ("spoof","bonafide") or (l=="spoof")!=(m!="-"):
                raise ValueError("Unexpected class mapping")
            test=s in held
            if not test and m in UNSEEN:
                continue
            if domain=="LA":
                cap=(100 if m=="-" else 50 if m in UNSEEN else 25) if test else (92 if m=="-" else 23)
                if counts[s,m]>=cap:
                    continue
            elif test and counts["held",l]>=500:
                continue
            if test or domain=="LA":
                try:
                    x=decode(z.read(f"LA/ASVspoof2019_LA_train/flac/{k}.flac"))
                except ValueError:
                    skipped["unusable"]+=1
                    continue
                digest=sha(x[:64000].tobytes())
                if h and h!=digest:
                    raise ValueError("Cache mismatch")
                h=digest
                rng=np.random.default_rng(int(sha(k.encode())[:16],16))
                mode=str(rng.choice(TRAIN_AUG))
                features=np.stack([lfcc(transform(x,t,rng)) for t in (MODES if test else ("clean",mode))])
                if c and not np.allclose(features[0],np.frombuffer(c),rtol=1e-5,atol=1e-6):
                    raise ValueError("LFCC drift")
            else:
                features=np.stack([np.frombuffer(c),np.frombuffer(a)])
            if h in occupied:
                skipped["duplicate_pcm"]+=1
                continue
            occupied.add(h)
            counts[s,m]+=1
            if test:
                counts["held",l]+=1
            (probe if test else train).append((s,m,l=="spoof",features,h))
    if {r[0] for r in train}&{r[0] for r in probe} or any(r[1] in UNSEEN for r in train):
        raise ValueError("Speaker/attack leakage")
    return train,probe,dict(skipped)


def describe(rows):
    return dict(n=len(rows),speakers=len({r[0] for r in rows}),
                attacks=dict(Counter(r[1] for r in rows)),pcm_manifest=sha("".join(r[4] for r in rows).encode()))


def bootstrap(y,groups,p):
    """Exact per-speaker-pair wins, then paired speaker cluster resampling."""
    speakers,idx=np.unique(groups,return_inverse=True)
    n=len(speakers)
    draw=np.random.default_rng(SEED).multinomial(len(speakers),np.ones(n)/n,size=2000)
    denom=(draw@np.bincount(idx[y],minlength=n))*(draw@np.bincount(idx[~y],minlength=n))
    valid=denom>0
    i,j=idx[y][:,None],idx[~y][None,:]
    estimates=[]
    for scores in p:
        diff=scores[y][:,None]-scores[~y][None,:]
        wins=np.bincount((i*n+j).ravel(),weights=((diff>0)+.5*(diff==0)).ravel(),
                         minlength=n*n).reshape(n,n)
        estimates.append(((draw@wins)*draw).sum(axis=1)[valid]/denom[valid])
    return dict(valid=int(valid.sum()),ci95_mix_minus_target=np.percentile(
        estimates[1]-estimates[0],[2.5,97.5]).tolist())


def run():
    report=dict(seed=SEED,script=sha(Path(__file__).read_bytes()),threshold=.5,
                protocol="Train only; hold out 25% speakers per source; exclude A05/A06 in both fits")
    occupied=set()
    sets={d:prepare(d,occupied) for d in ("VN","LA")}
    models={}
    for name,ds in (("VN",["VN"]),("LA",["LA"]),("mix",["VN","LA"])):
        rows=[(i,r) for i,d in enumerate(ds) for r in sets[d][0]]
        domains=np.repeat([i for i,r in rows],2)
        y=np.repeat([r[2] for i,r in rows],2)
        x=np.vstack([r[3] for i,r in rows])
        model=HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=15,early_stopping=False,
                                             random_state=42,l2_regularization=1)
        models[name]=model.fit(x,y,sample_weight=weights(domains,y))
    for domain,(train,probe,skipped) in sets.items():
        result=report[domain]=dict(train=describe(train),probe=describe(probe),skipped=skipped)
        groups,method,y,x,_=map(np.asarray,zip(*probe))
        unseen=np.isin(method,list(UNSEEN))
        for subset,keep in (("unseen",~y|unseen),("seen",~unseen)):
            values=result[subset]={}
            for i,mode in enumerate(MODES):
                scores={key:m.predict_proba(x[keep,i])[:,1] for key,m in models.items()}
                values[mode]={key:stats(y[keep],p) for key,p in scores.items()}
                values[mode]["paired"]=bootstrap(y[keep],groups[keep],[scores[domain],scores["mix"]])
    dump("domains-v4.json",report)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
