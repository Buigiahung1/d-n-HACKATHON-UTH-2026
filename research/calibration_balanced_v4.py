"""Sensitivity check: each VN dev fold must contain both classes.

Four speakers with spoof labels -> four folds. Allocate other speakers
greedily by number of bona fide clips; never use predicted scores to split.
"""
import json
from pathlib import Path

import numpy as np
from scipy.special import logit
from sklearn.linear_model import LogisticRegression

from research.calibration_v4 import ROOT, MODES, reliability


def folds(y,g):
    speakers, inverse = np.unique(g,return_inverse=True)
    pos = np.bincount(inverse,weights=y,minlength=len(speakers))
    neg = np.bincount(inverse,weights=1-y,minlength=len(speakers))
    seeds = np.flatnonzero(pos>0)
    if len(seeds)!=4:
        raise ValueError("Expected the original four spoof speakers")
    assign = np.full(len(speakers),-1)
    assign[seeds] = np.arange(4)
    counts = neg[seeds].copy()
    for i in np.argsort(-neg,kind="stable"):
        if assign[i]<0:
            fold = counts.argmin()
            assign[i] = fold
            counts[fold] += neg[i]
    for fold in range(4):
        held = assign[inverse]==fold
        if len(np.unique(y[held]))!=2 or set(g[held]) & set(g[~held]):
            raise ValueError("Invalid holdout")
        yield ~held,held


def run():
    with np.load(ROOT/"audio-cache/robust-scores.npz",allow_pickle=False) as saved:
        y,g = saved["y"],saved["g"]
        partitions = list(folds(y,g))
        report = dict(held_counts=[np.bincount(y[h]).tolist() for _,h in partitions],
                      scope="VN development only; 4 folds, equal class mass during fitting")
        for name in ("baseline","boost"):
            raw = saved[name]
            z = logit(np.clip(raw,1e-7,1-1e-7))
            oof = np.full_like(z,np.nan)
            for train,held in partitions:
                model = LogisticRegression(C=1,class_weight="balanced").fit(z[train,:1],y[train])
                oof[held] = model.predict_proba(z[held].reshape(-1,1))[:,1].reshape(z[held].shape)
            report[name] = {mode:dict(raw=reliability(y,raw[:,i]),oof=reliability(y,oof[:,i]))
                            for i,mode in enumerate(MODES)}
    with Path(__file__).with_name("calibration-balanced-v4.json").open("x",encoding="utf-8") as out:
        json.dump(report,out,indent=2,allow_nan=False)


if __name__=="__main__":
    run()
