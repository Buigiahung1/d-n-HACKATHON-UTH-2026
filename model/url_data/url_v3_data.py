"""Freeze the V2 splits and two additional training sources for a URL-only experiment."""

import csv
import json
from pathlib import Path

from prepare import DomainGroups, convert, deduplicate, record
from train_url import ROOT, groups, read_rows, sha256, targets, verify_disjoint, verify_inputs, write_json
from url_v2 import capped_train, read_frozen, stratified_dev_splits, write_rows

V2 = ROOT / "trained" / "url_v2"
OUT = ROOT / "trained" / "url_v3"
RAW = ROOT / "raw"
COMMIT = "d9491b06bee3713bcb7f3f8185bd65ba4141cf90"
# Pinned public mirror. Source README specifies 0 = benign, 1 = phishing.
INPUTS = {
    "phishfusion": ("PhishFusion.csv", 105752, "c8af8da76bb6a521fcb7515eab802fec450dd10eafdfb49593096dcc07f1de8c"),
    "phishstorm": ("phishstorm.csv", 95911, "6c262bec0011c9c139ab51a37dad10eee14deae9281ef56ea7bbe06a91492a16"),
    "ebbu2017": ("ebbu2017.csv", 73575, "6103c4aa16bf79f1f9fac071646b00110c6ecc81010c9c1afed75b9a1b7eafee"),
}


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def ingest(name, domains):
    remote, expected, checksum = INPUTS[name]
    path = RAW / ("transfer_" + name + ".csv")
    if sha256(path) != checksum:
        raise ValueError(f"Source checksum mismatch for {name}")
    with path.open(encoding="utf-8-sig", newline="") as handle:
        samples = list(csv.DictReader(handle))
    if len(samples) != expected or {r["phishing"] for r in samples} != {"0", "1"}:
        raise ValueError(f"Unexpected row count or labels for {name}")
    parsed, invalid = convert(enumerate(samples), lambda item: record(
        item[1]["url"], int(item[1]["phishing"]), name, item[0], domains))
    return parsed, {"source_file": remote, "sha256": checksum, "raw_rows": expected, "invalid": invalid}


def rows(records):
    return [{"url_text": r.url.split("://", 1)[1], "group_id": r.group_id, "source": r.source,
             "label": str(r.label), "first_seen": "", "source_id": r.source_id} for r in records]


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    lock_path = OUT / "split_lock.json"
    if lock_path.exists():
        raise FileExistsError("V3 splits already locked")
    previous = read_json(V2 / "split_lock.json")
    files, manifest = verify_inputs(ROOT / "processed")
    if manifest != previous["old_dataset_manifest_sha256"]:
        raise ValueError("Unexpected V2 input manifest")
    psl = RAW / "public_suffix_list.dat"
    if sha256(psl) != previous["public_suffix_list_sha256"]:
        raise ValueError("PSL checksum mismatch")
    domains = DomainGroups(psl)
    train, val, phresh = (read_frozen(V2, previous, s) for s in ("train", "validation", "test_phresh"))
    # Reserve every historical domain, including unused candidates and quarantined rows.
    reserved = groups(phresh) | groups(train) | groups(val)
    for name in files:
        reserved.update(groups(read_rows(ROOT / "processed", files, name.removesuffix(".csv.gz"))))
    source_stats = {}
    extra = []
    for name in ("phishfusion", "phishstorm"):
        parsed, source_stats[name] = ingest(name, domains)
        extra.extend(parsed)
    all_extra_domains = {r.group_id for r in extra}
    clean, conflicts, duplicates = deduplicate(extra)
    available = rows([r for r in clean if r.group_id not in reserved])
    for name in ("phishfusion", "phishstorm"):
        subset = [r for r in available if r["source"] == name]
        fit, calibration = stratified_dev_splits(subset, name)
        selected = capped_train(fit)
        train.extend(selected)
        val.extend(calibration)
        source_stats[name].update(eligible=len(subset), added_train=len(selected), added_validation=len(calibration))
    test, source_stats["ebbu2017"] = ingest("ebbu2017", domains)
    clean_test, test_conflicts, test_duplicates = deduplicate(test)
    external = rows([r for r in clean_test if r.group_id not in reserved and r.group_id not in all_extra_domains])
    source_stats["ebbu2017"].update(duplicates=test_duplicates, conflicting_rows=len(test_conflicts),
                                    excluded_domain_rows=len(clean_test) - len(external))
    for left, right in ((train, val), (train + val, external), (train + val, phresh), (phresh, external)):
        verify_disjoint(left, right, "V3 splits")
    for data in (train, val, external):
        if set(targets(data)) != {0, 1}:
            raise ValueError("Two labels required")
    lock = {"upstream_commit": COMMIT, "sources": source_stats, "extra_duplicate_rows": duplicates,
            "extra_conflicting_rows": len(conflicts), "extra_reserved_domain_rows": len(clean) - len(available),
            "v2_split_sha256": sha256(V2 / "split_lock.json"), "prepare_sha256": sha256(Path(__file__)),
            "files": {k: write_rows(OUT / f"{k}.csv.gz", v) for k, v in
                      (("train", train), ("validation", val), ("test_ebbu", external))}}
    write_json(lock_path, lock)
    print({k: v["rows"] for k, v in lock["files"].items()}, flush=True)


if __name__ == "__main__":
    main()
