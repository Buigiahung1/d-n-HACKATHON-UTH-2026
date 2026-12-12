"""Prepare, fit, and evaluate a domain-disjoint, offline URL detector."""

import argparse
import csv
import gzip
import hashlib
import io
import json
import math
import re
from collections import Counter, defaultdict
from pathlib import Path

import joblib
import numpy as np
import sklearn
from scipy.sparse import csr_matrix, hstack
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_curve
from threadpoolctl import threadpool_limits

from prepare import DomainGroups, convert, deduplicate, record
from train_url import (
    ROOT, groups, lexical_features, metrics, parts, read_rows, scores as v1_scores,
    sha256, targets, verify_disjoint, verify_inputs, write_json,
)

FPR_BUDGET = 0.05
SEED = 42
DEVELOPMENT = ("phishvn_core", "compphish", "urlphish")
REGRESSION = ("phishvn_core_test", "phiusiil_test", "phishvn_bronze_test", "phishtank_recent_positive_test")
FIELDS = ("url_text", "label", "group_id", "source", "source_id", "first_seen", "language")
PHRESH_HASH = "ecc1efc3a8207f91b3953546011da5f35bc17907e7ae96ada6beb6635efa6dd7"
SIGN_IN = re.compile(r"login|signin|verify|secure|account|confirm|auth|otp|password|xacminh")
MONEY = re.compile(r"wallet|pay|invoice|billing|bank|chuyentien|thanhtoan")


def digest(value):
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def host_only(text):
    destination = parts(text)
    return destination.hostname or ""


def has_path(text):
    value = parts(text)
    return value.path not in ("", "/") or bool(value.query)


def profile(rows):
    labels = Counter(row["label"] for row in rows)
    paths = Counter(row["label"] for row in rows if has_path(row["url_text"]))
    dates = [row["first_seen"] for row in rows if row.get("first_seen")]
    return {
        "rows": len(rows), "groups": len(groups(rows)), "labels": dict(labels),
        "with_path_or_query": dict(paths), "dated_rows": len(dates),
        "date_range": [min(dates), max(dates)] if dates else [],
    }


def stratified_dev_splits(rows, name):
    """Freeze a deterministic domain partition for two-label historical data."""
    train, validation = [], []
    for row in rows:
        bucket = int(digest(f"url-v2-partitions:{row['group_id']}")[:12], 16) % 5
        destination = validation if bucket == 0 else train
        destination.append({**row, "source": name})
    verify_disjoint(train, validation, name)
    return train, validation


def capped_train(rows):
    """Limit repeated domains and source/class dominance in the fit population."""
    order = sorted(rows, key=lambda row: digest("url-v2-fit:" + row["url_text"]))
    group_counts = Counter()
    class_counts = Counter()
    result = []
    for row in order:
        label = row["label"]
        key = row["group_id"], label
        if group_counts[key] >= 16 or class_counts[label] >= 12500:
            continue
        group_counts[key] += 1
        class_counts[label] += 1
        result.append(row)
    return result


def load_phresh(path, domains):
    if sha256(path) != PHRESH_HASH:
        raise ValueError("PhreshPhish mirror snapshot hash mismatch")
    with gzip.open(path, "rt", encoding="utf-8-sig", newline="") as handle:
        raw = list(csv.DictReader(handle))
    label_map = {"benign": 0, "phish": 1}
    counts = Counter(row["source_label"] for row in raw)
    if counts != {"benign": 91260, "phish": 76800}:
        raise ValueError("Unexpected PhreshPhish split composition")
    parsed, invalid = convert(raw, lambda r: record(
        r["url"], label_map[r["source_label"]], "phreshphish_test", r["source_id"],
        domains, observed=r["collection_date"], split="test",
    ))
    cleaned, conflicts, duplicates = deduplicate(parsed)
    languages = {row["source_id"]: row["language"] for row in raw}
    rows = [{"url_text": r.url.split("://", 1)[1], "label": str(r.label), "group_id": r.group_id,
             "source": r.source, "source_id": r.source_id, "first_seen": r.first_seen,
             "language": languages[r.source_id]} for r in cleaned]
    return rows, {"source_counts": dict(counts), "invalid": invalid, "duplicates": duplicates,
                  "conflicting_label_rows": len(conflicts)}


