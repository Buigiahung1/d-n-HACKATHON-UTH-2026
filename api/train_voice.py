"""Train/dev pilot inside official train only. Cache resumable LFCC rows."""
import hashlib
import io
import json
import random
import sqlite3
import time
import zipfile
from collections import Counter
import numpy as np
import soundfile as sf
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_curve, roc_auc_score, precision_recall_fscore_support, confusion_matrix
from sklearn.preprocessing import StandardScaler
from threadpoolctl import threadpool_limits
from api.voice import ROOT,BUNDLE,lfcc,decode

SHA = "367d5225d61413e95ad0db3eba8340e5e11aa0d765a46338b4fbda2c365a30ec"


def metrics(y,p,t):
    f,r,thresholds = roc_curve(y,p,drop_intermediate=False)
    i = np.argmin(abs(f+r-1))
    pr = precision_recall_fscore_support(y,p>=t,average="binary",zero_division=0)
    return dict(eer=float((f[i]+1-r[i])/2),auc=roc_auc_score(y,p),prf=list(pr[:3]),
                cm=confusion_matrix(y,p>=t).tolist())


def main():
    path = ROOT/"VoiceSpoof-VN.zip"
    with path.open("rb") as stream:
        if hashlib.file_digest(stream,"sha256").hexdigest()!=SHA:
            raise ValueError("Archive checksum mismatch")
    z = zipfile.ZipFile(path)
    rows = [l.split() for l in z.read(next(k for k in z.namelist() if "cm.train." in k)).decode().splitlines()]
    rng = random.Random(42)
    speakers = sorted(set(r[0] for r in rows))
    rng.shuffle(speakers)
    split = {s:("dev" if i%6==0 else "holdout" if i%6==1 else "train") for i,s in enumerate(speakers)}
    rng.shuffle(rows)
    cache = ROOT/"audio-cache"
    cache.mkdir(exist_ok=True)
    db = sqlite3.connect(cache/"pilot1.sqlite")
    db.execute("CREATE TABLE IF NOT EXISTS sample(id TEXT PRIMARY KEY, pcm TEXT, features TEXT)")
    seen,counts,manifest,skips = set(),Counter(),[],Counter()
    X,Y,dev,robust,times = [],[],[],[],[]
    noise = np.random.default_rng(42)
    for speaker,key,_,attack,label in rows:
        part = split[speaker]
        if part=="holdout" or counts[part,label] >= (1200 if part=="train" else 300):
            continue
        if label not in ("bonafide","spoof"):
            raise ValueError("Unknown label")
        hit = db.execute("SELECT pcm,features FROM sample WHERE id=?",(key,)).fetchone()
        if not hit or part=="dev":
            try:
                x = decode(z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac"))
            except (ValueError,sf.LibsndfileError) as e:
                skips[type(e).__name__]+=1
                continue
            pcm = hashlib.sha256(x[:64000].tobytes()).hexdigest()
            start = time.perf_counter_ns()
            values = lfcc(x).tolist()
            if part=="dev":
                times.append((time.perf_counter_ns()-start)/1e6)
            if not hit:
                db.execute("INSERT INTO sample VALUES (?,?,?)",(key,pcm,json.dumps(values)))
                if db.total_changes%100==0:
                    db.commit()
        else:
            pcm,values = hit[0],json.loads(hit[1])
        if pcm in seen:
            skips["duplicate"]+=1
            continue
        seen.add(pcm)
        counts[part,label]+=1
        manifest.append([key,speaker,attack,label,part,pcm])
        X.append(values)
        Y.append(int(label=="spoof"))
        dev.append(part=="dev")
        if part=="dev":
            buf = io.BytesIO()
            sf.write(buf,x,16000,format="WAV",subtype="ULAW")
            robust.append([lfcc(x[:16000]),lfcc(x+noise.normal(0,x.std()/10,len(x))),lfcc(decode(buf.getvalue()))])
        if len(X)==3000:
            break
    db.commit()
    db.close()
    z.close()
    X,Y,d = np.array(X),np.array(Y),np.array(dev)
    print(counts,skips,flush=True)
    if len(counts)!=4 or min(counts.values())<30:
        raise ValueError("Not enough samples per class")
    scaler = StandardScaler().fit(X[~d])
    clf = LogisticRegression(C=1,max_iter=1000,random_state=42).fit(scaler.transform(X[~d]),Y[~d])
    def predict(x):
        return clf.predict_proba(scaler.transform(x))[:,1]
    p = predict(X[d])
    f,r,t = roc_curve(Y[d],p,drop_intermediate=False)
    threshold = float(t[1+np.argmin(abs(f[1:]+r[1:]-1))])
    report = {"clean":metrics(Y[d],p,threshold),"lfcc_ms":np.percentile(times,[50,95]).tolist(),
              "skipped":dict(skips),"seed":42,"archive":SHA,"split":split,"manifest":manifest}
    for i,name in enumerate(["first_second","snr20","ulaw"]):
        report[name] = metrics(Y[d],predict(np.array(robust)[:,i]),threshold)
    (ROOT/"voice-study.json").write_text(json.dumps(report))
    BUNDLE.write_text(json.dumps(dict(mean=scaler.mean_.tolist(),scale=scaler.scale_.tolist(),
                      coef=clf.coef_[0].tolist(),bias=clf.intercept_[0],threshold=threshold)))
    print(report["clean"],threshold)


if __name__=="__main__":
    with threadpool_limits(1):
        main()
