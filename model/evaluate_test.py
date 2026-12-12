"""Entrypoint for Kim after the operating point is frozen."""
import json

import joblib
import numpy as np

import run_baseline as base
from sms_preprocessing import PREPROCESSING_SPEC_VERSION, preprocess_message
from train_group_cv import OUT, score
from group_cv_report import table


def evaluate(rows, bundle, lock):
    if (lock["preprocessing"] != PREPROCESSING_SPEC_VERSION or
            bundle["preprocessing_spec_version"] != PREPROCESSING_SPEC_VERSION or
            bundle["threshold"] != lock["threshold"] or bundle["config"] != lock["config"]):
        raise ValueError("Mismatch between runtime, bundle and lock")
    x = [r["text"] for r in rows]
    if any(not t or preprocess_message(t) != t for t in x):
        raise ValueError("Expected preprocessed CSV text")
    y = np.array([int(r["label"]) for r in rows])
    p = bundle["pipeline"].predict_proba(x)[:, 1]
    reps = base.representative_indices(rows)
    return {"test":score(y,p,bundle["threshold"]),
            "đại diện nhóm":score(y[reps],p[reps],bundle["threshold"])}


def main():
    output = OUT/"test_evaluation.md"
    if output.exists():
        raise FileExistsError(output)
    lock = json.loads((OUT/"results.json").read_text(encoding="utf8"))
    manifest = json.loads(base.MANIFEST_PATH.read_text(encoding="utf8"))
    path = base.TRAIN_PATH.with_name("test.csv")
    if manifest["preprocessing_spec_version"] != lock["preprocessing"]:
        raise ValueError("Split spec mismatch")
    if base.sha256_file(OUT/"model.joblib") != lock["model_sha256"]:
        raise ValueError("Model hash mismatch")
    digest = base.sha256_file(path)
    if digest != manifest["outputs"]["test"]["sha256"]:
        raise ValueError("Test hash mismatch")
    result = evaluate(base.load_split(path), joblib.load(OUT/"model.joblib"), lock)
    keys = ("n0","n1","tn","fp","fn","tp","precision","recall","f1")
    report = table(["Tập",*keys],[(name,*(m[k] for k in keys)) for name,m in result.items()])
    with output.open("x",encoding="utf8") as f:
        f.write(f"# Đánh giá cuối\n\nModel {lock['model_sha256']}, test {digest}, ngưỡng {lock['threshold']}.\n\n{report}\n")
    print(output)


if __name__ == "__main__":
    main()
