"""Audit recorded URL strings and build offline training/evaluation datasets."""

import argparse
import csv
import gzip
import hashlib
import io
import ipaddress
import json
import re
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass, replace
from datetime import date, datetime
from functools import lru_cache
from pathlib import Path
from urllib.parse import unquote, urlsplit, urlunsplit
from zipfile import ZipFile

import idna
from openpyxl import load_workbook

FOLDER = Path(__file__).resolve().parent
SPLITS = ("train", "val", "test")
FIELDS = ("url", "url_text", "label", "group_id", "source", "source_id",
          "tier", "first_seen", "split", "scheme_observed")
WEB_SCHEME = re.compile(r"^https?://", re.IGNORECASE)
ANY_SCHEME = re.compile(r"^[A-Za-z][A-Za-z0-9+.-]*://")
PERCENT = re.compile(r"%([0-9A-Fa-f]{2})")
SECRET_KEY = re.compile(
    r"(?:^|[._-])(?:access|refresh|auth|token|otp|password|secret|session|sid|"
    r"email|phone|mobile|account|signature|key)(?:$|[._-])", re.IGNORECASE,
)


def sha_file(path):
    with path.open("rb") as handle:
        return hashlib.file_digest(handle, "sha256").hexdigest()


@lru_cache(maxsize=65536)
def ascii_domain(value):
    return idna.encode(value, uts46=True, std3_rules=True).decode("ascii").lower()


class DomainGroups:
    def __init__(self, path):
        self.rules = set()
        for line in path.read_text(encoding="utf-8").splitlines():
            rule = line.strip()
            if not rule or rule.startswith("//"):
                continue
            plain = rule.lstrip("!*.")
            self.rules.add(rule[:len(rule) - len(plain)] + idna.encode(plain, uts46=True).decode())
        if not {"com", "com.vn", "github.io"} <= self.rules:
            raise ValueError("Incomplete Public Suffix List snapshot")

    def registrable(self, host):
        parts = host.split(".")
        suffix_length = 1
        for index in range(len(parts)):
            suffix = ".".join(parts[index:])
            length = len(parts) - index
            if "!" + suffix in self.rules:
                return suffix
            if suffix in self.rules:
                suffix_length = max(suffix_length, length)
            if index and "*." + suffix in self.rules:
                suffix_length = max(suffix_length, length + 1)
        return ".".join(parts[-suffix_length - 1:])


def canonical_percent(value):
    def normalize(match):
        char = chr(int(match[1], 16))
        if char.isascii() and (char.isalnum() or char in "-._~"):
            return char
        return "%" + match[1].upper()

    return PERCENT.sub(normalize, value)


def normalized_url(value, domains):
    """Return a display-independent URL, grouping identifier, and dedup key."""
    if not isinstance(value, str) or not value.strip():
        raise ValueError("empty")
    value = value.strip()
    if len(value) > 8192:
        raise ValueError("too_long")
    if any(char.isspace() or ord(char) < 32 or ord(char) == 127 for char in value) or "\\" in value:
        raise ValueError("ambiguous_whitespace_or_backslash")
    scheme_observed = bool(WEB_SCHEME.match(value))
    if ANY_SCHEME.match(value) and not scheme_observed:
        raise ValueError("unsupported_scheme")
    if not scheme_observed:
        value = "https:" + value if value.startswith("//") else "https://" + value
    try:
        parsed = urlsplit(value)
        if not parsed.hostname or "%" in parsed.hostname:
            raise ValueError
        port = parsed.port
        host = parsed.hostname.removesuffix(".")
        try:
            address = ipaddress.ip_address(host)
        except ValueError:
            address = None
        if address is None:
            host = ascii_domain(host)
            if "." not in host or host.rsplit(".", 1)[1].isdigit():
                raise ValueError
            group = domains.registrable(host)
        else:
            host = address.compressed
            group = host
    except (ValueError, UnicodeError):
        raise ValueError("invalid_host_or_port") from None

    if parsed.scheme == "https" and port == 443 or parsed.scheme == "http" and port == 80:
        port = None
    port_text = f":{port}" if port is not None else ""
    netloc = (f"[{host}]" if ":" in host else host) + port_text
    path = canonical_percent(parsed.path or "/")
    query_parts = []
    for field in canonical_percent(parsed.query).split("&"):
        name, equal, value = field.partition("=")
        if equal and SECRET_KEY.search(unquote(name)):
            value = "REDACTED"
        query_parts.append(name + equal + value)
    query = "&".join(query_parts)
    url = urlunsplit((parsed.scheme, netloc, path, query, ""))
    key = host.removeprefix("www.") + port_text + path + ("?" + query if query else "")
    return url, group, key, scheme_observed


