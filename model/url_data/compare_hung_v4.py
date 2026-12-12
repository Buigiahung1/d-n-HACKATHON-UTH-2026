"""Compare the supplied URL release and Kim V4 on shared, development-disjoint rows."""

import argparse
import csv
import gzip
import importlib.util
import json
import sys
from collections import Counter
from pathlib import Path

import joblib
import numpy as np
from sklearn.metrics import roc_curve
from threadpoolctl import threadpool_limits

from prepare import DomainGroups, normalized_url
from train_url import ROOT, groups, metrics, read_rows, sha256, verify_disjoint, verify_inputs, write_json
from url_v2 import REGRESSION, read_frozen
from url_v2_shape import shape_outputs
from url_v3_data import V2, read_json

OUT = ROOT / "comparison_hung_v4"


def load_csv(path):
    with gzip.open(path, "rt", encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream))


def main(hung_root):
    OUT.mkdir(exist_ok=True)
    hung = hung_root / "model/url"
    manifest = read_json(hung_root / "URL_RELEASE_MANIFEST.json")
    for name, meta in manifest["files"].items():
        if sha256(hung_root / name) != meta["sha256"]:
            raise ValueError(f"Release hash mismatch for {name}")
    selection = read_json(hung / "artifacts/selection_lock.json")
    family = selection["selected_family"]
    chosen = selection["families"][family]
    artifact = hung / f"artifacts/{family}.joblib"
    if sha256(artifact) != chosen["model_joblib_sha256"]:
        raise ValueError("Hung artifact hash mismatch")
    spec_path = hung / "url_features.py"
    if sha256(spec_path) != selection["feature_module_sha256"]:
        raise ValueError("Hung feature code hash mismatch")
    spec = importlib.util.spec_from_file_location("hung_url_features", spec_path)
    features = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = features
    spec.loader.exec_module(features)
    # Runtime abstention rules are applied before comparing classification quality.
    sys.path.insert(0, str(hung))
    import predict as hung_predict

    model_hung = joblib.load(artifact)
    v4 = ROOT / "trained/url_v4"
    lock4 = read_json(v4 / "model_lock.json")
    if (sha256(v4 / "url_v4.joblib") != lock4["model_sha256"]
            or sha256(v4 / "split_lock.json") != lock4["split_sha256"]):
        raise ValueError("Kim V4 locks differ")
    model_kim = joblib.load(v4 / "url_v4.joblib")
    psl = ROOT / "raw/public_suffix_list.dat"
    split_hung = read_json(hung / "data/split_manifest.json")
    if sha256(psl) != lock4["psl_sha256"] or sha256(psl) != split_hung["psl_sha256"]:
        raise ValueError("Different Public Suffix List")
    for key, meta in split_hung["splits"].items():
        if sha256(hung / f"data/{key}.csv.gz") != meta["sha256"]:
            raise ValueError(f"Hung split checksum mismatch for {key}")
    domains = DomainGroups(psl)

    def convert_hung(name):
        result = []
        for row in load_csv(hung / f"data/{name}.csv.gz"):
            parsed = features.parse_url(row["url"])
            group = parsed.host if parsed.ipv4 or parsed.ipv6 else domains.registrable(parsed.host)
            result.append(dict(url_text=row["url"], group_id=group, label=row["label"],
                               input_url=row["url"]))
        return result

    hung_dev = convert_hung("train") + convert_hung("validation")
    v3 = ROOT / "trained/url_v3"
    s3 = read_json(v3 / "split_lock.json")
    s4 = read_json(v4 / "split_lock.json")
    if sha256(v3 / "validation.csv.gz") != s4["validation_sha256"]:
        raise ValueError("V4 validation hash differs")
    kim_dev = read_frozen(v4, s4, "train") + read_frozen(v3, s3, "validation")
    forbidden = groups(hung_dev) | groups(kim_dev)
    audit = {"hung_release_verified_files": len(manifest["files"]), "hung_model": family,
             "hung_threshold": chosen["threshold"], "hung_artifact_sha256": sha256(artifact),
             "kim_artifact_sha256": sha256(v4 / "url_v4.joblib"),
             "kim_thresholds": {shape: {k: float(e[k]) for k in ("review", "strong")} for shape, e in model_kim.items()},
             "environment": {"python": sys.version, "numpy": np.__version__},
             "comparison_policy": "Frozen thresholds. Identical supplied URL per pair. Exclude both development-domain sets. Runtime abstentions excluded for both and counted.",
             "kim_input_limitation": "Kim benchmarks already normalize URL and redact selected query values. Both models receive this same representation.",
             "hung_published_evaluation": read_json(hung / "artifacts/evaluation.json"),
             "kim_published_evaluation": read_json(v4 / "metrics.json"),
             "cohorts": {}}
    old = read_json(V2 / "split_lock.json")
    files, hash_old = verify_inputs(ROOT / "processed")
    if hash_old != old["old_dataset_manifest_sha256"]:
        raise ValueError("Kim regression inputs differ")
    cohorts = {k: read_rows(ROOT / "processed", files, k) for k in REGRESSION}
    cohorts.update(ebbu=read_frozen(v3, s3, "test_ebbu"),
                   phresh=read_frozen(V2, old, "test_phresh"),
                   hung_test=convert_hung("test"))
    # Directly reproduce Hưng's own locked test before comparing filtered cohorts.
    original = cohorts["hung_test"]
    x = np.array([features.extract_features(r["input_url"]) for r in original])
    check = metrics(np.array([int(r["label"]) for r in original]), model_hung.predict_proba(x)[:, 1], chosen["threshold"])
    published = audit["hung_published_evaluation"]["test"][family]["metrics"]["rows"]
    for name in ("tp", "tn", "fp", "fn"):
        if check[name] != published[name]:
            raise ValueError("Hung original test could not be reproduced")
    audit["hung_original_test_reproduced"] = check

    table = []
    for name, rows in cohorts.items():
        eligible = [r for r in rows if r["group_id"] not in forbidden]
        exclusions = Counter()
        shared, vectors = [], []
        for r in eligible:
            url = r.get("input_url", "https://" + r["url_text"])
            try:
                normalized, group, _, _ = normalized_url(url, domains)
                parsed = features.parse_url(url)
                reason = hung_predict.unavailable_reason(url, parsed)
                if reason:
                    exclusions[reason] += 1
                    continue
                vector = features.features_from_parsed(parsed)
            except (features.UnsupportedUrl, ValueError) as error:
                exclusions[str(error)] += 1
                continue
            shared.append(dict(r, url_text=normalized.split("://", 1)[1]))
            vectors.append(vector)
        verify_disjoint(shared, hung_dev + kim_dev, name)
        if not shared:
            raise ValueError(f"No shared supported URLs for {name}")
        y = np.array([int(r["label"]) for r in shared])
        hs = model_hung.predict_proba(np.array(vectors))[:, 1]
        ks, cuts = shape_outputs(model_kim, shared)
        measures = {"hung_rf": metrics(y, hs, chosen["threshold"]),
                    "kim_v4_review": metrics(y, ks - cuts["review"], 0.0),
                    "kim_v4_strong": metrics(y, ks - cuts["strong"], 0.0)}
        for label, score in (("hung_rf", hs), ("kim_v4_review", ks - cuts["review"])):
            if len(set(y)) == 2:
                fpr, tpr, _ = roc_curve(y, score, drop_intermediate=False)
                measures[label]["diagnostic_recall_at_fpr"] = {
                    str(b): float(tpr[fpr <= b].max()) for b in (.01, .03, .05)}
        result = dict(original_rows=len(rows), excluded_dev_domain=len(rows) - len(eligible),
                      runtime_abstentions=dict(exclusions), shared_rows=len(shared),
                      domains=len(groups(shared)), metrics=measures)
        audit["cohorts"][name] = result
        for label, m in measures.items():
            table.append(dict(dataset=name, model=label, **{k:m[k] for k in
                         ("rows", "negatives", "positives", "accuracy", "precision", "recall", "f1", "fpr", "tp", "fp", "tn", "fn")}))
        print(name, len(shared), {k:(round(m["recall"], 4), m["fpr"]) for k, m in measures.items()}, flush=True)
    write_json(OUT / "comparison.json", audit)
    with (OUT / "comparison.csv").open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(table[0]))
        writer.writeheader()
        writer.writerows(table)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("hung_root", type=Path)
    args = parser.parse_args()
    with threadpool_limits(limits=2):
        main(args.hung_root)
