"""Refit V3's selected linear experts after the Vietnamese intake audit passes."""

import csv
from pathlib import Path

import joblib
from threadpoolctl import threadpool_limits

from audit_v4_intake import EVIDENCE, OUT as INTAKE
from prepare import DomainGroups, normalized_url
from train_url import ROOT, read_rows, sha256, verify_disjoint, verify_inputs, write_json
from url_v2 import REGRESSION, digest, read_frozen, write_rows
from url_v2_shape import by_shape, calibrate, expert_scores, fit_expert, shape_outputs
from url_v3 import BUDGETS, assess, checked_model
from url_v3_data import OUT as V3, V2, read_json

OUT = ROOT / "trained" / "url_v4"


def main():
    OUT.mkdir(exist_ok=True)
    if (OUT / "model_lock.json").exists():
        raise FileExistsError("V4 already locked")
    audit_path = INTAKE / "pretrain_audit.json"
    audit = read_json(audit_path)
    csv_path = INTAKE / "vn_advisory_rows.csv"
    for path in (csv_path, EVIDENCE, V3 / "split_lock.json"):
        if sha256(path) != audit["sha256"][path.name]:
            raise ValueError("Audit input changed")
    if audit["decision"] != "eligible_to_experiment":
        raise ValueError("Pre-training audit failed")
    psl = ROOT / "raw/public_suffix_list.dat"
    previous = read_json(V3 / "model_lock.json")
    if sha256(psl) != previous["psl_sha256"] or sha256(V3 / "split_lock.json") != previous["split_sha256"]:
        raise ValueError("Baseline inputs changed")
    domains = DomainGroups(psl)
    split = read_json(V3 / "split_lock.json")
    train, val = (read_frozen(V3, split, k) for k in ("train", "validation"))
    hold = []
    with csv_path.open(encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            if r["status"] not in {"development", "time_holdout"}:
                continue
            url, group, _, _ = normalized_url(r["indicator"].replace("[.]", "."), domains)
            row = dict(url_text=url.split("://", 1)[1], group_id=group, label=r["label"],
                       source="vn_advisories", source_id=digest(r["indicator"]), first_seen="", language="")
            if r["status"] == "time_holdout":
                hold.append(row)
            elif audit["development_shape"][r["shape"]]["eligible_under_existing_fit"]:
                train.append(row)
    verify_disjoint(train, val, "V4 train and calibration")
    verify_disjoint(train + val, hold, "V4 time holdout")
    files, manifest = verify_inputs(ROOT / "processed")
    v2split = read_json(V2 / "split_lock.json")
    if manifest != v2split["old_dataset_manifest_sha256"] or sha256(V2 / "split_lock.json") != split["v2_split_sha256"]:
        raise ValueError("Regression inputs changed")
    cohorts = {k: read_rows(ROOT / "processed", files, k) for k in REGRESSION}
    cohorts.update(ebbu=read_frozen(V3, split, "test_ebbu"), phresh=read_frozen(V2, v2split, "test_phresh"),
                   vn_later=hold)
    for name, rows in cohorts.items():
        verify_disjoint(train + val, rows, name)
    write_json(OUT / "split_lock.json", dict(audit_sha256=sha256(audit_path), validation_sha256=split["files"]["validation"]["sha256"],
        files={k: write_rows(OUT / (k + ".csv.gz"), rows) for k, rows in (("train", train), ("vn_later", hold))}))
    model = {}
    for shape in ("host", "full"):
        # Pool the advisory observations with the Vietnamese weighting stratum. Giving a
        # small bulletin the same total weight as an entire historical corpus is unstable.
        subset = [dict(r, source="phishvn_core") if r["source"] == "vn_advisories" else r
                  for r in by_shape(train, shape)]
        expert = fit_expert(subset, shape)
        cal = [r for r in by_shape(val, shape) if int(digest("v3-cal:" + r["group_id"])[:8], 16) % 2 == 0]
        score = expert_scores(expert, cal)
        for tier, budget in BUDGETS.items():
            expert[tier] = calibrate(score, cal, budget)
        model[shape] = expert
    path = OUT / "url_v4.joblib"
    joblib.dump(model, path, compress=3)
    write_json(OUT / "model_lock.json", dict(model_sha256=sha256(path), psl_sha256=sha256(psl),
        split_sha256=sha256(OUT / "split_lock.json"), code_sha256=sha256(Path(__file__))))
    new = checked_model(OUT, path.name, read_json(OUT / "model_lock.json")["model_sha256"])
    old = checked_model(V3, "url_v3.joblib", previous["model_sha256"])
    if any(e["mix"] != 0 for e in old.values()):
        raise ValueError("Expected linear V3 baseline")
    report = {}
    for name, rows in cohorts.items():
        report[name] = {v: assess(rows, *shape_outputs(m, rows)) for v, m in (("v3", old), ("v4", new))}
        print(name, {v: (x["review"]["recall"], x["review"]["fpr"]) for v, x in report[name].items()}, flush=True)
    write_json(OUT / "metrics.json", report)


if __name__ == "__main__":
    with threadpool_limits(limits=2):
        main()