def first_seen(value):
    if not value:
        return ""
    if "/" in value:
        return datetime.strptime(value, "%d/%m/%Y").date().isoformat()
    return date.fromisoformat(value[:10]).isoformat()


@dataclass(frozen=True, slots=True)
class Record:
    url: str
    label: int | str
    group_id: str
    key: str
    source: str
    source_id: str
    tier: str
    first_seen: str
    split: str
    scheme_observed: bool


def record(raw_url, label, source, source_id, domains, *, tier="", observed="", split=""):
    url, group, key, observed_scheme = normalized_url(raw_url, domains)
    return Record(url, label, group, key, source, str(source_id), tier, first_seen(observed),
                  split, observed_scheme)


def read_csv_member(archive, member):
    with archive.open(member) as handle:
        yield from csv.DictReader(io.TextIOWrapper(handle, encoding="utf-8-sig", newline=""))


def convert(rows, transform):
    usable = []
    rejected = Counter()
    for row in rows:
        try:
            usable.append(transform(row))
        except ValueError as error:
            rejected[str(error)] += 1
    return usable, dict(rejected)


def split_overlaps(records):
    groups = {s: set() for s in SPLITS}
    keys = {s: set() for s in SPLITS}
    for row in records:
        groups[row.split].add(row.group_id)
        keys[row.split].add(row.key)
    return {
        f"{a}-{b}": {
            "groups": len(groups[a] & groups[b]),
            "urls": len(keys[a] & keys[b]),
        }
        for index, a in enumerate(SPLITS) for b in SPLITS[index + 1:]
    }


def deduplicate(records):
    keys = defaultdict(list)
    for row in records:
        keys[row.key].append(row)
    cleaned = []
    conflicts = []
    duplicates = 0
    for copies in keys.values():
        if len({row.label for row in copies}) > 1:
            conflicts.extend(copies)
            continue
        duplicates += len(copies) - 1
        # Prefer source confidence, then dated evidence with the earliest known observation.
        cleaned.append(min(copies, key=lambda r: (
            {"gold": 0, "silver": 1, "bronze": 2}.get(r.tier, 3),
            r.first_seen or "9999-12-31", r.source_id,
        )))
    return cleaned, conflicts, duplicates


def summarize(rows):
    seen = [row.first_seen for row in rows if row.first_seen]
    groups = Counter(row.group_id for row in rows)
    return {
        "rows": len(rows),
        "labels": dict(Counter(str(row.label) for row in rows)),
        "groups": len(groups),
        "largest_group_rows": max(groups.values(), default=0),
        "dated_rows": len(seen),
        "first_seen_range": [min(seen), max(seen)] if seen else [],
        "without_path_or_query": sum(urlsplit(r.url).path == "/" and not urlsplit(r.url).query for r in rows),
        "explicit_scheme": sum(r.scheme_observed for r in rows),
    }


def by_split(rows):
    return {split: summarize([r for r in rows if r.split == split]) for split in SPLITS}


def by_label(rows):
    return {str(label): summarize([r for r in rows if r.label == label]) for label in (0, 1)}


def assert_isolated(rows):
    if len({r.key for r in rows}) != len(rows) or any(
        count for pair in split_overlaps(rows).values() for count in pair.values()
    ):
        raise ValueError("URL or registrable domain crosses dataset partitions")


def temporal_audit(rows):
    # PhishVN dates mix source-attested detections and registry dates. Inspect
    # phishing separately. An undated variant stays without an invented date.
    report = {}
    for label in (0, 1):
        eligible = [r for r in rows if r.label == label]
        report[str(label)] = by_split(eligible)
    return report


def temporal_core_split(rows):
    # Calendar windows are fixed before model training. Undated rows cannot be
    # assigned to them. Keep each registrable domain in its first eligible window.
    val_start, test_start = "2023-01-01", "2024-01-01"
    dated = [r for r in rows if r.first_seen]
    first_by_group = {}
    for row in dated:
        first_by_group[row.group_id] = min(row.first_seen, first_by_group.get(row.group_id, row.first_seen))

    def window(day):
        return "train" if day < val_start else "val" if day < test_start else "test"

    result = [replace(r, split=window(r.first_seen)) for r in dated
              if window(r.first_seen) == window(first_by_group[r.group_id])]
    assert_isolated(result)
    stats = by_split(result)
    if any(len(info["labels"]) < 2 for info in stats.values()):
        raise ValueError("Temporal windows must contain both labels")
    if not (stats["train"]["first_seen_range"][1] < stats["val"]["first_seen_range"][0]
            and stats["val"]["first_seen_range"][1] < stats["test"]["first_seen_range"][0]):
        raise ValueError("Date overlap in temporal windows")
    return result, {
        "validation_start": val_start, "test_start": test_start,
        "undated_excluded": len(rows) - len(dated),
        "later_rows_from_earlier_groups_excluded": len(dated) - len(result),
        "splits": stats, "split_overlap": split_overlaps(result),
    }


