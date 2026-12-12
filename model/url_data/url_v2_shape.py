"""Fit a follow-up model with separate host-only and full-URL classifiers."""

import argparse
import json
from collections import Counter
from pathlib import Path

import joblib
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from threadpoolctl import threadpool_limits

from train_url import ROOT, metrics, read_rows, sha256, targets, verify_disjoint, verify_inputs, write_json
from url_v2 import design, has_path, linear_matrix, read_frozen

REVIEW_FPR = 0.05
STRONG_FPR = 0.01
MIN_TRAIN_PER_LABEL = 50
MIN_VALID_NEGATIVES = 50


def url_shape(row):
    return "full" if has_path(row["url_text"]) else "host"


def by_shape(rows, shape):
    return [row for row in rows if url_shape(row) == shape]


def fit_expert(rows, shape):
    counts = Counter((r["source"], r["label"]) for r in rows)
    sources = {r["source"] for r in rows
               if min(counts[r["source"], "0"], counts[r["source"], "1"]) >= MIN_TRAIN_PER_LABEL}
    rows = [r for r in rows if r["source"] in sources]
    counts = Counter((r["source"], r["label"]) for r in rows)
    if not counts:
        raise ValueError(f"No eligible train source for {shape}")
    weights = np.array([len(rows) / (len(counts) * counts[r["source"], r["label"]]) for r in rows])
    x = design(rows)
    config = dict(analyzer="char", ngram_range=(3, 5), min_df=2, max_features=45000,
                  sublinear_tf=True, lowercase=False, dtype=np.float32)
    host = TfidfVectorizer(**config).fit(x[1])
    text = TfidfVectorizer(**config).fit(x[0])
    scale = np.maximum(np.std(np.log1p(x[2]), axis=0), 1.0)
    estimator = LogisticRegression(solver="liblinear", C=2.0, max_iter=300, random_state=42)
    estimator.fit(linear_matrix(x, host, text, scale), targets(rows), sample_weight=weights)
    return {"host": host, "text": text, "scale": scale, "estimator": estimator, "rows": len(rows),
            "sources": sorted(sources)}


def expert_scores(expert, rows):
    x = linear_matrix(design(rows), expert["host"], expert["text"], expert["scale"])
    return expert["estimator"].predict_proba(x)[:, 1]


def calibrate(score, rows, allowance):
    # Thresholds depend only on validation negatives. Each represented source
    # gets its own false-positive budget, then the strongest bound is applied.
    cutoffs = []
    for source in {r["source"] for r in rows}:
        sample = np.sort([s for s, r in zip(score, rows) if r["label"] == "0" and r["source"] == source])
        if len(sample) >= MIN_VALID_NEGATIVES:
            allowed_count = int(len(sample) * allowance)
            cutoffs.append(float(np.nextafter(sample[-allowed_count - 1], np.inf)))
    if not cutoffs:
        raise ValueError("Insufficient validation negatives to calibrate")
    return max(cutoffs)


def shape_outputs(model, rows):
    scores = np.empty(len(rows), dtype=np.float64)
    thresholds = {tier: np.empty_like(scores) for tier in ("review", "strong")}
    indexes = {"full": [], "host": []}
    for i, row in enumerate(rows):
        indexes[url_shape(row)].append(i)
    for shape, subset in indexes.items():
        if subset:
            expert = model[shape]
            scores[subset] = expert_scores(expert, [rows[i] for i in subset])
            for tier in thresholds:
                thresholds[tier][subset] = expert[tier]
    return scores, thresholds


def performance(model, rows):
    score, cutoffs = shape_outputs(model, rows)
    y = targets(rows)
    full_negative = np.asarray([r["label"] == "0" and has_path(r["url_text"]) for r in rows])
    result = {}
    for tier, threshold in cutoffs.items():
        decision = score - threshold
        result[tier] = metrics(y, decision, 0.0)
        if np.any(full_negative):
            fp = int(np.sum((decision >= 0) & full_negative))
            count = int(np.sum(full_negative))
            result[tier]["benign_path_fpr"] = {"n": count, "fp": fp, "rate": fp / count}
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", choices=("fit", "evaluate"))
    parser.add_argument("--output", default=ROOT / "trained" / "url_v2", type=Path)
    args = parser.parse_args()
    folder = args.output
    lock_path = folder / "split_lock.json"
    split = json.loads(lock_path.read_text(encoding="utf-8"))
    artifact = folder / "url_v2_shape.joblib"
    policy_lock = folder / "shape_model_lock.json"
    with threadpool_limits(limits=2):
        train, validation = (read_frozen(folder, split, name) for name in ("train", "validation"))
        verify_disjoint(train, validation, "shape specialists train and validation")
        if args.stage == "fit":
            if policy_lock.exists():
                raise FileExistsError("The follow-up model is already locked")
            model = {}
            for shape in ("host", "full"):
                expert = fit_expert(by_shape(train, shape), shape)
                subset = by_shape(validation, shape)
                score = expert_scores(expert, subset)
                expert["review"] = calibrate(score, subset, REVIEW_FPR)
                expert["strong"] = calibrate(score, subset, STRONG_FPR)
                model[shape] = expert
                print(shape, expert["rows"], expert["review"], expert["strong"], flush=True)
            joblib.dump(model, artifact, compress=3)
            before, _ = shape_outputs(model, validation[:32])
            after, _ = shape_outputs(joblib.load(artifact), validation[:32])
            np.testing.assert_allclose(before, after, rtol=0, atol=1e-12)
            write_json(policy_lock, {"model_sha256": sha256(artifact), "split_sha256": sha256(lock_path),
                                     "implementation_sha256": sha256(Path(__file__)),
                                     "targets": {"review": REVIEW_FPR, "strong": STRONG_FPR},
                                     "validation": performance(model, validation)})
        else:
            policy = json.loads(policy_lock.read_text(encoding="utf-8"))
            if (policy["model_sha256"] != sha256(artifact) or policy["split_sha256"] != sha256(lock_path)
                    or policy["implementation_sha256"] != sha256(Path(__file__))):
                raise ValueError("Follow-up inputs differ from the frozen lock")
            model = joblib.load(artifact)
            data = ROOT / "processed"
            files, manifest = verify_inputs(data)
            if manifest != split["old_dataset_manifest_sha256"]:
                raise ValueError("Regression dataset differs from the split lock")
            cohorts = {"phresh_reused_for_followup": read_frozen(folder, split, "test_phresh")}
            for name in ("phishvn_core_test", "phiusiil_test", "phishtank_recent_positive_test"):
                cohorts[name] = read_rows(data, files, name)
            results = {}
            for name, rows in cohorts.items():
                verify_disjoint(train + validation, rows, name)
                results[name] = performance(model, rows)
                print(name, results[name], flush=True)
            write_json(folder / "shape_metrics.json", results)


if __name__ == "__main__":
    main()
