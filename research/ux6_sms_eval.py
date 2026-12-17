"""Offline replay of the frozen *spam or scam* classifier. No message is exported."""
import csv
import hashlib
import io
import json
import time
from pathlib import Path

import joblib
import numpy as np


def verified(path, digest):
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Unexpected artifact: {path.name}")
    return path


def main():
    model = Path(__file__).resolve().parents[1] / "model"
    data = model / "data/processed"
    lock = json.loads((model / "group_cv_v1/results.json").read_text(encoding="utf8"))
    manifest = json.loads((data / "split_manifest.json").read_text(encoding="utf8"))
    bundle = joblib.load(verified(model / "group_cv_v1/model.joblib", lock["model_sha256"]))
    if lock["threshold"] != bundle["threshold"]:
        raise ValueError("Threshold mismatch")
    def rows(split):
        path = data / (split + ".csv")
        # Source export uses CRLF record separators, LF within quoted fields.
        raw = path.read_bytes()
        canonical = io.StringIO(newline="")
        csv.writer(canonical).writerows(csv.reader(io.StringIO(raw.decode("utf8"), newline="")))
        digest = manifest["outputs"][split]["sha256"]
        if not any(hashlib.sha256(b).hexdigest() == digest for b in (raw, canonical.getvalue().encode())):
            raise ValueError("Unexpected split: " + split)
        canonical.seek(0)
        return list(csv.DictReader(canonical))
    validation = rows("validation")
    training = rows("train")
    for key in ("group_id", "text"):
        if {x[key] for x in training}.intersection(x[key] for x in validation):
            raise ValueError("Overlapping " + key)
    confusion = np.zeros((2, 2), dtype=int)
    timings = []
    for row in validation:
        start = time.perf_counter_ns()
        p = bundle["pipeline"].predict_proba([row["text"]])[0, 1]
        timings.append((time.perf_counter_ns() - start) / 1e6)
        confusion[int(row["label"]), int(p >= lock["threshold"])] += 1
    tn, fp, fn, tp = map(int, confusion.ravel())
    print(json.dumps(dict(split="validation", positive="spam_or_scam", threshold=lock["threshold"],
        n=len(validation), tn=tn, fp=fp, fn=fn, tp=tp, precision=tp/(tp+fp),
        recall=tp/(tp+fn), f1=2*tp/(2*tp+fp+fn), fpr=fp/(tn+fp), fnr=fn/(tp+fn),
        python_ms_p50_p95_p99=np.percentile(timings,[50,95,99]).tolist(),
        model_sha256=lock["model_sha256"]), indent=2))


if __name__ == "__main__":
    main()