def load_phishvn(raw, domains):
    with ZipFile(raw / "phishvn.zip") as archive:
        manifest = archive.read("MANIFEST.txt").decode("utf-8")
        members = ["data/dataset_url.csv", "data/url_duplicates.csv",
                   *(f"data/splits/url_{split}.csv" for split in SPLITS)]
        for member in members:
            expected = re.search(r"^([a-f0-9]{64})\s+" + re.escape(member) + r"\s", manifest, re.M)
            if not expected or hashlib.sha256(archive.read(member)).hexdigest() != expected[1]:
                raise ValueError(f"PhishVN hash mismatch: {member}")
        rows = list(read_csv_member(archive, members[0]))
        original_counts = Counter(row["split"] for row in rows)
        official = {row["id"]: row["split"] for row in rows}
        if len(official) != len(rows):
            raise ValueError("Duplicate PhishVN row IDs")
        for split, member in zip(SPLITS, members[2:]):
            observed = {r["id"]: r["split"] for r in read_csv_member(archive, member)}
            if observed != {key: value for key, value in official.items() if value == split}:
                raise ValueError(f"Unexpected PhishVN split rows: {split}")
        marked_duplicates = list(read_csv_member(archive, members[1]))

    parsed, rejected = convert(rows, lambda r: record(
        r["url"], {"benign": 0, "phishing": 1}[r["label"]], "phishvn:" + r["source"],
        r["id"], domains, tier=r["tier"], observed=r["collected_at"], split=r["split"],
    ))
    dropped_ids = {row["drop_id"] for row in marked_duplicates}
    if len(dropped_ids) != len(marked_duplicates) or any(
        official.get(row["keep_id"]) != row["split"] or official.get(row["drop_id"]) != row["split"]
        for row in marked_duplicates
    ):
        raise ValueError("Invalid publisher duplicate mapping")
    cleaned, conflicts, duplicates = deduplicate(r for r in parsed if r.source_id not in dropped_ids)
    # A stricter PSL or canonical URL can reveal overlaps hidden in source grouping.
    memberships = defaultdict(set)
    for row in parsed:
        memberships[row.group_id].add(row.split)
    overlapping_groups = {group for group, splits in memberships.items() if len(splits) > 1}
    clean = [r for r in cleaned if r.group_id not in overlapping_groups]
    assert_isolated(clean)
    core = [r for r in clean if r.tier in {"gold", "silver"}]
    bronze_eval = [r for r in clean if r.tier == "bronze" and r.split == "test"]
    return core, bronze_eval, conflicts, clean, {
        "publisher_hashes_verified": len(members), "original_split_counts": dict(original_counts),
        "original_reparsed_overlap": split_overlaps(parsed), "invalid": rejected,
        "publisher_duplicates": len(marked_duplicates),
        "publisher_duplicates_among_parseable": sum(r.source_id in dropped_ids for r in parsed),
        "additional_duplicates": duplicates, "additional_conflict_rows": len(conflicts),
        "quarantined_cross_split_groups": len(overlapping_groups),
        "quarantined_cross_split_rows": len(cleaned) - len(clean),
        "clean_core_by_split": by_split(core), "core_dates_by_label": temporal_audit(core),
        "clean_core_overlap": split_overlaps(core), "bronze_test": summarize(bronze_eval),
    }


def group_split(rows):
    def assign(row):
        digest = hashlib.sha256(("url-data-v1:" + row.group_id).encode()).digest()
        bucket = int.from_bytes(digest[:8], "big") % 100
        return replace(row, split="train" if bucket < 70 else "val" if bucket < 85 else "test")

    split = [assign(r) for r in rows]
    assert_isolated(split)
    if any(len(counts["labels"]) < 2 for counts in by_split(split).values()):
        raise ValueError("Grouping left a split without both labels")
    return split


