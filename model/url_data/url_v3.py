"""Train shape-specific URL experts, calibrate on development data, evaluate frozen models."""

import argparse
from collections import Counter

import joblib
import numpy as np
import sklearn
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import roc_curve
from threadpoolctl import threadpool_limits

from train_url import ROOT, metrics, read_rows, sha256, targets, verify_disjoint, verify_inputs, write_json
from url_v2 import REGRESSION, design, digest, linear_matrix, read_frozen
from url_v2_shape import (REVIEW_FPR, STRONG_FPR, by_shape, calibrate, fit_expert,
                          shape_outputs, url_shape)
from url_v3_data import OUT, V2, read_json

BUDGETS = {"review": REVIEW_FPR, "strong": STRONG_FPR}
# Candidate fractions of tree probability. All chosen before evaluation.
MIXES = (0.0, 0.35, 0.7)


def candidate_scores(expert, rows):
    features = design(rows)
    x = linear_matrix(features, expert["host"], expert["text"], expert["scale"])
    linear = expert["estimator"].predict_proba(x)[:, 1]
    tree = expert["tree"].predict_proba(features[2])[:, 1]
    return linear, tree


def blend(linear, tree, fraction):
    return (1 - fraction) * linear + fraction * tree


def outputs(model, rows):
    score = np.empty(len(rows))
    thresholds = {k: np.empty(len(rows)) for k in BUDGETS}
    shapes = np.asarray([url_shape(r) for r in rows])
    for shape, expert in model.items():
        idx = np.flatnonzero(shapes == shape)
        if len(idx):
            pair = candidate_scores(expert, [rows[i] for i in idx])
            score[idx] = blend(*pair, expert["mix"])
            for tier in thresholds:
                thresholds[tier][idx] = expert[tier]
    return score, thresholds


def checked_model(folder, artifact, key):
    path = folder / artifact
    if sha256(path) != key:
        raise ValueError(f"Artifact checksum mismatch for {artifact}")
    return joblib.load(path)


def fit(train, validation):
    model, choices = {}, {}
    for shape in ("host", "full"):
        subset = by_shape(train, shape)
        expert = fit_expert(subset, shape)
        used = [r for r in subset if r["source"] in expert["sources"]]
        counts = Counter((r["source"], r["label"]) for r in used)
        weights = np.asarray([len(used) / (len(counts) * counts[r["source"], r["label"]]) for r in used])
        expert["tree"] = HistGradientBoostingClassifier(max_iter=170, max_leaf_nodes=24,
            learning_rate=0.08, l2_regularization=3.0, early_stopping=False, random_state=42)
        expert["tree"].fit(design(used)[2], targets(used), sample_weight=weights)
        cal, choose = [], []
        for r in by_shape(validation, shape):
            bucket = int(digest("v3-cal:" + r["group_id"])[:8], 16) % 2
            (cal if bucket == 0 else choose).append(r)
        verify_disjoint(cal, choose, "threshold calibration and model selection")
        cal_pair, select_pair = candidate_scores(expert, cal), candidate_scores(expert, choose)
        labels = targets(choose)
        sources = np.array([r["source"] for r in choose])
        candidates = []
        for mix in MIXES:
            cs, ss = blend(*cal_pair, mix), blend(*select_pair, mix)
            cuts = {k: calibrate(cs, cal, budget) for k, budget in BUDGETS.items()}
            recalls, excess = [], []
            for source in sorted(set(sources)):
                mask = sources == source
                neg, pos = mask & (labels == 0), mask & (labels == 1)
                for k, budget in BUDGETS.items():
                    if neg.sum() >= 50:
                        excess.append(max(0., float(np.mean(ss[neg] >= cuts[k])) - budget))
                    if pos.sum() >= 10:
                        recalls.append(float(np.mean(ss[pos] >= cuts[k])))
            # Macro-average detection across sources and both warning tiers.
            # Penalize a percentage point of worst-source FPR excess fourfold.
            utility = float(np.mean(recalls)) - 4 * max(excess)
            candidates.append(dict(mix=mix, **cuts, selection_utility=utility))
        best = max(candidates, key=lambda c: c["selection_utility"])
        expert.update(best)
        model[shape] = expert
        choices[shape] = dict(rows=len(used), calibration=len(cal), selection=len(choose),
                              sources=expert["sources"], candidates=candidates, selected=best)
        print(shape, choices[shape], flush=True)
    return model, choices