def write_rows(path, rows):
    with path.open("wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as stream, \
            io.TextIOWrapper(stream, encoding="utf-8", newline="") as text:
        writer = csv.DictWriter(text, FIELDS, extrasaction="ignore", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    return {**profile(rows), "sha256": sha256(path)}


def prepare(data, raw, output):
    if (output / "split_lock.json").exists():
        raise FileExistsError("Choose a new directory to build another frozen split")
    output.mkdir(parents=True, exist_ok=True)
    files, audit_hash = verify_inputs(data)
    cohorts = {"phishvn_core": tuple(
        [{**r, "source": "phishvn_core"} for r in read_rows(data, files, f"phishvn_core_{s}")]
        for s in ("train", "val")
    )}
    for name, stem in (("compphish", "compphish_external_test"), ("urlphish", "urlphish_v2_external_test")):
        cohorts[name] = stratified_dev_splits(read_rows(data, files, stem), name)
    proofs = {key: {"train_before_cap": profile(fit), "validation": profile(valid)}
              for key, (fit, valid) in cohorts.items()}
    all_dev = [row for fit, valid in cohorts.values() for row in (*fit, *valid)]
    train = [row for fit, _ in cohorts.values() for row in capped_train(fit)]
    validation = [row for _, valid in cohorts.values() for row in valid]
    verify_disjoint(train, validation, "v2 train and validation")
    regressions = [row for stem in REGRESSION for row in read_rows(data, files, stem)]
    verify_disjoint(all_dev, regressions, "v2 development and old regression suites")
    external = raw / "phresh_test_url_metadata.csv.gz"
    psl = raw / "public_suffix_list.dat"
    phresh, proof = load_phresh(external, DomainGroups(psl))
    exclude = groups(all_dev) | groups(regressions)
    test = [row for row in phresh if row["group_id"] not in exclude]
    verify_disjoint(test, all_dev, "PhreshPhish and historical v2 development")
    verify_disjoint(test, regressions, "PhreshPhish and previous reporting suites")
    for rows in (train, validation, test):
        if set(targets(rows)) != {0, 1}:
            raise ValueError("Both labels are required for development and PhreshPhish test")
    payload = {
        "old_dataset_manifest_sha256": audit_hash, "phresh_original_sha256": PHRESH_HASH,
        "public_suffix_list_sha256": sha256(psl), "code_sha256": sha256(Path(__file__)),
        "source_profile": proofs, "phresh_ingest": {
            **proof, "matched_group_rows_excluded": len(phresh) - len(test),
            "vi_page_language_rows": sum(row["language"] == "vi" for row in test),
        },
        "files": {name: write_rows(output / f"{name}.csv.gz", rows)
                  for name, rows in (("train", train), ("validation", validation), ("test_phresh", test))},
    }
    write_json(output / "split_lock.json", payload)
    print("Frozen cohorts:", {key: value["rows"] for key, value in payload["files"].items()}, flush=True)


def read_frozen(folder, lock, name):
    path = folder / (name + ".csv.gz")
    expected = lock["files"][name]
    if sha256(path) != expected["sha256"]:
        raise ValueError(f"Frozen data checksum mismatch: {name}")
    with gzip.open(path, "rt", encoding="utf-8", newline="") as handle:
        rows = list(csv.DictReader(handle))
    if len(rows) != expected["rows"]:
        raise ValueError(f"Frozen data count mismatch: {name}")
    return rows


def entropy(text):
    size = len(text)
    return -sum((n / size) * math.log2(n / size) for n in Counter(text).values()) if size else 0.0


def structure(text):
    url = parts(text)
    host, path, query = url.hostname or "", url.path, url.query
    host_tld = host.rsplit(".", 1)[-1]
    return (*lexical_features(text), len(host_tld), entropy(host), entropy(path), entropy(query),
            host.count("_"), path.count("-"), path.count("."), path.count("="), path.count("@"),
            query.count("%"), sum(c.isdigit() for c in query), "/" in path[1:],
            bool(SIGN_IN.search(host)), bool(SIGN_IN.search(path.lower())),
            bool(MONEY.search(host)), bool(MONEY.search(path.lower())))


def design(rows):
    text = [row["url_text"] for row in rows]
    host = [host_only(value) for value in text]
    nums = np.asarray([structure(value) for value in text], dtype=np.float32)
    return text, host, nums


def linear_matrix(parts, host_vectorizer, url_vectorizer, scaler):
    text, host, numeric = parts
    # Log scaling keeps length and count features on a usable scale.
    normalized = np.log1p(numeric) / scaler
    return hstack((host_vectorizer.transform(host), url_vectorizer.transform(text),
                   csr_matrix(normalized)), format="csr", dtype=np.float32)


def components(bundle, features):
    linear = bundle["linear"].predict_proba(linear_matrix(
        features, bundle["host_vectorizer"], bundle["url_vectorizer"], bundle["scaler"],
    ))[:, 1]
    tree = bundle["tree"].predict_proba(features[2])[:, 1]
    return {"linear": linear, "structure": tree, "ensemble": (linear + tree) / 2}


def robust_threshold(y, score, sources):
    # Take the strictest threshold required to respect the budget in every
    # development source. Optimization stops at validation.
    lower_bounds = []
    for source in DEVELOPMENT:
        selected = sources == source
        fpr, _, cutoffs = roc_curve(y[selected], score[selected], drop_intermediate=False)
        cutoff = float(cutoffs[np.flatnonzero(fpr <= FPR_BUDGET)[-1]])
        lower_bounds.append(cutoff)
    threshold = max(lower_bounds)
    if not np.isfinite(threshold):
        threshold = float(np.nextafter(float(np.max(score)), np.inf))
    breakdown = {source: metrics(y[sources == source], score[sources == source], threshold)
                 for source in DEVELOPMENT}
    if max(result["fpr"] for result in breakdown.values()) > FPR_BUDGET + 1e-12:
        raise ValueError("Per-source false positive cap was not respected")
    return threshold, breakdown


def fit(folder, lock):
    if (folder / "model_lock.json").exists():
        raise FileExistsError("The v2 model for this frozen split is already locked")
    train, valid = (read_frozen(folder, lock, key) for key in ("train", "validation"))
    verify_disjoint(train, valid, "v2 fit and validation")
    x = design(train)
    y = targets(train)
    counts = Counter((r["source"], r["label"]) for r in train)
    weights = np.array([len(train) / (len(counts) * counts[r["source"], r["label"]]) for r in train])
    vector = dict(analyzer="char", ngram_range=(3, 5), min_df=3, max_features=50000,
                  sublinear_tf=True, lowercase=False, dtype=np.float32)
    host_vectorizer = TfidfVectorizer(**vector).fit(x[1])
    url_vectorizer = TfidfVectorizer(**vector).fit(x[0])
    scaler = np.maximum(np.std(np.log1p(x[2]), axis=0), 1.0)
    print(f"Fitting v2 with {len(y):,} rows and {len(valid):,} validation rows", flush=True)
    model = {
        "host_vectorizer": host_vectorizer, "url_vectorizer": url_vectorizer, "scaler": scaler,
        "linear": LogisticRegression(solver="liblinear", C=2.0, max_iter=300, random_state=SEED),
        "tree": HistGradientBoostingClassifier(max_iter=240, max_leaf_nodes=31, learning_rate=0.07,
                                               min_samples_leaf=30, l2_regularization=2.0,
                                               early_stopping=False, random_state=SEED),
    }
    model["linear"].fit(linear_matrix(x, host_vectorizer, url_vectorizer, scaler), y, sample_weight=weights)
    model["tree"].fit(x[2], y, sample_weight=weights)
    y_val = targets(valid)
    sources = np.asarray([r["source"] for r in valid])
    outcomes = {}
    valid_features = design(valid)
    for name, score in components(model, valid_features).items():
        threshold, breakdown = robust_threshold(y_val, score, sources)
        outcomes[name] = {"threshold": threshold, "sources": breakdown,
                          "macro_recall": float(np.mean([r["recall"] for r in breakdown.values()])),
                          "minimum_recall": min(r["recall"] for r in breakdown.values())}
        print(name, "macro recall", round(outcomes[name]["macro_recall"], 4), "threshold", threshold, flush=True)
    winner = max(outcomes, key=lambda name: (outcomes[name]["macro_recall"], outcomes[name]["minimum_recall"]))
    model.update(name=winner, threshold=outcomes[winner]["threshold"])
    artifact = folder / "url_v2.joblib"
    joblib.dump(model, artifact, compress=3)
    probe = design(valid[:32])
    np.testing.assert_allclose(components(model, probe)[winner],
                               components(joblib.load(artifact), probe)[winner], rtol=0, atol=1e-12)
    write_json(folder / "model_lock.json", {
        "split_lock_sha256": sha256(folder / "split_lock.json"),
        "artifact_sha256": sha256(artifact), "name": winner, "threshold": model["threshold"],
        "validation_fpr_cap_each_source": FPR_BUDGET, "candidates": outcomes,
        "scikit_learn": sklearn.__version__,
    })
    print("Locked", winner, model["threshold"], flush=True)


def compare(rows, old, new):
    y = targets(rows)
    score1 = v1_scores(old, rows)
    score2 = components(new, design(rows))[new["name"]]
    result = {"v1": metrics(y, score1, old["threshold"]), "v2": metrics(y, score2, new["threshold"])}
    paths = np.asarray([has_path(row["url_text"]) and row["label"] == "0" for row in rows])
    if np.any(paths):
        for key, score, threshold in (("v1", score1, old["threshold"]), ("v2", score2, new["threshold"])):
            fp = int(np.sum((score >= threshold) & paths))
            result[key]["benign_path_fpr"] = {"n": int(np.sum(paths)), "fp": fp, "rate": fp / int(np.sum(paths))}
    return result


def evaluate(data, folder, lock, v1_folder):
    release = json.loads((folder / "model_lock.json").read_text(encoding="utf-8"))
    artifact = folder / "url_v2.joblib"
    if release["split_lock_sha256"] != sha256(folder / "split_lock.json") or release["artifact_sha256"] != sha256(artifact):
        raise ValueError("Split or model differs from locked v2 inputs")
    old_artifact = v1_folder / "phishvn_core.joblib"
    old_meta = json.loads((v1_folder / "lock.json").read_text(encoding="utf-8"))
    if old_meta["models"]["phishvn_core"]["sha256"] != sha256(old_artifact):
        raise ValueError("Baseline v1 model checksum mismatch")
    old, new = joblib.load(old_artifact), joblib.load(artifact)
    if (new["name"], new["threshold"]) != (release["name"], release["threshold"]):
        raise ValueError("Model operating point differs from the lock")
    test = read_frozen(folder, lock, "test_phresh")
    dev = [row for name in ("train", "validation") for row in read_frozen(folder, lock, name)]
    verify_disjoint(test, dev, "locked PhreshPhish and v2 development")
    report = {"phresh_independent": compare(test, old, new)}
    vi = [row for row in test if row["language"] == "vi"]
    if vi:
        report["phresh_page_language_vi"] = compare(vi, old, new)
    files, manifest_hash = verify_inputs(data)
    if manifest_hash != lock["old_dataset_manifest_sha256"]:
        raise ValueError("Regression dataset hash differs from the v2 split lock")
    for name in REGRESSION:
        rows = read_rows(data, files, name)
        verify_disjoint(rows, dev, name)
        report[name] = compare(rows, old, new)
    write_json(folder / "metrics.json", report)
    for key, result in report.items():
        print(key, {version: {name: row[name] for name in ("rows", "recall", "fpr", "average_precision")}
                    for version, row in result.items()})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", choices=("prepare", "fit", "evaluate"))
    parser.add_argument("--data", type=Path, default=ROOT / "processed")
    parser.add_argument("--raw", type=Path, default=ROOT / "raw")
    parser.add_argument("--output", type=Path, default=ROOT / "trained" / "url_v2")
    parser.add_argument("--v1", type=Path, default=ROOT / "trained" / "url_v1")
    args = parser.parse_args()
    with threadpool_limits(limits=2):
        if args.stage == "prepare":
            prepare(args.data, args.raw, args.output)
            return
        lock = json.loads((args.output / "split_lock.json").read_text(encoding="utf-8"))
        if lock["code_sha256"] != sha256(Path(__file__)):
            raise ValueError("Code differs from the frozen v2 experiment")
        if args.stage == "fit":
            fit(args.output, lock)
        else:
            evaluate(args.data, args.output, lock, args.v1)


if __name__ == "__main__":
    main()