def load_phiusiil(raw, domains):
    with ZipFile(raw / "phiusiil.zip") as archive:
        rows, rejected = convert(enumerate(read_csv_member(archive, "PhiUSIIL_Phishing_URL_Dataset.csv"), 1),
            lambda item: record(item[1]["URL"], {"1": 0, "0": 1}[item[1]["label"]],
                                "phiusiil", item[0], domains))
    cleaned, conflicts, duplicates = deduplicate(rows)
    return cleaned, conflicts, {
        "raw_rows": len(rows) + sum(rejected.values()), "invalid": rejected,
        "duplicates": duplicates, "conflict_rows": len(conflicts), "clean_total": summarize(cleaned),
    }


def load_compphish(raw, domains):
    book = load_workbook(raw / "compphish.xlsx", read_only=True, data_only=True)
    try:
        values = book.active.values
        if next(values) != ("serial_number", "url", "label"):
            raise ValueError("Unexpected CompPhish columns")
        rows, rejected = convert(values, lambda r: record(
            r[1], {0: 0, 1: 1}[r[2]], "compphish", r[0], domains))
    finally:
        book.close()
    cleaned, conflicts, duplicates = deduplicate(rows)
    return cleaned, conflicts, {
        "raw_rows": len(rows) + sum(rejected.values()), "invalid": rejected,
        "duplicates": duplicates, "conflict_rows": len(conflicts), "clean_total": summarize(cleaned),
        "publisher_collection_period": ["2024-09", "2025-08"],
        "row_level_dates_available": False,
    }


def load_urlphish(raw, domains):
    with (raw / "urlphish.csv").open(encoding="utf-8-sig", newline="") as handle:
        rows, rejected = convert(enumerate(csv.DictReader(handle), 1),
            lambda item: record(item[1]["url"], {"0": 0, "1": 1}[item[1]["label"]],
                                "urlphish_v2", item[0], domains))
    cleaned, conflicts, duplicates = deduplicate(rows)
    return cleaned, conflicts, {
        "raw_rows": len(rows) + sum(rejected.values()), "invalid": rejected,
        "duplicates": duplicates, "conflict_rows": len(conflicts), "clean_total": summarize(cleaned),
        "publisher_phishing_collection_period": ["2024-11", "2025-09"],
        "row_level_dates_available": False, "publisher_split_files": False,
    }


def load_phishtank(raw, domains):
    with gzip.open(raw / "phishtank_primary.csv.gz", "rt", encoding="utf-8-sig", newline="") as handle:
        snapshot = list(csv.DictReader(handle))
    if not snapshot:
        raise ValueError("Primary PhishTank snapshot has no rows")
    verified = [r for r in snapshot if r["verified"] == "yes" and r["online"] == "yes"]
    cutoff = "2026-09-01"
    recent = [r for r in verified if r["submission_time"][:10] >= cutoff
              and r["verification_time"][:10] >= cutoff]
    rows, rejected = convert(recent, lambda r: record(
        r["url"], 1, "phishtank_verified_online", r["phish_id"], domains,
        tier="community_verified", observed=r["submission_time"], split="test",
    ))
    cleaned, conflicts, duplicates = deduplicate(rows)
    with gzip.open(raw / "phishtank.csv.gz", "rt", encoding="utf-8-sig", newline="") as handle:
        alternate_rows = sum(1 for _ in csv.DictReader(handle))
    return cleaned, {
        "snapshot_rows": len(snapshot), "alternate_dev_snapshot_rows": alternate_rows,
        "verified_online": len(verified),
        "latest_verification_utc": max(r["verification_time"] for r in verified),
        "recent_cutoff_utc": cutoff, "recent_raw": len(recent), "invalid": rejected,
        "duplicates": duplicates, "conflict_rows": len(conflicts), "clean_recent": summarize(cleaned),
        "labels_scope": "positive_only",
    }


def assess_external(rows, reference):
    groups = {row.group_id for row in reference}
    urls = {row.key: row.label for row in reference}
    retained = [r for r in rows if r.group_id not in groups and r.key not in urls]
    return retained, {
        "overlapping_rows_by_group": sum(r.group_id in groups for r in rows),
        "overlapping_rows_by_url": sum(r.key in urls for r in rows),
        "opposite_label_shared_urls": sum(r.key in urls and r.label != urls[r.key] for r in rows),
        "retained": summarize(retained),
    }


def tranco_candidates(raw, domains, known):
    snapshot = json.loads((raw / "tranco.json").read_text(encoding="utf-8"))
    groups = {r.group_id for r in known}
    candidate_count = 0
    result = []
    seen_groups = set()
    rejected = Counter()
    with (raw / "tranco.csv").open(encoding="utf-8-sig", newline="") as handle:
        for candidate_count, pair in enumerate(csv.reader(handle), 1):
            rank, host = pair
            if not host.lower().endswith(".vn"):
                continue
            try:
                row = record(host, "", "tranco:" + snapshot["list_id"], rank, domains)
            except ValueError as error:
                rejected[str(error)] += 1
                continue
            if row.group_id not in groups and row.group_id not in seen_groups:
                result.append(row)
                seen_groups.add(row.group_id)
    return result, {
        "list_id": snapshot["list_id"], "end_date": snapshot["configuration"]["endDate"],
        "raw_rows": candidate_count, "candidate_vn_unlabeled": len(result), "invalid": dict(rejected),
    }


