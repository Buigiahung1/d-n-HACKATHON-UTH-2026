"""Measure paired changes at the locked review threshold, resampling whole domains."""

import numpy as np
from threadpoolctl import threadpool_limits

from train_url import sha256, targets, write_json
from url_v2 import read_frozen
from url_v2_shape import shape_outputs, url_shape
from url_v3 import checked_model, implementation, outputs
from url_v3_data import OUT, V2, read_json


def paired(rows, old, new):
    y = targets(rows)
    old_scores, old_cuts = shape_outputs(old, rows)
    method = outputs if any(e["mix"] for e in new.values()) else shape_outputs
    new_scores, new_cuts = method(new, rows)
    delta = ((new_scores >= new_cuts["review"]).astype(int)
             - (old_scores >= old_cuts["review"]).astype(int))
    neg, pos = y == 0, y == 1
    _, idx = np.unique([r["group_id"] for r in rows], return_inverse=True)
    per_domain = np.stack([np.bincount(idx, weights=v) for v in (neg, pos, delta * neg, delta * pos)])
    rng = np.random.default_rng(2026)
    draws = []
    n = per_domain.shape[1]
    for _ in range(600):
        neg_n, pos_n, d_fp, d_tp = per_domain[:, rng.integers(n, size=n)].sum(axis=1)
        draws.append([d_fp / neg_n, d_tp / pos_n])
    interval = np.quantile(draws, [0.025, 0.975], axis=0)
    result = {"domains": n, "bootstrap_iterations": 600}
    for i, (key, label_mask) in enumerate((("fpr", neg), ("recall", pos))):
        result[key] = {"v3_minus_v2_shape": float(delta[label_mask].mean()), "ci95": interval[:, i].tolist()}
    for shape in ("host", "full"):
        mask = np.array([url_shape(r) == shape for r in rows])
        result[shape] = {"positives": int((mask & pos).sum()), "negatives": int((mask & neg).sum()),
                         "additional_detections": int(delta[mask & pos].sum()),
                         "additional_false_alerts": int(delta[mask & neg].sum())}
    return result


def main():
    release = read_json(OUT / "model_lock.json")
    split = read_json(OUT / "split_lock.json")
    if (release["implementation"] != implementation() or release["split_sha256"] != sha256(OUT / "split_lock.json")
            or split["v2_split_sha256"] != sha256(V2 / "split_lock.json")):
        raise ValueError("Input locks do not match")
    new = checked_model(OUT, "url_v3.joblib", release["model_sha256"])
    old = checked_model(V2, "url_v2_shape.joblib", read_json(V2 / "shape_model_lock.json")["model_sha256"])
    with threadpool_limits(limits=2):
        results = {name: paired(read_frozen(folder, lock, key), old, new) for name, folder, lock, key in (
            ("ebbu_external", OUT, split, "test_ebbu"),
            ("phresh_regression", V2, read_json(V2 / "split_lock.json"), "test_phresh"))}
    write_json(OUT / "paired_errors.json", results)


if __name__ == "__main__":
    main()
