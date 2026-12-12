"""Reproduce the grouped experiment from the two locked development CSVs."""
import csv
import itertools
import json
import platform
import tempfile
import time
import warnings
from importlib.metadata import version
from pathlib import Path

import joblib
import numpy as np
from sklearn.exceptions import ConvergenceWarning
from sklearn.model_selection import StratifiedGroupKFold

import run_baseline as base
from sms_preprocessing import PREPROCESSING_SPEC_VERSION, comparison_text, preprocess_message

OUT = Path(__file__).parent / "group_cv_v1"
THRESHOLDS = (.20, .25, .30, .35, .40, .45, .50, .55, .60)


def score(y, probabilities, threshold):
    pred = probabilities >= threshold
    tn, fp, fn, tp = (int(np.sum((y == a) & (pred == b)))
                      for a, b in ((0, 0), (0, 1), (1, 0), (1, 1)))
    return dict(n0=tn+fp, n1=fn+tp, tn=tn, fp=fp, fn=fn, tp=tp,
                precision=tp/max(tp+fp, 1), recall=tp/max(tp+fn, 1),
                f1=2*tp/max(2*tp+fp+fn, 1), f2=5*tp/max(5*tp+fp+4*fn, 1))


def preflight():
    manifest = json.loads(base.MANIFEST_PATH.read_text(encoding="utf8"))
    if PREPROCESSING_SPEC_VERSION != manifest["preprocessing_spec_version"] or PREPROCESSING_SPEC_VERSION != "1.1.0":
        raise ValueError("Preprocessing version mismatch")
    stats, splits = {}, []
    for name, path in (("train", base.TRAIN_PATH), ("validation", base.VALIDATION_PATH)):
        digest = base.sha256_file(path)
        if digest != manifest["outputs"][name]["sha256"]:
            raise ValueError(f"Hash mismatch: {name}")
        rows = base.load_split(path)
        labels = {}
        for row in rows:
            if (not row["text"] or preprocess_message(row["text"]) != row["text"] or
                    not row["group_id"] or labels.setdefault(row["group_id"], row["label"]) != row["label"]):
                raise ValueError(f"Invalid text/group in {name}")
        splits.append(rows)
        stats[name] = dict(rows=len(rows), groups=len(labels), sha256=digest,
                           duplicates=len(rows)-len({r["text"] for r in rows}),
                           n1=sum(r["label"]=="1" for r in rows))
    for key in ("text", "group_id", "source_row"):
        if {r[key] for r in splits[0]} & {r[key] for r in splits[1]}:
            raise ValueError(f"Cross-split overlap: {key}")
    if {comparison_text(r["text"]) for r in splits[0]} & {comparison_text(r["text"]) for r in splits[1]}:
        raise ValueError("Cross-split comparison text overlap")
    return splits, stats


def fit(config, x, y, cache, warning_log, stage):
    pipe = base.make_pipeline(config["C"], config["min_df"], config["class_weight"])
    pipe.set_params(tfidf__ngram_range=(config["min_n"], 5), memory=cache)
    with warnings.catch_warnings(record=True) as caught:
        warnings.simplefilter("always", ConvergenceWarning)
        pipe.fit(x, y)
    warning_log.extend(dict(stage=stage, config=config, warning=str(w.message)) for w in caught)
    pipe.memory = None
    return pipe


