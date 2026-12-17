"""Paired V6 reproduction and predeclared spectral and phase ablations."""
import json
from pathlib import Path
import time

import numpy as np
from threadpoolctl import threadpool_limits

from research.features_v7 import OUT, ROOT, MODES, sha
from research.domains_v4 import bootstrap, dump, stats, weights
from research.experts_v5 import clf

DOMAINS = ("VN","LA")
VARIANTS = {"v6":slice(0,60), "lfcc_spectrum":slice(0,132),
            "spectrum_phase":slice(60,164), "v7":slice(0,164)}


def rate_ci(groups,y,p0,p1):
    """Cluster resampling of paired FPR and recall differences, in absolute units."""
    rng = np.random.default_rng(20261216)
    n = int(groups.max())+1
    draws = rng.multinomial(n, np.ones(n)/n, size=2000)
    change = (p1>=.5).astype(int)-(p0>=.5).astype(int)
    result = {}
    for label,mask in (("fpr",~y),("recall",y)):
        counts = draws@np.bincount(groups[mask],minlength=n)
        diff = draws@np.bincount(groups[mask],weights=change[mask],minlength=n)
        active = counts>0
        result[label] = dict(ci95=np.percentile(diff[active]/counts[active],[2.5,97.5]).tolist(),
                             valid=int(active.sum()))
    return result


def train(arrays,sel):
    blocks = []
    experts = []
    for d in DOMAINS:
        x = arrays[d+"_train_x"][:,:,sel]
        x = np.ascontiguousarray(x.reshape(-1,x.shape[-1]))
        y = np.repeat(arrays[d+"_train_y"],3)
        experts.append(clf().fit(x,y,sample_weight=weights(np.zeros(len(y),int),y)))
        blocks.append((x,y))
    x,y = (np.concatenate(a) for a in zip(*blocks))
    domains = np.repeat([0,1],[len(a[1]) for a in blocks])
    gate = clf().fit(x,domains,sample_weight=weights(domains,y))
    return experts,gate


def run():
    baseline = json.loads((ROOT/"noise-experts-v6.json").read_text())
    with np.load(OUT,allow_pickle=False) as f:
        arrays = dict(f)
    if (str(arrays["script"])!=sha((ROOT/"features_v7.py").read_bytes()) or
            baseline["script"]!=sha((ROOT/"noise_experts_v6.py").read_bytes())):
        raise ValueError("Script hash mismatch")
    if any(not np.isfinite(arrays[d+"_"+part+"_x"]).all() for d in DOMAINS for part in ("train","probe")):
        raise ValueError("Nonfinite features")
    report = dict(script=sha(Path(__file__).read_bytes()),feature_code=str(arrays["script"]),
                  threshold=.5, scope="V4 train-only held speakers and A05/A06, VN + LA known domains",
                  primary="v7 vs v6; intermediate feature subsets are descriptive ablations")
    reference = {}
    for name,sel in VARIANTS.items():
        start = time.perf_counter()
        experts,gate = train(arrays,sel)
        result = report[name] = dict(fit_seconds=time.perf_counter()-start)
        for idx,d in enumerate(DOMAINS):
            groups = arrays[d+"_groups"]
            y = arrays[d+"_probe_y"]
            result[d] = dict(n=len(y),spoof=int(sum(y)),speakers=len(np.unique(groups)))
            for i,mode in enumerate(MODES):
                x = np.ascontiguousarray(arrays[d+"_probe_x"][:,i,sel])
                alpha = gate.predict_proba(x)[:,1]
                a,b = (model.predict_proba(x)[:,1] for model in experts)
                p = a*(1-alpha)+b*alpha
                measures = stats(y,p)
                out = result[d][mode] = dict(metrics=measures,gate_error=float(np.mean((alpha>=.5)!=idx)),
                    single_source_auc={k:stats(y,s)["auc"] for k,s in zip(DOMAINS,(a,b))})
                if name=="v6":
                    for key,value in baseline[d][mode]["metrics"].items():
                        if not np.isclose(value,measures[key],rtol=0,atol=1e-10):
                            raise ValueError(f"V6 reproduction mismatch {d}/{mode}/{key}")
                    reference[d,mode] = p
                if name=="v7":
                    old = reference[d,mode]
                    delta = bootstrap(y,groups,[old,p])
                    out["delta_vs_v6"] = dict(auc_ci95=delta["ci95_mix_minus_target"],valid=delta["valid"],
                                               **rate_ci(groups,y,old,p))
        print(name,"verified",flush=True)
    dump("routed-v7.json",report)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
