"""Train and verify an offline phishing classifier for normalized URL strings."""

import argparse
import csv
import gzip
import hashlib
import ipaddress
import json
import platform
from collections import Counter
from pathlib import Path
from urllib.parse import urlsplit

import joblib
import numpy as np
import scipy
import sklearn
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score, confusion_matrix, roc_auc_score, roc_curve
from threadpoolctl import threadpool_limits

ROOT = Path(__file__).resolve().parent
FAMILIES = {
    "phishvn_core": "phishvn_core",
    "phishvn_temporal": "phishvn_temporal",
}
HOLDOUTS = (
    "phiusiil_test", "compphish_external_test", "urlphish_v2_external_test",
    "phishtank_recent_positive_test", "phishvn_bronze_test",
)
FPR_TARGET = 0.05
SEED = 42


def sha256(path):
    with path.open("rb") as handle:
        return hashlib.file_digest(handle, "sha256").hexdigest()


def verify_inputs(data):
    manifest = data / "audit.json"
    files = json.loads(manifest.read_text(encoding="utf-8"))["outputs"]
    expected = {f"{base}_{s}.csv.gz" for base in (*FAMILIES, "phiusiil")
                for s in ("train", "val", "test")}
    expected.update(f"{name}.csv.gz" for name in (
        *HOLDOUTS, "tranco_vn_candidates", "quarantine_conflicting_labels",
    ))
    if expected != files.keys():
        raise ValueError("Dataset manifest does not describe the expected 15 files")
    for name, meta in files.items():
        if sha256(data / name) != meta["sha256"]:
            raise ValueError(f"Dataset hash mismatch: {name}")
    return files, sha256(manifest)


def read_rows(data, files, stem):
    name = stem + ".csv.gz"
    with gzip.open(data / name, "rt", encoding="utf-8", newline="") as handle:
        rows = list(csv.DictReader(handle))
    if len(rows) != files[name]["rows"]:
        raise ValueError(f"Unexpected row count: {name}")
    return rows


def targets(rows):
    if any(row["label"] not in {"0", "1"} for row in rows):
        raise ValueError("Supervised input requires a confirmed binary label")
    return np.array([int(row["label"]) for row in rows], dtype=np.int8)


def parts(text):
    return urlsplit("//" + text)


def is_ip(host):
    try:
        ipaddress.ip_address(host)
        return True
    except ValueError:
        return False


def lexical_features(text):
    parsed = parts(text)
    host = parsed.hostname or ""
    path = parsed.path
    query = parsed.query
    return (
        len(text), len(host), host.count("."), host.count("-"),
        sum(c.isdigit() for c in host), is_ip(host), "xn--" in host, parsed.port is not None,
        len(path), path.count("/"), sum(c.isdigit() for c in path),
        len(query), query.count("&"), query.count("="), text.count("%"),
        max((len(label) for label in host.split(".")), default=0),
    )


def representation(rows, view):
    texts = [row["url_text"] for row in rows]
    if view == "host":
        return [parts(text).hostname or "" for text in texts]
    if view == "lexical":
        return np.asarray([lexical_features(text) for text in texts], dtype=np.float32)
    if view == "full":
        return texts
    raise ValueError(f"Unknown feature view: {view}")


def fit_candidate(name, view, rows, sample_weight=None):
    x = representation(rows, view)
    vectorizer = None
    if view == "lexical":
        estimator = HistGradientBoostingClassifier(
            max_iter=140, max_leaf_nodes=15, min_samples_leaf=25,
            l2_regularization=2, class_weight="balanced", early_stopping=False,
            random_state=SEED,
        )
    else:
        vectorizer = TfidfVectorizer(
            analyzer="char", ngram_range=(3, 5), min_df=2,
            max_features=65000, sublinear_tf=True, lowercase=False, dtype=np.float32,
        )
        x = vectorizer.fit_transform(x)
        estimator = LogisticRegression(
            solver="liblinear", C=3, class_weight="balanced", random_state=SEED, max_iter=250,
        )
    estimator.fit(x, targets(rows), sample_weight=sample_weight)
    return {
        "name": name, "view": view, "vectorizer": vectorizer,
        "estimator": estimator, "train_rows": len(rows),
    }


