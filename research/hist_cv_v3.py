"""Probe histogram boosting on train-only VN speaker folds; no model export."""
import argparse
import json
from pathlib import Path
import sqlite3

import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import roc_auc_score
from sklearn.model_selection import StratifiedKFold


from threadpoolctl import threadpool_limits


def run(cache):
    with sqlite3.connect(cache.resolve().as_uri() + "?mode=ro&immutable=1", uri=True) as db:
        rows = db.execute(
            "SELECT speaker, label, clean, extra FROM features WHERE part='train' ORDER BY id"
        ).fetchall()
    groups = np.array([row[0] for row in rows])
    labels = np.array([row[1] == "spoof" for row in rows])
    clean, augmented = [
        np.stack([np.frombuffer(row[column], dtype=np.float64) for row in rows])
        for column in (2, 3)
    ]
    speakers, speaker_index = np.unique(groups, return_inverse=True)
    # Stratify on label availability per speaker, not sample counts: the largest
    # speakers otherwise dominate stratification and can leave a fold all real.
    has_real = np.bincount(speaker_index, weights=~labels) > 0
    has_spoof = np.bincount(speaker_index, weights=labels) > 0
    strata = has_real.astype(int) + 2 * has_spoof
    cv = StratifiedKFold(n_splits=4, shuffle=True, random_state=42)
    folds = []
    for _, held_speakers in cv.split(speakers, strata):
        held_mask = np.isin(speaker_index, held_speakers)
        train, held = np.flatnonzero(~held_mask), np.flatnonzero(held_mask)
        assert not set(groups[train]) & set(groups[held])
        train_y, held_y = labels[train], labels[held]
        if np.unique(train_y).size != 2 or np.unique(held_y).size != 2:
            raise ValueError("Each fold needs both classes")
        fold = dict(samples=len(held), spoof=int(held_y.sum()), speakers=len(set(groups[held])))
        model = HistGradientBoostingClassifier(max_iter=60, max_leaf_nodes=15,
            early_stopping=False, random_state=42, l2_regularization=1)
        model.fit(np.vstack([clean[train], augmented[train]]), np.tile(train_y, 2))
        fold["hist"] = {
            mode: roc_auc_score(held_y, model.decision_function(features[held]))
            for mode, features in (("clean", clean), ("augmented", augmented))
        }
        folds.append(fold)
    return dict(protocol="VN train only, speaker-disjoint 4-fold CV, fixed AUC ablation", folds=folds)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    with threadpool_limits(1):
        report = run(Path(__file__).resolve().parent / "audio-cache" / "robust1.sqlite")
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(report, output, indent=2)
