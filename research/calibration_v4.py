"""Exploratory reliability of previously saved VN dev predictions, not a deployment fit."""
import hashlib
import json
from pathlib import Path

import numpy as np
from scipy.special import logit
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedGroupKFold

from api.robust import MODES, ROOT


def reliability(y, p):
    if p.shape!=y.shape or not np.all((p>=0)&(p<=1)) or not np.all(np.isin(y,[0,1])):
        raise ValueError("Expected aligned binary labels and finite probabilities")
    indices = np.minimum((10*p).astype(int),9)
    bins = []
    for i in range(10):
        mask = indices==i
        if mask.any():
            bins.append(dict(bin=i,n=int(mask.sum()),predicted=float(p[mask].mean()),
                             observed=float(y[mask].mean())))
    return dict(brier=float(np.mean((y-p)**2)),ece10=sum(
        b["n"]*abs(b["observed"]-b["predicted"]) for b in bins)/len(y),bins=bins)


def calibrate(y, speakers, raw):
    # Each speaker's clean and transformed clips stay together. Fit only clean scores.
    z = logit(np.clip(raw,1e-7,1-1e-7))
    result = np.full_like(z,np.nan)
    cv = StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42)
    for train,hold in cv.split(z,y,speakers):
        if set(speakers[train]) & set(speakers[hold]):
            raise ValueError("Speaker leakage")
        model = LogisticRegression(C=1).fit(z[train,:1],y[train])
        result[hold] = model.predict_proba(z[hold].reshape(-1,1))[:,1].reshape(len(hold),-1)
    return result


def run():
    path = ROOT/"audio-cache/robust-scores.npz"
    report = dict(input_sha256=hashlib.sha256(path.read_bytes()).hexdigest(),
                  script_sha256=hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
                  scope="VN dev, clean score calibration; 5 speaker-disjoint folds, seed 42")
    with np.load(path,allow_pickle=False) as archive:
        y, speakers = archive["y"],archive["g"]
        report.update(n=len(y),speakers=len(set(speakers)))
        for name in ("baseline","boost"):
            raw = archive[name]
            if raw.shape!=(len(y),len(MODES)):
                raise ValueError("Unexpected condition count")
            calibrated = calibrate(y,speakers,raw)
            report[name] = {mode:dict(raw=reliability(y,raw[:,i]),oof=reliability(y,calibrated[:,i]))
                            for i,mode in enumerate(MODES)}
    with (ROOT/"calibration-v4.json").open("x",encoding="utf-8") as output:
        json.dump(report,output,indent=2,allow_nan=False)


if __name__=="__main__":
    run()