def write_csv(output, name, rows):
    path = output / f"{name}.csv.gz"
    with path.open("wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as archive, \
            io.TextIOWrapper(archive, encoding="utf-8", newline="") as text:
        writer = csv.DictWriter(text, FIELDS, extrasaction="ignore", lineterminator="\n")
        writer.writeheader()
        for row in rows:
            writer.writerow({**asdict(row), "url_text": WEB_SCHEME.sub("", row.url)})
    return {"rows": len(rows), "sha256": sha_file(path)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--raw", type=Path, default=FOLDER / "raw")
    parser.add_argument("--output", type=Path, default=FOLDER / "processed")
    args = parser.parse_args()
    raw, output = args.raw, args.output
    output.mkdir(parents=True, exist_ok=True)
    domains = DomainGroups(raw / "public_suffix_list.dat")
    core, bronze, vn_conflicts, vn_all, phishvn = load_phishvn(raw, domains)
    core_temporal, phishvn["strict_date_split"] = temporal_core_split(core)
    uci, uci_conflicts, phiusiil = load_phiusiil(raw, domains)
    comp, comp_conflicts, compphish = load_compphish(raw, domains)
    urlphish, urlphish_conflicts, urlphish_audit = load_urlphish(raw, domains)
    recent, phishtank = load_phishtank(raw, domains)
    uci_purged, phiusiil["against_phishvn_all"] = assess_external(uci, vn_all)
    uci_splits = group_split(uci_purged)
    phiusiil["derived_splits"] = by_split(uci_splits)
    phiusiil["split_overlap"] = split_overlaps(uci_splits)
    phiusiil["clean_total_by_label"] = by_label(uci)
    comp_after_vn, compphish["against_phishvn_all"] = assess_external(comp, vn_all)
    holdout, compphish["holdout_against_phishvn_and_phiusiil"] = assess_external(comp_after_vn, uci)
    holdout = [replace(r, split="test") for r in holdout]
    urlphish_test, urlphish_audit["holdout_against_initial_sources"] = assess_external(
        urlphish, [*vn_all, *uci, *comp],
    )
    urlphish_test = [replace(r, split="test") for r in urlphish_test]
    known = [*vn_all, *uci, *comp, *urlphish]
    recent_test, phishtank["holdout_against_initial_sources"] = assess_external(recent, known)
    candidates, tranco = tranco_candidates(raw, domains, [*known, *recent])
    compphish["clean_total_by_label"] = by_label(comp)
    urlphish_audit["clean_total_by_label"] = by_label(urlphish)
    # Treat independent sources as separate verification sets even if later
    # reports describe them together.
    assert_isolated(core + bronze + uci_splits + holdout + urlphish_test + recent_test)
    report = {
        "version": 1, "labels": {"0": "benign", "1": "phishing"},
        "phishvn": phishvn, "phiusiil": phiusiil, "compphish": compphish, "tranco": tranco,
        "phishtank": phishtank, "urlphish_v2": urlphish_audit,
        "input_sha256": {p.name: sha_file(p) for p in sorted(raw.iterdir()) if p.is_file()},
        "outputs": {},
    }
    artifacts = {
        **{f"phishvn_core_{s}": [r for r in core if r.split == s] for s in SPLITS},
        **{f"phishvn_temporal_{s}": [r for r in core_temporal if r.split == s] for s in SPLITS},
        "phishvn_bronze_test": bronze,
        **{f"phiusiil_{s}": [r for r in uci_splits if r.split == s] for s in SPLITS},
        "compphish_external_test": holdout,
        "urlphish_v2_external_test": urlphish_test,
        "phishtank_recent_positive_test": recent_test,
        "tranco_vn_candidates": candidates,
        "quarantine_conflicting_labels": [*vn_conflicts, *uci_conflicts, *comp_conflicts, *urlphish_conflicts],
    }
    for name, rows in artifacts.items():
        report["outputs"][name + ".csv.gz"] = write_csv(output, name, rows)
    (output / "audit.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    for name, info in report["outputs"].items():
        print(f"{name}: {info['rows']:,} rows")


if __name__ == "__main__":
    main()
