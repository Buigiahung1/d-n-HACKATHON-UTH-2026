"""Single frozen comparison. No VN evaluation audio and no external fitting."""
import hashlib
import json
import pickle
import random
import sqlite3
import time
import zipfile
from collections import Counter
from pathlib import Path

import numpy as np
import sklearn
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_auc_score, roc_curve
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler
from threadpoolctl import threadpool_limits
from api.robust import CACHE, MODES, ROOT, decode, lfcc


def sha(data):
    return hashlib.sha256(data).hexdigest()


def dump(name, value):
    with (ROOT/name).open("x", encoding="utf8") as stream:
        json.dump(value, stream, indent=2, allow_nan=False)


def stats(y, p):
    fp, tp, _ = roc_curve(y, p, drop_intermediate=False)
    gap = fp+tp-1
    i = np.searchsorted(gap, 0)
    eer = np.interp(0, gap[i-1:i+1], fp[i-1:i+1])
    a = p >= .5
    hit = int(sum(a & y))
    return dict(auc=float(roc_auc_score(y,p)), eer=float(eer),
                precision=hit/int(sum(a)) if a.any() else None,
                recall=float(a[y].mean()), f1=2*hit/int(sum(y)+sum(a)),
                fpr=float(a[~y].mean()), fnr=float((~a[y]).mean()))


def compare(models, x, y, group, bootstrap=False):
    result = {"n":len(y), "spoof":int(sum(y)), "speakers":len(set(group))}
    scores = []
    for key, model in models.items():
        p = model.predict_proba(x)[:,1]
        result[key] = stats(y,p)
        scores.append(p)
    if bootstrap:
        rng = np.random.default_rng(42)
        groups = [np.flatnonzero(group==g) for g in np.unique(group)]
        estimates = []
        for _ in range(1000):
            idx = np.concatenate([groups[i] for i in rng.integers(len(groups),size=len(groups))])
            if y[idx].all() or not y[idx].any():
                continue
            a,b = [roc_auc_score(y[idx],p[idx]) for p in scores]
            estimates.append([a,b,b-a])
        result["auc_ci95_lr_hist_delta"] = np.percentile(estimates,[2.5,97.5],axis=0).tolist()
        result["valid_speaker_bootstrap"] = len(estimates)
    return result


def external(excluded):
    archive = ROOT/"audio-cache/ASV2019-LA.zip"
    counts, data = Counter(), []
    dev = json.loads((ROOT/"external-asv.json").read_text())["manifest"]
    excluded.update(r[-1] for r in dev)
    prior = {r[0] for r in dev}
    with zipfile.ZipFile(archive) as z:
        protocol = z.read("LA/ASVspoof2019_LA_cm_protocols/ASVspoof2019.LA.cm.eval.trl.txt")
        entries = protocol.decode().splitlines()
        random.Random(42).shuffle(entries)
        for line in entries:
            s,k,_,method,label = line.split()
            if label not in ("spoof","bonafide") or s in prior:
                raise ValueError("Check LA protocol or speaker overlap")
            if counts[s,label] >= 20:
                continue
            audio = decode(z.read(f"LA/ASVspoof2019_LA_eval/flac/{k}.flac"))[:64000]
            h = sha(audio.tobytes())
            if h in excluded:
                continue
            excluded.add(h)
            counts[s,label] += 1
            data.append((s, label=="spoof",lfcc(audio),method,h))
    g,y,x,m,h = zip(*data)
    return np.stack(x),np.array(y),np.array(g),np.array(m),sha("".join(h).encode()),sha(protocol)


def run():
    with sqlite3.connect(CACHE.resolve().as_uri()+"?mode=ro&immutable=1",uri=True) as db:
        train, dev = [db.execute("SELECT speaker,label,pcm,clean,extra FROM features "
                                "WHERE part=? ORDER BY id",(part,)).fetchall() for part in ("train","dev")]
    if set(r[0] for r in train) & set(r[0] for r in dev):
        raise ValueError("Speaker leakage")
    excluded = {r[2] for r in train+dev}
    if len(excluded)!=len(train)+len(dev) or any(r[1] not in ("spoof","bonafide") for r in train+dev):
        raise ValueError("PCM or label error")
    def matrix(rows, col):
        return np.stack([np.frombuffer(r[col],dtype=np.float64) for r in rows])
    x = np.vstack([matrix(train,3),matrix(train,4)])
    y = np.tile([r[1]=="spoof" for r in train],2)
    models = dict(lr=make_pipeline(StandardScaler(),LogisticRegression(C=1,max_iter=1200)),
                  hist=HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=15,
                         early_stopping=False,random_state=42,l2_regularization=1))
    for model in models.values():
        model.fit(x,y)
    lock = dict(script=sha(Path(__file__).read_bytes()), sklearn=sklearn.__version__,
                model_sha={k:sha(pickle.dumps(v,protocol=5)) for k,v in models.items()},
                feature_code=sha((ROOT.parent/"api/voice.py").read_bytes()),
                train_sha=sha(x.tobytes()+y.tobytes()), n_train=len(train), threshold=.5,
                design="VN train clean+extra; VN dev diagnostic; ASV LA eval zero shot, seed42 shuffled cap20/speaker/class, exclude exact PCM and prior dev speakers. Spoof positive. EER descriptive only.")
    dump("paired-lock-v3.json",lock)
    y = np.array([r[1]=="spoof" for r in dev])
    g = np.array([r[0] for r in dev])
    clean = matrix(dev,3)
    report = {"VN":{"clean":compare(models,clean,y,g,True)}, "latency_classifier_ms":{}}
    for key, model in models.items():
        times = []
        for row in clean[:200]:
            start = time.perf_counter()
            model.predict_proba(row[None,:])
            times.append((time.perf_counter()-start)*1000)
        report["latency_classifier_ms"][key] = np.percentile(times,[50,95,99]).tolist()
    extra = matrix(dev,4).reshape(len(dev),len(MODES)-1,60)
    for i, mode in enumerate(MODES[1:]):
        report["VN"][mode] = compare(models,extra[:,i],y,g,mode=="snr20")
    dump("paired-vn-v3.json",report)
    x,y,g,m,h,protocol = external(excluded)
    result = compare(models,x,y,g,True)
    result.update(pcm_manifest=h,protocol_sha=protocol,attack_vs_all_real={})
    for attack in np.unique(m[y]):
        mask = (~y)|(m==attack)
        result["attack_vs_all_real"][str(attack)] = compare(models,x[mask],y[mask],g[mask])
    dump("paired-la-v3.json",result)


if __name__ == "__main__":
    with threadpool_limits(1):
        run()