def main():
    start = time.perf_counter()
    (train, val), stats = preflight()
    baseline_hash = base.sha256_file(base.MODEL_PATH)
    baseline_result = json.loads(base.RESULTS_PATH.read_text(encoding="utf8"))
    if baseline_hash != baseline_result["model_sha256"]:
        raise ValueError("Baseline hash mismatch")
    x, y, g = (np.array([r[k] for r in train]) for k in ("text", "label", "group_id"))
    y = y.astype(int)
    xv = [r["text"] for r in val]
    yv = np.array([int(r["label"]) for r in val])
    reps = base.representative_indices(val)
    k = min(5, *(len(set(g[y == label])) for label in (0, 1)))
    while k >= 2:
        folds = list(StratifiedGroupKFold(k, shuffle=True, random_state=base.SEED).split(x, y, groups=g))
        if all(len(set(y[a])) == len(set(y[b])) == 2 and not set(g[a]) & set(g[b]) for a,b in folds):
            break
        k -= 1
    else:
        raise ValueError("Insufficient independent groups")
    grid, sweep, warning_log = [], [], []
    best_key = None
    with tempfile.TemporaryDirectory() as cache:
        for n, df, c, weight in itertools.product((3, 2), (2, 3), (.1, 1, 10), (None, "balanced")):
            cfg = dict(min_n=n, min_df=df, C=c, class_weight=weight)
            held, fitted = [], []
            oof = np.empty(len(y))
            for i, (a, b) in enumerate(folds):
                pipe = fit(cfg, x[a], y[a], cache, warning_log, f"fold-{i+1}")
                oof[b] = pipe.predict_proba(x[b])[:, 1]
                held.append(score(y[b], oof[b], .5))
                fitted.append(score(y[a], pipe.predict_proba(x[a])[:, 1], .5))
            grid.append(dict(id=len(grid)+1, config=cfg, folds=held, fit_folds=fitted,
                             cv={key:float(np.mean([m[key] for m in held])) for key in ("precision","recall","f1")},
                             fit_f1=float(np.mean([m["f1"] for m in fitted])),
                             std=float(np.std([m["f1"] for m in held])), oof=oof))
        grid.sort(key=lambda r:(-r["cv"]["f1"], -r["cv"]["recall"], r["id"]))
        for row in grid[:3]:
            pipe = fit(row["config"], x, y, cache, warning_log, "refit")
            probabilities = pipe.predict_proba(xv)[:, 1]
            for t in THRESHOLDS:
                m = score(yv, probabilities, t)
                sweep.append(dict(id=row["id"], threshold=t, **m))
                key = (m["f2"], -m["fn"], -m["fp"], row["cv"]["f1"])
                if best_key is None or key > best_key:
                    best_key = key
                    winner, chosen, threshold, pv = pipe, row, t, probabilities

    baseline = joblib.load(base.MODEL_PATH)
    measures = {}
    for label, pipe, t in (("selected", winner, threshold), ("baseline", baseline["pipeline"], baseline["threshold"])):
        probs = pipe.predict_proba(xv)[:, 1]
        measures[label] = dict(train=score(y, pipe.predict_proba(x)[:,1], t),
                               validation=score(yv, probs, t), representative=score(yv[reps], probs[reps], t))
    measures["selected"]["oof"] = score(y, chosen["oof"], threshold)
    for row in grid:
        del row["oof"]
    # Keep only error locators and allowlisted theme descriptions.
    themes = (("otp", "xác thực OTP"), ("ngân hàng", "ngân hàng"), ("khao sat", "khảo sát"),
              ("khoan vay", "khoản vay"), ("mã", "tin có mã"), ("ưu đãi", "ưu đãi"))
    errors = [dict(row=r["source_row"], kind="FP" if yv[i]==0 else "FN",
                   theme=next((s for word,s in themes if word in r["text"].lower()), "đã ẩn nội dung"),
                   probability=float(pv[i])) for i,r in enumerate(val) if (pv[i]>=threshold)!=yv[i]]
    OUT.mkdir(exist_ok=True)
    bundle = dict(pipeline=winner, preprocessing_spec_version=PREPROCESSING_SPEC_VERSION,
                  threshold=threshold, config=chosen["config"])
    joblib.dump(bundle, OUT/"model.joblib", compress=3)
    data = dict(seed=base.SEED, folds=k, seconds=time.perf_counter()-start, statistics=stats,
                preprocessing=PREPROCESSING_SPEC_VERSION, versions={pkg:version(pkg) for pkg in
                ("scikit-learn","numpy","scipy","joblib")}, python=platform.python_version(),
                config=chosen["config"], selected_id=chosen["id"], threshold=threshold,
                grid=grid, validation_thresholds=sweep, metrics=measures, errors=errors,
                warnings=warning_log, baseline_sha256=baseline_hash, model_sha256=base.sha256_file(OUT/"model.joblib"))
    (OUT/"results.json").write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf8")
    from group_cv_report import render
    (OUT/"report.md").write_text(render(data), encoding="utf8")
    print(json.dumps({k:data[k] for k in ("selected_id","config","threshold","seconds","metrics","warnings")}))


if __name__ == "__main__":
    main()
