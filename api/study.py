"""Run from repository root: python -m api.study. No test inputs."""
import csv
import json
import time
from collections import Counter
from pathlib import Path
import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score, roc_auc_score, brier_score_loss
from sklearn.model_selection import StratifiedGroupKFold
from threadpoolctl import threadpool_limits
from api.evaluate_v2 import verify, digest
from api.server import assess, legacy, analyze_message, MODEL
from model.run_baseline import make_pipeline

OUT = Path("research")
KEYS = ["OTP_REQUEST","TRANSFER","LINK_UNVERIFIED","WARNING","URGENCY","RECEIPT"]


def features(row, p):
    result = assess(row["text"], prediction={"riskScore":p, "isSpam":p >= .3})
    return [p] + [int(k in result["evidence"]) for k in KEYS]


def oof(train, y, groups):
    cache = OUT / ("oof-" + digest(Path(__file__))[:12] + ".npz")
    if cache.exists():
        return np.load(cache)["scores"]
    scores = np.full(len(train), np.nan)
    fold = np.zeros(len(train), int)
    x = np.array([r["text"] for r in train])
    for i,(a,b) in enumerate(StratifiedGroupKFold(5, shuffle=True, random_state=42).split(x,y,groups)):
        assert not set(groups[a]) & set(groups[b])
        pipe = make_pipeline(10,3,"balanced").set_params(tfidf__ngram_range=(3,5))
        scores[b] = pipe.fit(x[a], y[a]).predict_proba(x[b])[:,1]
        fold[b] = i
    assert np.isfinite(scores).all()
    np.savez(cache, scores=scores, fold=fold)
    return scores


def rates(c):
    tn,fp,fn,tp = np.moveaxis(c,-1,0)
    return np.stack([tp/np.maximum(tp+fp,1),tp/np.maximum(tp+fn,1),
                     2*tp/np.maximum(2*tp+fn+fp,1),fp/np.maximum(fp+tn,1)],axis=-1)


def main():
    data = verify()
    def read(name):
        with (data / (name+".csv")).open(encoding="utf8") as f:
            return list(csv.DictReader(f))
    train, val = read("train"), read("validation")
    g,h = [np.array([r["group_id"] for r in rows]) for rows in (train,val)]
    assert not set(g) & set(h) and "" not in set(g)|set(h)
    yt,y = [np.array([int(r["label"]) for r in rows]) for rows in (train,val)]
    p = oof(train,yt,g)
    stack = LogisticRegression(random_state=42).fit([features(r,s) for r,s in zip(train,p)],yt)
    ml,old,new = [],[],[]
    latency = {}
    for name,fn,out in [("ml",lambda x:analyze_message("",x),ml),("legacy",legacy,old),("context",assess,new)]:
        times = []
        for r in val:
            start = time.perf_counter_ns()
            out.append(fn(r["text"]))
            times.append((time.perf_counter_ns()-start)/1e6)
        latency[name] = np.percentile(times,[50,95]).tolist()
    s = np.array([r["riskScore"] for r in ml])
    x = np.array([features(r,t) for r,t in zip(val,s)])
    strong = np.array([r["risk"]=="HIGH_RISK" for r in new])
    def alert(rows):
        return np.array([r["risk"] in ("REVIEW","HIGH_RISK") for r in rows])
    def tune(score):
        def rank(t):
            a,b,c,d = rates(np.bincount(2*y+(score>=t),minlength=4))
            return (b>=.98, c, -d, a, -abs(t-.3))
        return float(max(np.arange(1,100)/100,key=rank))
    weighted = .8*s + .2*strong
    stacked = stack.predict_proba(x)[:,1]
    models = {"ml":(s,.3),"rule":(np.array([bool(set(r["evidence"]) & set(KEYS[:3])) for r in old]),.5),
              "legacy":(alert(old),.5),"context":(alert(new),.5),"ml_tuned":(s,tune(s)),
              "weighted":(weighted,tune(weighted)),"stack":(stacked,tune(stacked))}
    _,idx = np.unique(h,return_inverse=True)
    n = max(idx)+1
    weights = np.random.default_rng(42).multinomial(n,np.ones(n)/n,2000)
    report = {"latency_ms":latency,"features":["ml"]+KEYS,"coef":stack.coef_.tolist(),
              "intercept":stack.intercept_.tolist(),"risk_counts":[dict(Counter(r["risk"] for r in rows)) for rows in (old,new)]}
    errors = []
    for name,(score,t) in models.items():
        pred = score>=t
        cells = 2*y+pred
        counts = np.bincount(cells,minlength=4)
        bygroup = np.zeros((n,4),int)
        np.add.at(bygroup,(idx,cells),1)
        boots = rates(weights @ bygroup)
        if name=="ml":
            ref = boots
        details = Counter()
        for i in np.flatnonzero(pred!=y):
            codes = (old if name in ("legacy","rule") else new)[i]["evidence"]
            if not y[i]:
                details.update(codes or ["NO_CODE"])
            errors.append([name,int(i),"FN" if y[i] else "FP",float(score[i]),codes])
        result = dict(threshold=t,cm=counts.tolist(),prrf=rates(counts).tolist(),
                      ci=np.percentile(boots,[2.5,97.5],axis=0).tolist(),
                      delta_f1_ci=np.percentile(boots[:,2]-ref[:,2],[2.5,97.5]).tolist(),fp_codes=details)
        if score.dtype!=bool:
            result.update(auc=roc_auc_score(y,score),ap=average_precision_score(y,score),brier=brier_score_loss(y,score))
        report[name] = result
        print(name,t,counts,np.round(result["prrf"],4),np.round(result["delta_f1_ci"],4))
    report["errors"] = errors
    (OUT/"sms-study.json").write_text(json.dumps(report,indent=2),encoding="utf8")


if __name__ == "__main__":
    with threadpool_limits(1):
        main()
