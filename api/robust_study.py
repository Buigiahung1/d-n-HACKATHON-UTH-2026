"""Controlled ablations; evaluate on pilot dev only. No deployment changes."""
import json,sqlite3,time,hashlib
from collections import Counter
import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import roc_auc_score,roc_curve,average_precision_score
from threadpoolctl import threadpool_limits
from api.robust import CACHE,MODES,ROOT
from api.voice import BUNDLE
from api.train_voice import metrics


def run():
    db=sqlite3.connect(f"file:{CACHE.as_posix()}?mode=ro",uri=True)
    rows=db.execute("SELECT * FROM features ORDER BY rowid").fetchall()
    train,dev=[[r for r in rows if r[4]==part] for part in ("train","dev")]
    if len(dev)!=600 or len(train)<20000:
        raise ValueError((len(train),len(dev)))
    train=train[:20000]
    for j in (0,1,5):
        assert not set(r[j] for r in train)&set(r[j] for r in dev)
    def array(rows,i):
        return np.stack([np.frombuffer(r[i],dtype=np.float64) for r in rows])
    X,A=array(train,7),array(train,8)
    D=np.concatenate([array(dev,7)[:,None,:],array(dev,8).reshape(len(dev),-1,60)],axis=1)
    Y,y=[np.array([int(r[3]=="spoof") for r in group]) for group in (train,dev)]
    g=np.array([r[1] for r in dev])
    groups=[np.flatnonzero(g==k) for k in sorted(set(g))]
    ref=json.loads(BUNDLE.read_text())
    results={}
    preds={}
    sampled=ROOT/"audio-cache"/"robust-split.json"
    sampled.write_text(json.dumps([r[:7] for r in train+dev]))
    for name,n,aug,balance,tree in [
        ("baseline",2400,0,0,0),("augment",2400,1,0,0),("balance",2400,1,1,0),
        ("5k",5000,1,1,0),("10k",10000,1,1,0),("20k",20000,1,1,0),("boost",20000,1,1,1)]:
        start=time.perf_counter()
        count=Counter((r[1],r[3]) for r in train[:n])
        if not aug:
            def score(x):
                z=(x-ref["mean"])/ref["scale"]
                return 1/(1+np.exp(-np.clip(z@ref["coef"]+ref["bias"],-60,60)))
            threshold=ref["threshold"]
        else:
            x=np.vstack([X[:n],A[:n]])
            labels=np.tile(Y[:n],2)
            w=np.array([count[r[1],r[3]]**(-.5) if balance else 1. for r in train[:n]])
            if balance:
                for k in (0,1):
                    mask=Y[:n]==k
                    w[mask]*=n/(2*w[mask].sum())
            w=np.tile(w,2)/2
            scaler=StandardScaler().fit(x,sample_weight=w)
            clf=(HistGradientBoostingClassifier(max_iter=120,max_leaf_nodes=15,l2_regularization=1,
                    early_stopping=False,random_state=42) if tree else LogisticRegression(max_iter=1200,C=1))
            clf.fit(scaler.transform(x),labels,sample_weight=w)
            def score(x):
                return clf.predict_proba(scaler.transform(x))[:,1]
            f,r,t=roc_curve(y,score(D[:,0]),drop_intermediate=False)
            threshold=float(t[1+np.argmin(abs(f[1:]+r[1:]-1))])
            if not tree:
                (ROOT/("robust-"+name+".json")).write_text(json.dumps(dict(mean=scaler.mean_.tolist(),
                    scale=scaler.scale_.tolist(),coef=clf.coef_[0].tolist(),bias=clf.intercept_[0],threshold=threshold)))
        report=dict(n=n,threshold=threshold,seconds=time.perf_counter()-start,
                    speakers=len(set(r[1] for r in train[:n])),labels=dict(Counter(r[3] for r in train[:n])),
                    attacks=dict(Counter(r[2] for r in train[:n])),augmentations=dict(Counter(r[6] for r in train[:n])))
        p=score(D.reshape(-1,60)).reshape(len(dev),-1)
        preds[name]=p
        for i,mode in enumerate(MODES):
            report[mode]=metrics(y,p[:,i],threshold)
            tn,fp,fn,tp=np.ravel(report[mode]["cm"])
            report[mode].update(fpr=fp/(fp+tn),fnr=fn/(fn+tp),ap=average_precision_score(y,p[:,i]))
        times=[]
        for x in D[:,0]:
            start=time.perf_counter_ns()
            score(x[None,:])
            times.append((time.perf_counter_ns()-start)/1e6)
        report["classifier_ms"]=np.percentile(times,[50,95]).tolist()
        results[name]=report
        print(name,n,report["clean"]["auc"],report["snr20"]["prf"][1],flush=True)
    assert results["baseline"]["clean"]["cm"]==[[236,64],[64,236]]
    np.savez(ROOT/"audio-cache"/"robust-scores.npz",y=y,g=g,**preds)
    out=ROOT/"robust-results.json"
    out.write_text(json.dumps(results,indent=2))
    rng=np.random.default_rng(42)
    ids=[np.concatenate([groups[j] for j in rng.integers(len(groups),size=len(groups))]) for _ in range(1000)]
    ids=[i for i in ids if y[i].min()!=y[i].max()]
    for mode in ["clean","snr20"]:
        for name in ["baseline","20k","boost"]:
            p=preds[name][:,MODES.index(mode)]
            t=results[name]["threshold"]
            stats=[]
            for i in ids:
                m=metrics(y[i],p[i],t)
                a,b,c,d=np.ravel(m["cm"])
                stats.append([m["auc"],m["eer"],*m["prf"],b/(a+b),c/(c+d)])
            stats=np.array(stats)
            if name=="baseline":
                base=stats
            results[name][mode].update(ci=np.percentile(stats,[2.5,97.5],axis=0).tolist(),
                delta_ci=np.percentile(stats-base,[2.5,97.5],axis=0).tolist(),valid=len(ids))
    out.write_text(json.dumps(results,indent=2))


if __name__=="__main__":
    with threadpool_limits(1):
        run()