def assess(rows, score, cutoffs):
    y = targets(rows)
    full_neg = np.array([url_shape(r) == "full" and r["label"] == "0" for r in rows])
    result = {}
    for name, threshold in cutoffs.items():
        margin = score - threshold
        item = metrics(y, margin, 0.0)
        if full_neg.any():
            item["path_fp"] = int((margin[full_neg] >= 0).sum())
            item["path_negatives"] = int(full_neg.sum())
        result[name] = item
    if len(set(y)) == 2:
        # ROC diagnostics for the review margin, never used to adjust operating thresholds.
        fpr, recall, _ = roc_curve(y, score - cutoffs["review"], drop_intermediate=False)
        result["matched_fpr"] = {str(rate): float(max(recall[fpr <= rate])) for rate in (0.01, 0.05)}
    return result


def evaluate(split):
    release = read_json(OUT / "model_lock.json")
    if release["split_sha256"] != sha256(OUT / "split_lock.json") or release["implementation"] != implementation():
        raise ValueError("V3 model inputs or code differ from lock")
    model = checked_model(OUT, "url_v3.joblib", release["model_sha256"])
    baseline = checked_model(V2, "url_v2_shape.joblib", read_json(V2 / "shape_model_lock.json")["model_sha256"])
    old = read_json(V2 / "split_lock.json")
    files, manifest = verify_inputs(ROOT / "processed")
    if sha256(V2 / "split_lock.json") != split["v2_split_sha256"] or manifest != old["old_dataset_manifest_sha256"]:
        raise ValueError("V2 data differs from split lock")
    cohorts = {"ebbu_external": read_frozen(OUT, split, "test_ebbu"),
               "phresh_regression": read_frozen(V2, old, "test_phresh")}
    for name in REGRESSION:
        cohorts[name] = read_rows(ROOT / "processed", files, name)
    dev = read_frozen(OUT, split, "train") + read_frozen(OUT, split, "validation")
    report = {}
    for name, rows in cohorts.items():
        verify_disjoint(dev, rows, name)
        result = {}
        for label, bundle, function in (("v2_shape", baseline, shape_outputs), ("v3", model, outputs)):
            score, cuts = function(bundle, rows)
            result[label] = assess(rows, score, cuts)
        print(name, {k: (v["review"]["recall"], v["review"]["fpr"]) for k, v in result.items()}, flush=True)
        report[name] = result
    write_json(OUT / "metrics.json", report)


def implementation():
    return {p: sha256(ROOT / p) for p in ("prepare.py", "train_url.py", "url_v2.py", "url_v2_shape.py",
                                          "url_v3_data.py", "url_v3.py")}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", choices=("fit", "evaluate"))
    args = parser.parse_args()
    split = read_json(OUT / "split_lock.json")
    if split["prepare_sha256"] != sha256(ROOT / "url_v3_data.py"):
        raise ValueError("Preparation code differs from locked inputs")
    with threadpool_limits(limits=2):
        if args.stage == "evaluate":
            evaluate(split)
            return
        if (OUT / "model_lock.json").exists():
            raise FileExistsError("V3 model already locked")
        train, val = (read_frozen(OUT, split, p) for p in ("train", "validation"))
        verify_disjoint(train, val, "V3 fit")
        model, choices = fit(train, val)
        artifact = OUT / "url_v3.joblib"
        joblib.dump(model, artifact, compress=3)
        probe = by_shape(val, "full")[:10] + by_shape(val, "host")[:10]
        before, after = outputs(model, probe), outputs(joblib.load(artifact), probe)
        np.testing.assert_array_equal(before[0], after[0])
        for tier in BUDGETS:
            np.testing.assert_array_equal(before[1][tier], after[1][tier])
        write_json(OUT / "model_lock.json", dict(model_sha256=sha256(artifact), choices=choices,
            split_sha256=sha256(OUT / "split_lock.json"), implementation=implementation(),
            psl_sha256=sha256(ROOT / "raw" / "public_suffix_list.dat"), sklearn_version=sklearn.__version__))


if __name__ == "__main__":
    main()
