"""Supplement to the paired probe: absolute speaker intervals and CPU inference cost."""
import json
from pathlib import Path
from time import perf_counter_ns

import numpy as np
from threadpoolctl import threadpool_limits
from research.routed_v7 import ROOT, OUT, MODES, DOMAINS, train, sha, stats, bootstrap, rate_ci


def predict(experts, gate, x):
    alpha = gate.predict_proba(x)[:,1]
    a,b = (expert.predict_proba(x)[:,1] for expert in experts)
    return a*(1-alpha)+b*alpha


def run():
    reference = json.loads((ROOT/"routed-v7.json").read_text())
    if reference["script"]!=sha((ROOT/"routed_v7.py").read_bytes()):
        raise ValueError("Changed protocol")
    with np.load(OUT,allow_pickle=False) as cached:
        arrays=dict(cached)
    if reference["feature_code"]!=str(arrays["script"]):
        raise ValueError("Changed features")
    report = dict(scope="Internal probe only; no new test set; latency excludes decoding and feature extraction",
                  script=sha(Path(__file__).read_bytes()),cache=sha(OUT.read_bytes()))
    # Original experiment did not serialize the estimator. Reconstruct only V7.
    experts,gate=train(arrays,slice(None))
    for d in DOMAINS:
        y,groups=arrays[d+"_probe_y"],arrays[d+"_groups"]
        output=report[d]={}
        for i,mode in enumerate(MODES):
            x=np.ascontiguousarray(arrays[d+"_probe_x"][:,i,:])
            scores=predict(experts,gate,x)
            observed=stats(y,scores)
            for name,value in reference["v7"][d][mode]["metrics"].items():
                if abs(observed[name]-value)>1e-10:
                    raise ValueError("Prediction drift")
            # Constant score has AUC exactly 0.5 in each valid resample.
            base=np.zeros_like(scores)
            auc=bootstrap(y,groups,[base,scores])
            rates=rate_ci(groups,y,base,scores)
            output[mode]=dict(auc_ci95=(np.array(auc["ci95_mix_minus_target"])+.5).tolist(),
                              valid=auc["valid"],**rates)
        clean=arrays[d+"_probe_x"][:,0,:]
        times=[]
        for index in np.linspace(0,len(clean)-1,101,dtype=int):
            start=perf_counter_ns()
            predict(experts,gate,clean[index:index+1])
            times.append((perf_counter_ns()-start)/1e6)
        output["cpu_single_clip_ms"]=dict(n=100,percentiles=[50,95,99],
            values=np.percentile(times[1:],[50,95,99]).tolist())
    with (ROOT/"uncertainty-v7.json").open("x",encoding="utf8") as dest:
        json.dump(report,dest,indent=2,allow_nan=False)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
