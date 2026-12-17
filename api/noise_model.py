"""One matched-noise intervention. Fixed clean-dev EER cutoff. No holdout access."""
import hashlib,json,sqlite3,zipfile,time
import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import roc_curve
from sklearn.preprocessing import StandardScaler
from threadpoolctl import threadpool_limits
from api.robust import ROOT,CACHE,transform,MODES
from api.voice import decode,lfcc
from api.train_voice import metrics
from collections import Counter


def run():
    db=sqlite3.connect(CACHE)
    rows=db.execute("SELECT * FROM features ORDER BY rowid").fetchall()
    train=[r for r in rows if r[4]=="train"][:20000]
    dev=[r for r in rows if r[4]=="dev"]
    assert len(train)==20000 and len(dev)==600
    for j in (0,1,5):
        assert not {r[j] for r in train}&{r[j] for r in dev}
    db.execute("CREATE TABLE IF NOT EXISTS matched(id TEXT PRIMARY KEY, feature BLOB)")
    known=dict(db.execute("SELECT id,feature FROM matched"))
    historical=[]
    rng=np.random.default_rng(42)
    start=time.monotonic()
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
        for i,r in enumerate(dev+train):
            key=r[0]
            if key in known and r[4]=="train":
                continue
            x=decode(z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac"))
            if hashlib.sha256(x[:64000].tobytes()).hexdigest()!=r[5]:
                raise ValueError("Audio changed")
            if r[4]=="dev":
                historical.append(lfcc(x+rng.normal(0,x.std()/10,len(x))))
                continue
            seeded=np.random.default_rng(int(hashlib.sha256(("matched"+key).encode()).hexdigest()[:16],16))
            snr=int(seeded.integers(15,26))
            feature=lfcc(transform(x,"snr"+str(snr),seeded)).tobytes()
            known[key]=feature
            db.execute("INSERT INTO matched VALUES (?,?)",(key,feature))
            if i%500==0:
                db.commit()
    db.commit()
    model_path=ROOT/"matched-lfcc.json"
    if model_path.exists():
        raise FileExistsError("Preserve existing candidate")
    X=np.stack([np.frombuffer(value,dtype=float) for r in train for value in (r[7],r[8],known[r[0]])])
    y=np.array([r[3]=="spoof" for r in train])
    labels=np.repeat(y,3)
    count=Counter((r[1],r[3]) for r in train)
    w=np.array([count[r[1],r[3]]**(-.5) for r in train])
    for k in (True,False):
        w[y==k]*=len(y)/(2*w[y==k].sum())
    weights=np.repeat(w,3)/3
    scaler=StandardScaler().fit(X,sample_weight=weights)
    fit_start=time.monotonic()
    clf=HistGradientBoostingClassifier(max_iter=120,max_leaf_nodes=15,l2_regularization=1,
                    early_stopping=False,random_state=42).fit(scaler.transform(X),labels,sample_weight=weights)
    fit=time.monotonic()-fit_start
    D=np.stack([np.frombuffer(r[7]+r[8],dtype=float).reshape(-1,60) for r in dev])
    y=np.array([int(r[3]=="spoof") for r in dev])
    p=clf.predict_proba(scaler.transform(D.reshape(-1,60)))[:,1].reshape(len(y),-1)
    f,r,t=roc_curve(y,p[:,0],drop_intermediate=False)
    threshold=float(t[1+np.argmin(abs(f[1:]+r[1:]-1))])
    report={mode:metrics(y,p[:,i],threshold) for i,mode in enumerate(MODES)}
    report["legacy_noise"]=metrics(y,clf.predict_proba(scaler.transform(historical))[:,1],threshold)
    report.update(seconds=time.monotonic()-start,fit=fit,threshold=threshold)
    trees=[]
    for tree, in clf._predictors:
        trees.append([[int(n["feature_idx"]),float(n["num_threshold"]),int(n["left"]),int(n["right"]),
                       float(n["value"])] for n in tree.nodes])
    bundle=dict(mean=scaler.mean_.tolist(),scale=scaler.scale_.tolist(),bias=float(clf._baseline_prediction.item()),
                trees=trees,threshold=threshold)
    from api.quality import tree_score
    actual=np.array([tree_score(x,bundle) for x in D[:,0]])
    np.testing.assert_allclose(actual,p[:,0],atol=1e-7)
    model_path.write_text(json.dumps(bundle))
    np.save(ROOT/"audio-cache"/"matched-scores.npy",p)
    (ROOT/"matched-results.json").write_text(json.dumps(report,indent=2))


if __name__=="__main__":
    with threadpool_limits(1):
        run()