def scores(bundle, rows):
    x = representation(rows, bundle["view"])
    if bundle["vectorizer"] is not None:
        x = bundle["vectorizer"].transform(x)
    return bundle["estimator"].predict_proba(x)[:, 1]


def ratio(numerator, denominator):
    return numerator / denominator if denominator else None


def metrics(y, score, threshold):
    predicted = score >= threshold
    tn, fp, fn, tp = (int(value) for value in confusion_matrix(y, predicted, labels=[0, 1]).ravel())
    both_labels = bool(tn + fp and tp + fn)
    return {
        "rows": len(y), "negatives": tn + fp, "positives": tp + fn,
        "tn": tn, "fp": fp, "fn": fn, "tp": tp,
        "precision": ratio(tp, tp + fp) if both_labels else None,
        "recall": ratio(tp, tp + fn), "fpr": ratio(fp, fp + tn),
        "f1": ratio(2 * tp, 2 * tp + fp + fn) if both_labels else None,
        "accuracy": ratio(tn + tp, len(y)) if both_labels else None,
        "average_precision": float(average_precision_score(y, score)) if both_labels else None,
        "roc_auc": float(roc_auc_score(y, score)) if both_labels else None,
    }


def validation_result(bundle, rows):
    y = targets(rows)
    score = scores(bundle, rows)
    fpr, recall, thresholds = roc_curve(y, score, drop_intermediate=False)
    accepted = np.flatnonzero(fpr <= FPR_TARGET)
    # ROC points are arranged by decreasing threshold. Favor higher recall and,
    # at equal recall, fewer false positives and then the stricter threshold.
    best = max(accepted, key=lambda i: (recall[i], -fpr[i], thresholds[i]))
    threshold = float(thresholds[best])
    if not np.isfinite(threshold):
        threshold = float(np.nextafter(float(np.max(score)), np.inf))
    bundle["threshold"] = threshold
    return {"name": bundle["name"], "view": bundle["view"], "train_rows": bundle["train_rows"],
            "threshold": threshold, **metrics(y, score, threshold)}


def groups(rows):
    return {row["group_id"] for row in rows}


def verify_disjoint(left, right, context):
    if groups(left) & groups(right):
        raise ValueError(f"Registrable domain crosses {context}")


def write_json(path, value):
    path.write_text(json.dumps(value, indent=2, allow_nan=False) + "\n", encoding="utf-8")


