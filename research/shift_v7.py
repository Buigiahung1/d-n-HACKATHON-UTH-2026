"""Descriptive diagnostics of the locked V7 cache. No fit, threshold or promotion."""
from hashlib import sha256
import json
from pathlib import Path

import numpy as np

ROOT=Path(__file__).resolve().parent
DOMAINS=("VN","LA")
MODES=("clean","snr20","ulaw","rate")
BLOCKS={"LFCC":slice(0,60),"spectrum":slice(60,132),"phase":slice(132,164)}


def feature_keys(views):
    if views.ndim!=3 or not np.isfinite(views).all():
        raise ValueError("Invalid views")
    def digest(view):
        copy=np.array(view,dtype="<f8",copy=True)
        copy[copy==0]=0.
        return sha256(copy.tobytes()).digest()
    return {digest(row) for row in views.reshape(-1,views.shape[-1])}


def fit_scale(clean_train):
    sd=np.concatenate(clean_train).std(axis=0)
    return np.where(sd>0,sd,1.)


def centroids(x,y,groups):
    if set(np.unique(y))!={False,True}:
        raise ValueError("Both labels required")
    centers=[]
    for label in (False,True):
        by_speaker=[x[(groups==g)&(y==label)].mean(axis=0) for g in np.unique(groups[y==label])]
        centers.append(np.mean(by_speaker,axis=0))
    return np.array(centers)


def cosine(a,b):
    norm=np.linalg.norm(a)*np.linalg.norm(b)
    return float(a@b/norm) if norm else None


def digest(path):
    with path.open("rb") as file:
        return sha256_from_stream(file)


def sha256_from_stream(file):
    value=sha256()
    for chunk in iter(lambda:file.read(1024*1024),b""):
        value.update(chunk)
    return value.hexdigest()


def run():
    cache=ROOT/"audio-cache/lfcc-phase-v7.npz"
    expected=json.loads((ROOT/"uncertainty-v7.json").read_text())["cache"]
    if digest(cache)!=expected:
        raise ValueError("V7 feature cache changed")
    with np.load(cache,allow_pickle=False) as source:
        arrays=dict(source)
    if str(arrays["script"])!=digest(ROOT/"features_v7.py"):
        raise ValueError("V7 extraction code changed")
    routed=json.loads((ROOT/"routed-v7.json").read_text())
    if routed["feature_code"]!=str(arrays["script"]) or routed["script"]!=digest(ROOT/"routed_v7.py"):
        raise ValueError("V7 router protocol changed")
    report=dict(cache=expected,script=digest(Path(__file__)),scores=digest(ROOT/"routed-v7.json"),
                scope="Descriptive; two known development domains; no new fit, no external test.",
                exact_feature_overlap={},modes={})
    for label,sel in (("LFCC",slice(0,60)),("V7",slice(None))):
        sets={d+"_"+split:feature_keys(arrays[d+"_"+split+"_x"][:,:,sel])
              for d in DOMAINS for split in ("train","probe")}
        report["exact_feature_overlap"][label]={
            a+"_train_vs_"+b+"_probe":len(sets[a+"_train"]&sets[b+"_probe"])
            for a in DOMAINS for b in DOMAINS}
    scale=fit_scale([arrays[d+"_train_x"][:,0,:] for d in DOMAINS])
    for i,mode in enumerate(MODES):
        centers={}
        out=report["modes"][mode]={"blocks":{}}
        for d,other in (("VN","LA"),("LA","VN")):
            y=arrays[d+"_probe_y"]
            g=arrays[d+"_groups"]
            if routed["v7"][d]["n"]!=len(y) or routed["v7"][d]["spoof"]!=int(y.sum()):
                raise ValueError("Unexpected partition")
            centers[d]=centroids(arrays[d+"_probe_x"][:,i,:]/scale,y,g)
            measured=routed["v7"][d][mode]
            out[d]=dict(speakers_by_label=[int(len(np.unique(g[y==k]))) for k in (False,True)],
                        source_only_auc=measured["single_source_auc"][other],
                        target_only_auc=measured["single_source_auc"][d],
                        routed_auc=measured["metrics"]["auc"],gate_error=measured["gate_error"])
        for name,sel in BLOCKS.items():
            a,b=(centers[d][:,sel] for d in DOMAINS)
            out["blocks"][name]=dict(
                mean_abs_domain_gap_by_label=np.abs(a-b).mean(axis=1).tolist(),
                label_contrast_cosine=cosine(a[1]-a[0],b[1]-b[0]))
    with (ROOT/"shift-v7.json").open("x",encoding="utf8") as file:
        json.dump(report,file,indent=2,allow_nan=False)


if __name__=="__main__":
    run()
