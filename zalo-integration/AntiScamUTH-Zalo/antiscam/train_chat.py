"""Train a portable bot candidate. The official test split never selects a model."""
import argparse
import csv
import gzip
import json
from pathlib import Path
import time

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix
from sklearn.model_selection import train_test_split

from chat_model import ARTIFACT, ChatModel, SCHEMA, normalized, sha
from chat_policy import classify

SOURCE = "https://github.com/trannguyenthaituan251209/vietnamese_sms_dataset"


def load(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return [(normalized(row["message"]), int(row["label"]), row["message"]) for row in csv.DictReader(stream)]


def deduplicate(rows):
    labels = {}
    for text, label, raw in rows:
        labels.setdefault(text, {})[label] = raw
    return [(text, label, raw) for text, values in labels.items() if len(values) == 1
            for label, raw in values.items()]


def metrics(labels, predicted):
    tn, fp, fn, tp = map(int, confusion_matrix(labels, predicted, labels=[0, 1]).ravel())
    return {
        "n": tn + fp + fn + tp, "accuracy": (tp + tn) / (tp + tn + fn + fp),
        "precision": tp / (tp + fp) if tp + fp else 0, "recall": tp / (tp + fn),
        "f1": 2 * tp / (2 * tp + fp + fn), "fpr": fp / (fp + tn),
        "confusion_matrix": [[tn, fp], [fn, tp]],
    }


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    train_path, test_path = (args.dataset / name for name in ("train.csv", "test.csv"))
    raw_train, raw_test = load(train_path), load(test_path)
    test_keys = {row[0] for row in raw_test}
    development = [row for row in deduplicate(raw_train) if row[0] not in test_keys]
    test = deduplicate(raw_test)
    train, validation = train_test_split(
        development, test_size=0.25, random_state=42, stratify=[row[1] for row in development],
    )
    started = time.perf_counter()
    vectorizer = TfidfVectorizer(analyzer="char", ngram_range=(3, 5), min_df=2, sublinear_tf=True)
    fit = vectorizer.fit_transform([row[0] for row in train])
    validate = vectorizer.transform([row[0] for row in validation])
    evaluation = vectorizer.transform([row[0] for row in test])
    ytrain, yval, ytest = ([row[1] for row in split] for split in (train, validation, test))
    best = None
    for balanced in (False, True):
        for regularization in (0.7, 2.0, 6.0, 12.0):
            model = LogisticRegression(
                C=regularization, class_weight="balanced" if balanced else None, max_iter=800, random_state=42,
            ).fit(fit, ytrain)
            scores = model.predict_proba(validate)[:, 1]
            for threshold in np.arange(0.20, 0.976, 0.025):
                result = metrics(yval, scores >= threshold)
                rank = (result["fpr"] <= 0.05, result["f1"], result["recall"], -result["fpr"])
                if best is None or rank > best[0]:
                    best = rank, model, float(threshold), result
    _, model, threshold, validation_metrics = best

    args.out.mkdir(parents=True, exist_ok=False)
    data = {word: [float(vectorizer.idf_[i]), float(model.coef_[0][i])]
            for word, i in vectorizer.vocabulary_.items()}
    encoded = json.dumps({"intercept": float(model.intercept_[0]), "vocab": data},
                         ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
    weights = args.out / ARTIFACT
    weights.write_bytes(gzip.compress(encoded, mtime=0))
    write_json(args.out / "manifest.json", {
        "schema": SCHEMA, "artifact_sha256": sha(weights), "review_threshold": threshold,
        "dataset": SOURCE, "license": "CC BY 4.0", "train_sha256": sha(train_path), "test_sha256": sha(test_path),
        "preprocessing": "nfkc/remove-format/pii-mask/char-3-5-v1", "policy": "chat_policy_v2",
        "labels": ["legitimate", "spam_or_scam"],
    })
    portable = ChatModel(args.out)
    scores = []
    latency = []
    for text, _, _ in test:
        tick = time.perf_counter()
        scores.append(portable.score(text))
        latency.append((time.perf_counter() - tick) * 1000)
    parity = float(np.max(np.abs(np.array(scores) - model.predict_proba(evaluation)[:, 1])))
    if parity > 1e-10:
        raise RuntimeError(f"portable scorer parity failed: {parity}")
    flags = [score >= threshold for score in scores]
    verdicts = [classify(row[2], flag)[0] for row, flag in zip(test, flags)]
    report = {
        "dataset": SOURCE, "license": "CC BY 4.0", "split": {
            "source_train": len(raw_train), "source_test": len(raw_test),
            "fit": len(train), "validation": len(validation), "test": len(test),
            "normalized_train_test_overlap": 0,
        },
        "selection": {"C": model.C, "class_weight": model.class_weight, "threshold": threshold,
                      "validation_fpr_limit": 0.05, "validation": validation_metrics},
        "test_model": metrics(ytest, flags),
        "test_text_policy_alert_or_review": metrics(ytest, [verdict != "NO_ALERT" for verdict in verdicts]),
        "test_text_policy_strong_alert": metrics(ytest, [verdict == "ALERT" for verdict in verdicts]),
        "max_portable_score_difference": parity, "weights_bytes": weights.stat().st_size,
        "scorer_latency_ms": {"median": float(np.median(latency)), "p95": float(np.percentile(latency, 95))},
        "training_seconds": time.perf_counter() - started,
        "limits": "Public Vietnamese SMS replay, label 1 includes spam and scam. No Zalo chats used. URL branch excluded.",
    }
    write_json(args.out / "metrics.json", report)
    print(json.dumps(report, ensure_ascii=True))


if __name__ == "__main__":
    main()