def train(data, output, files, manifest_hash):
    if (output / "lock.json").exists():
        raise FileExistsError("Use a new output directory for another training run")
    output.mkdir(parents=True, exist_ok=True)
    saved = {}
    uci = read_rows(data, files, "phiusiil_train")
    for name, stem in FAMILIES.items():
        train_rows = read_rows(data, files, stem + "_train")
        val_rows = read_rows(data, files, stem + "_val")
        verify_disjoint(train_rows, val_rows, name + " train/validation")
        definitions = [
            ("host_lr", "host", train_rows, None),
            ("url_lr", "full", train_rows, None),
            ("lexical_hgb", "lexical", train_rows, None),
        ]
        if name == "phishvn_core":
            verify_disjoint(uci, train_rows + val_rows, "PhiUSIIL augmentation vs PhishVN")
            # Bound the total supplemental weight to 30% before class reweighting.
            weights = np.r_[np.ones(len(train_rows)), np.full(len(uci), len(train_rows) * 3 / (len(uci) * 7))]
            definitions.append(("host_lr_with_phiusiil", "host", train_rows + uci, weights))
        print(f"Fit {name}: {len(train_rows):,} core train and {len(val_rows):,} validation", flush=True)
        evaluations = []
        winner = None
        best_rank = None
        for candidate, view, rows, weights in definitions:
            bundle = fit_candidate(candidate, view, rows, weights)
            record = validation_result(bundle, val_rows)
            evaluations.append(record)
            rank = (record["recall"], -record["fpr"], record["average_precision"])
            if best_rank is None or rank > best_rank:
                winner, best_rank = bundle, rank
            print(f"  {candidate}: recall={record['recall']:.3f} "
                  f"FPR={record['fpr']:.3f} AP={record['average_precision']:.3f}", flush=True)
        artifact = output / f"{name}.joblib"
        joblib.dump(winner, artifact, compress=3)
        roundtrip = joblib.load(artifact)
        sample = val_rows[:32]
        np.testing.assert_allclose(scores(winner, sample), scores(roundtrip, sample), atol=1e-12, rtol=0)
        saved[name] = {"winner": winner["name"], "view": winner["view"], "threshold": winner["threshold"],
                       "train_rows": winner["train_rows"], "filename": artifact.name,
                       "sha256": sha256(artifact), "validation_candidates": evaluations}
    write_json(output / "lock.json", {
        "dataset_manifest_sha256": manifest_hash, "verified_files": len(files),
        "training_code_sha256": sha256(Path(__file__)),
        "selection": "maximum validation recall with FPR <= 5%; ties: lower FPR then higher AP",
        "python": platform.python_version(), "scikit_learn": sklearn.__version__,
        "numpy": np.__version__, "scipy": scipy.__version__, "joblib": joblib.__version__,
        "models": saved,
    })


def evaluate(data, output, files, manifest_hash):
    lock = json.loads((output / "lock.json").read_text(encoding="utf-8"))
    if lock["dataset_manifest_sha256"] != manifest_hash or lock["training_code_sha256"] != sha256(Path(__file__)):
        raise ValueError("Dataset or evaluation code differs from the locked run")
    report = {}
    for name, stem in FAMILIES.items():
        meta = lock["models"][name]
        artifact = output / meta["filename"]
        if sha256(artifact) != meta["sha256"]:
            raise ValueError(f"Model artifact hash mismatch: {artifact.name}")
        bundle = joblib.load(artifact)
        if bundle["name"] != meta["winner"] or bundle["threshold"] != meta["threshold"]:
            raise ValueError("Artifact operating point differs from the lock")
        fit_rows = read_rows(data, files, stem + "_train") + read_rows(data, files, stem + "_val")
        if bundle["name"] == "host_lr_with_phiusiil":
            fit_rows += read_rows(data, files, "phiusiil_train")
        names = (stem + "_test", *HOLDOUTS) if name == "phishvn_core" else (stem + "_test",)
        for test_name in names:
            rows = read_rows(data, files, test_name)
            verify_disjoint(fit_rows, rows, name + "/" + test_name)
            y, score = targets(rows), scores(bundle, rows)
            result = metrics(y, score, bundle["threshold"])
            if test_name in {"compphish_external_test", "urlphish_v2_external_test"}:
                negatives_with_path = np.array([
                    row["label"] == "0" and (parts(row["url_text"]).path not in ("", "/")
                                             or bool(parts(row["url_text"]).query))
                    for row in rows
                ])
                negatives = int(np.sum(negatives_with_path))
                fp = int(np.sum((score >= bundle["threshold"]) & negatives_with_path))
                result["benign_with_path_or_query"] = {"rows": negatives, "fp": fp, "fpr": ratio(fp, negatives)}
            report[f"{name}/{test_name}"] = result
            print(name, test_name, result, flush=True)
    write_json(output / "metrics.json", report)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", choices=("fit", "evaluate"))
    parser.add_argument("--data", type=Path, default=ROOT / "processed")
    parser.add_argument("--output", type=Path, default=ROOT / "trained" / "url_v1")
    args = parser.parse_args()
    files, digest = verify_inputs(args.data)
    with threadpool_limits(limits=2):
        action = train if args.stage == "fit" else evaluate
        action(args.data, args.output, files, digest)


if __name__ == "__main__":
    main()
