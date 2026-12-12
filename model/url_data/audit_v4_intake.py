"""Build a Vietnamese evidence supplement and check its fitness before any training."""

import csv
import gzip
from collections import Counter, defaultdict
from datetime import date
from zipfile import ZipFile

from prepare import DomainGroups, normalized_url, read_csv_member
from train_url import ROOT, groups, read_rows, sha256, verify_inputs, write_json
from url_v2 import REGRESSION, has_path, read_frozen
from url_v2_shape import MIN_TRAIN_PER_LABEL
from url_v3_data import OUT as V3, RAW, V2, read_json

OUT = ROOT / "processed" / "vn_v4_intake"
EVIDENCE = ROOT / "vn_advisories.json"
HOLD_FROM = date(2026, 10, 1)


def write_table(path, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def provenance(train, domains):
    subset = {r["source_id"]: r for r in train if r["source"] == "phishvn_core"}
    table = []
    with ZipFile(RAW / "phishvn.zip") as archive:
        for original in read_csv_member(archive, "data/dataset_url.csv"):
            ref = original["id"]
            if ref not in subset:
                continue
            row = subset[ref]
            label = {"phishing": "1", "benign": "0"}[original["label"]]
            url, group, _, _ = normalized_url(original["url"], domains)
            if (url.split("://", 1)[1], group, label) != (row["url_text"], row["group_id"], row["label"]):
                raise ValueError("Publisher row disagrees with the frozen training row")
            table.append(dict(source_id=ref, label=label, publisher_source=original["source"],
                              tier=original["tier"], label_source=original["label_source"],
                              collected_at_publisher=original["collected_at"], scraped_at=original["scraped_at"],
                              group_id=row["group_id"], shape="full" if has_path(row["url_text"]) else "host"))
    if len(table) != len(subset) or len({r["source_id"] for r in table}) != len(table):
        raise ValueError("Publisher join is incomplete or ambiguous")
    return table


def main():
    processed = ROOT / "processed"
    files, manifest = verify_inputs(processed)
    old, current = (read_json(folder / "split_lock.json") for folder in (V2, V3))
    release = read_json(V3 / "model_lock.json")
    if (manifest != old["old_dataset_manifest_sha256"] or sha256(V2 / "split_lock.json") != current["v2_split_sha256"]
            or sha256(V3 / "split_lock.json") != release["split_sha256"]):
        raise ValueError("Historical data locks disagree")
    audit = read_json(processed / "audit.json")
    for name in ("public_suffix_list.dat", "phishvn.zip", "phishtank_primary.csv.gz"):
        if sha256(RAW / name) != audit["input_sha256"][name]:
            raise ValueError(f"Raw checksum mismatch for {name}")
    domains = DomainGroups(RAW / "public_suffix_list.dat")
    train, val, ebbu = (read_frozen(V3, current, k) for k in ("train", "validation", "test_ebbu"))
    test = ebbu + read_frozen(V2, old, "test_phresh")
    for name in REGRESSION:
        test.extend(read_rows(processed, files, name))
    reserved = groups(test) | groups(val)
    train_groups = groups(train)
    history = defaultdict(set)

    def key(text):
        # V2/V3 url_text is already normalized and uses the same URL-key definition.
        return text.removeprefix("www.")

    for row in train + val + test:
        history[key(row["url_text"])].add(row["label"])
    # Check earlier processed sources as well, including opposite labels and quarantine.
    for file in files:
        for r in read_rows(processed, files, file.removesuffix(".csv.gz")):
            if r["label"] in ("0", "1"):
                history[key(r["url_text"])].add(r["label"])

    notices = read_json(EVIDENCE)
    rows, seen = [], defaultdict(list)
    for notice in notices:
        published = date.fromisoformat(notice["date"])
        for kind, label in (("official", "0"), ("phishing", "1")):
            for indicator in notice.get(kind, []):
                url, group, canonical, _ = normalized_url(indicator.replace("[.]", "."), domains)
                text = url.split("://", 1)[1]
                row = dict(indicator=indicator, label=label, publisher=notice["publisher"],
                           evidence_url=notice["evidence"], publication_date=published.isoformat(),
                           case_family=notice["case"], group_id=group, shape="full" if has_path(text) else "host",
                           status="")
                known = history.get(canonical, set())
                if known - {label}:
                    row["status"] = "historical_label_conflict"
                elif known:
                    row["status"] = "historical_exact"
                elif group in reserved:
                    row["status"] = "validation_or_test_domain"
                elif published >= HOLD_FROM:
                    row["status"] = "time_holdout" if group not in train_groups else "training_domain_in_later_period"
                else:
                    row["status"] = "development"
                seen[canonical].append(row)
                rows.append(row)
    for copies in seen.values():
        if len({r["label"] for r in copies}) > 1:
            for r in copies:
                r["status"] = "intake_label_conflict"
        else:
            for r in sorted(copies, key=lambda r: r["publication_date"])[1:]:
                r["status"] = "intake_duplicate"
    later = [r for r in rows if r["status"] == "time_holdout"]
    hold_domains = groups(later)
    hold_cases = {r["case_family"] for r in later}
    for r in rows:
        if r["status"] == "development" and (r["group_id"] in hold_domains or r["case_family"] in hold_cases):
            r["status"] = "time_holdout_family_or_domain"
    dev = [r for r in rows if r["status"] == "development"]
    if groups(dev) & (reserved | hold_domains) or groups(later) & (reserved | train_groups):
        raise ValueError("Domain isolation failed")

    source_rows = provenance(train, domains)
    pre_fit = {}
    for shape in ("host", "full"):
        counts = Counter(r["label"] for r in dev if r["shape"] == shape)
        pre_fit[shape] = {"benign": counts["0"], "phishing": counts["1"],
                          "eligible_under_existing_fit": min(counts["0"], counts["1"]) >= MIN_TRAIN_PER_LABEL}
    later_labels = Counter(r["label"] for r in later)
    # This is the eligibility rule already in fit_expert, applied to the new source.
    can_fit = any(v["eligible_under_existing_fit"] for v in pre_fit.values())
    later_two_labels = set(later_labels) == {"0", "1"}
    with gzip.open(RAW / "phishtank_primary.csv.gz", "rt", encoding="utf-8-sig", newline="") as f:
        feed_rows = 0
        vn_hosts = 0
        for r in csv.DictReader(f):
            feed_rows += 1
            try:
                _, group, _, _ = normalized_url(r["url"], domains)
            except ValueError:
                continue
            vn_hosts += group.endswith(".vn")
    OUT.mkdir(parents=True, exist_ok=True)
    write_table(OUT / "vn_advisory_rows.csv", rows)
    write_table(OUT / "phishvn_train_provenance.csv", source_rows)
    report = {"decision": "eligible_to_experiment" if can_fit and later_two_labels else "stop_before_training",
              "source_notices": len(notices), "intake_rows": len(rows), "train_rows_v3": len(train),
              "verified_provenance_joins": len(source_rows),
              "phishvn_train_profile": dict(Counter(r["shape"] + "_" + r["label"] for r in source_rows)),
              "publisher_sources_in_train": dict(Counter(r["publisher_source"] for r in source_rows)),
              "phishtank_snapshot": {"rows": feed_rows, "registrable_vn_rows": vn_hosts},
              "intake_labels": dict(Counter(r["label"] for r in rows)),
              "statuses": dict(Counter(r["status"] for r in rows)), "development_shape": pre_fit,
              "existing_minimum_per_source_shape_and_class": MIN_TRAIN_PER_LABEL,
              "publication_holdout_start": HOLD_FROM.isoformat(), "holdout_labels": dict(later_labels),
              "holdout_domains": len(hold_domains), "holdout_notice_families": len(hold_cases),
              "usable_new_source": can_fit, "later_holdout_has_both_labels": later_two_labels,
              "development_domains": len(groups(dev)), "development_notice_families": len({r["case_family"] for r in dev}),
              "sha256": {p.name: sha256(p) for p in (EVIDENCE, V3 / "split_lock.json",
                         OUT / "vn_advisory_rows.csv", OUT / "phishvn_train_provenance.csv")}}
    write_json(OUT / "pretrain_audit.json", report)
    print(report)
    return 0 if report["decision"] == "eligible_to_experiment" else 2


if __name__ == "__main__":
    raise SystemExit(main())
