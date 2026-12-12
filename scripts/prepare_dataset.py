"""Download-independent, reproducible audit and grouped split of Vietnamese SMS data."""

from __future__ import annotations

import argparse
import csv
import hashlib
import itertools
import json
import platform
import random
import unicodedata
from collections import Counter, defaultdict
from datetime import datetime, timezone
from pathlib import Path

from sms_preprocessing import (
    PREPROCESSING_SPEC_VERSION,
    char_5grams,
    comparison_text,
    preprocess_message,
)


SOURCE_URL = (
    "https://raw.githubusercontent.com/trannguyenthaituan251209/"
    "vietnamese_sms_dataset/main/full_dataset.csv"
)
SOURCE_README_URL = (
    "https://raw.githubusercontent.com/trannguyenthaituan251209/"
    "vietnamese_sms_dataset/main/README.md"
)
SOURCE_README_PATH = Path("model/data/raw/README.source.md")
LICENSE = "Creative Commons Attribution 4.0 International (CC BY 4.0)"
SEED = 42
SPLITS = ("train", "validation", "test")
FRACTIONS = {"train": 0.70, "validation": 0.15, "test": 0.15}


class DSU:
    def __init__(self, size: int):
        self.parent = list(range(size))

    def find(self, value: int) -> int:
        while self.parent[value] != value:
            self.parent[value] = self.parent[self.parent[value]]
            value = self.parent[value]
        return value

    def union(self, left: int, right: int) -> None:
        left, right = self.find(left), self.find(right)
        if left != right:
            self.parent[right] = left


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def file_mtime_utc(path: Path) -> str:
    return datetime.fromtimestamp(path.stat().st_mtime, tz=timezone.utc).isoformat()


def load_rows(path: Path) -> tuple[list[dict], Counter, list[int]]:
    rows = []
    issues = Counter()
    invalid_rows = []
    with path.open("r", encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if not reader.fieldnames or not {"message", "label"}.issubset(reader.fieldnames):
            raise ValueError(f"CSV phải có cột message và label; nhận được {reader.fieldnames}")
        for source_row, raw in enumerate(reader, start=1):
            message = raw.get("message")
            label = raw.get("label")
            if message is None or not message.strip():
                issues["missing_or_empty_message"] += 1
                invalid_rows.append(source_row)
                continue
            if label not in {"0", "1", 0, 1}:
                issues["invalid_or_missing_label"] += 1
                invalid_rows.append(source_row)
                continue
            rows.append(
                {
                    "source_row": source_row,
                    "raw_text": message,
                    "train_text": preprocess_message(message),
                    "compare_text": comparison_text(message),
                    "label": int(label),
                }
            )
    return rows, issues, invalid_rows


def jaccard(left: set[str], right: set[str]) -> float:
    union = left | right
    return len(left & right) / len(union) if union else 1.0


def prefix_grams(grams: set[str], frequencies: Counter, threshold: float = 0.80) -> list[str]:
    """Return the prefix required by Jaccard prefix filtering."""
    if not grams:
        return []
    prefix_length = max(1, len(grams) - int(threshold * len(grams)) + 1)
    return sorted(grams, key=lambda gram: (frequencies[gram], gram))[:prefix_length]


def cross_split_similarity_counts(
    rows: list[dict], split_indices: dict[str, list[int]]
) -> tuple[dict[str, int], dict[str, int]]:
    exact_train_text = {}
    near_compare_text = {}
    for left, right in itertools.combinations(SPLITS, 2):
        left_indices, right_indices = split_indices[left], split_indices[right]
        left_text = {rows[index]["train_text"] for index in left_indices}
        right_text = {rows[index]["train_text"] for index in right_indices}
        key = f"{left}-{right}"
        exact_train_text[key] = len(left_text & right_text)

        left_shingles = {index: char_5grams(rows[index]["compare_text"]) for index in left_indices}
        right_shingles = {index: char_5grams(rows[index]["compare_text"]) for index in right_indices}
        frequencies = Counter(
            gram for grams in list(left_shingles.values()) + list(right_shingles.values()) for gram in grams
        )
        right_inverted: defaultdict[str, list[int]] = defaultdict(list)
        for index in right_indices:
            for gram in prefix_grams(right_shingles[index], frequencies):
                right_inverted[gram].append(index)
        candidates: set[tuple[int, int]] = set()
        for left_index, grams in left_shingles.items():
            for gram in prefix_grams(grams, frequencies):
                for right_index in right_inverted.get(gram, []):
                    candidates.add((left_index, right_index))
        near_compare_text[key] = sum(
            jaccard(left_shingles[left_index], right_shingles[right_index])
            >= 0.80
            for left_index, right_index in candidates
        )
    return exact_train_text, near_compare_text


def split_stats(rows: list[dict], indices: list[int]) -> dict[str, object]:
    group_sizes = Counter(rows[index]["group_id"] for index in indices)
    labels = Counter(str(rows[index]["label"]) for index in indices)
    train_text_counts = Counter(rows[index]["train_text"] for index in indices)
    return {
        "rows": len(indices),
        "groups": len(group_sizes),
        "labels": dict(sorted(labels.items())),
        "singleton_groups": sum(size == 1 for size in group_sizes.values()),
        "multi_member_groups": sum(size > 1 for size in group_sizes.values()),
        "largest_group": max(group_sizes.values(), default=0),
        "duplicate_train_text_surplus": sum(
            count - 1 for count in train_text_counts.values() if count > 1
        ),
    }


def make_groups(rows: list[dict]) -> tuple[dict[str, list[int]], list[tuple[int, int, float]]]:
    dsu = DSU(len(rows))
    shingles = [char_5grams(row["compare_text"]) for row in rows]
    frequencies = Counter(gram for grams in shingles for gram in grams)
    inverted: defaultdict[str, list[int]] = defaultdict(list)
    for index, grams in enumerate(shingles):
        for gram in prefix_grams(grams, frequencies):
            inverted[gram].append(index)

    candidates: set[tuple[int, int]] = set()
    for members in inverted.values():
        for left, right in itertools.combinations(members, 2):
            candidates.add((left, right))

    near_threshold_pairs = []
    for left, right in candidates:
        score = jaccard(shingles[left], shingles[right])
        if 0.75 <= score < 0.85:
            near_threshold_pairs.append((left, right, score))
        if score >= 0.80:
            dsu.union(left, right)

    roots = defaultdict(list)
    for index in range(len(rows)):
        roots[dsu.find(index)].append(index)
    grouped = {}
    for members in roots.values():
        group_id = f"group_{min(rows[index]['source_row'] for index in members):06d}"
        grouped[group_id] = members
    return grouped, sorted(near_threshold_pairs, key=lambda item: item[2], reverse=True)


def group_label(rows: list[dict], members: list[int]) -> int | None:
    labels = {rows[index]["label"] for index in members}
    return next(iter(labels)) if len(labels) == 1 else None


def _allocation_score(
    counts: dict[str, int],
    targets: dict[str, float],
    size_square_counts: dict[str, int],
    size_square_targets: dict[str, float],
) -> float:
    row_score = sum(
        ((counts[name] - targets[name]) / max(targets[name], 1.0)) ** 2
        for name in SPLITS
    )
    size_score = sum(
        (
            (size_square_counts[name] - size_square_targets[name])
            / max(size_square_targets[name], 1.0)
        )
        ** 2
        for name in SPLITS
    )
    return row_score + 0.35 * size_score


def _assign_label_groups(
    entries: list[tuple[str, int]], total: int, seed: int, restarts: int = 128
) -> tuple[dict[str, str], float]:
    """Randomized greedy group allocation with deterministic best-of-N selection.

    Groups remain indivisible. Restarts avoid making the first large group the
    default train group, while the score targets row proportions for this label.
    If fewer than three groups exist, all three splits cannot be populated.
    """
    targets = {name: total * FRACTIONS[name] for name in SPLITS}
    total_size_square = sum(size * size for _, size in entries)
    size_square_targets = {
        name: total_size_square * FRACTIONS[name] for name in SPLITS
    }
    master_rng = random.Random(seed)
    best_assignment: dict[str, str] | None = None
    best_score = float("inf")

    for _ in range(restarts):
        order = list(entries)
        master_rng.shuffle(order)
        assignment: dict[str, str] = {}
        counts = {name: 0 for name in SPLITS}
        size_square_counts = {name: 0 for name in SPLITS}
        position = 0

        # Best effort: seed each split with a different group when possible.
        for split in SPLITS[: min(len(order), len(SPLITS))]:
            group_id, size = order[position]
            position += 1
            assignment[group_id] = split
            counts[split] += size
            size_square_counts[split] += size * size

        while position < len(order):
            group_id, size = order[position]
            position += 1
            candidates = []
            for split in SPLITS:
                candidate_counts = dict(counts)
                candidate_counts[split] += size
                candidate_size_square_counts = dict(size_square_counts)
                candidate_size_square_counts[split] += size * size
                score = _allocation_score(
                    candidate_counts,
                    targets,
                    candidate_size_square_counts,
                    size_square_targets,
                )
                candidates.append((score + master_rng.random() * 1e-9, split))
            _, chosen = min(candidates)
            assignment[group_id] = chosen
            counts[chosen] += size
            size_square_counts[chosen] += size * size

        score = _allocation_score(
            counts, targets, size_square_counts, size_square_targets
        )
        if score < best_score:
            best_score = score
            best_assignment = assignment

    return best_assignment or {}, best_score


def split_groups(
    rows: list[dict], groups: dict[str, list[int]], seed: int
) -> tuple[dict[str, str], dict[str, object]]:
    """Stratified grouped split with no group crossing and best-effort balance."""
    assignment: dict[str, str] = {}
    by_label = {0: [], 1: []}
    for group_id, members in groups.items():
        label = group_label(rows, members)
        if label is not None:
            by_label[label].append((group_id, len(members)))

    diagnostics = {"method": "randomized_greedy_stratified_group", "restarts": 128, "labels": {}}
    for label in (0, 1):
        entries = by_label[label]
        result, score = _assign_label_groups(
            entries, sum(size for _, size in entries), seed + label * 1009
        )
        assignment.update(result)
        diagnostics["labels"][str(label)] = {
            "group_count": len(entries),
            "groups_per_split_possible": len(entries) >= len(SPLITS),
            "allocation_score": round(score, 12),
        }
    return assignment, diagnostics


def write_csv(path: Path, rows: list[dict], indices: list[int], source_url: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(
            stream,
            fieldnames=["text", "label", "group_id", "source_row", "source_url"],
        )
        writer.writeheader()
        for index in indices:
            row = rows[index]
            writer.writerow(
                {
                    "text": row["train_text"],
                    "label": row["label"],
                    "group_id": row["group_id"],
                    "source_row": row["source_row"],
                    "source_url": source_url,
                }
            )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--raw", type=Path, default=Path("model/data/raw/full_dataset.csv"))
    parser.add_argument("--out", type=Path, default=Path("model/data/processed"))
    parser.add_argument("--report", type=Path, default=Path("model/reports/data_audit.md"))
    parser.add_argument("--seed", type=int, default=SEED)
    args = parser.parse_args()

    rows, issues, invalid_rows = load_rows(args.raw)
    exact_raw = Counter(unicodedata.normalize("NFC", row["raw_text"]) for row in rows)
    exact_normalized = Counter(row["train_text"] for row in rows)
    groups, near_pairs = make_groups(rows)
    for group_id, members in groups.items():
        for index in members:
            rows[index]["group_id"] = group_id

    conflicts = {
        group_id: members
        for group_id, members in groups.items()
        if group_label(rows, members) is None
    }
    eligible_groups = {
        group_id: members for group_id, members in groups.items() if group_id not in conflicts
    }
    assignment, split_diagnostics = split_groups(rows, eligible_groups, args.seed)
    split_indices = {name: [] for name in SPLITS}
    quarantine_indices = []
    for group_id, members in groups.items():
        if group_id in conflicts:
            quarantine_indices.extend(members)
        else:
            split_indices[assignment[group_id]].extend(members)
    for indices in split_indices.values():
        indices.sort(key=lambda index: rows[index]["source_row"])
    quarantine_indices.sort(key=lambda index: rows[index]["source_row"])

    args.out.mkdir(parents=True, exist_ok=True)
    output_paths = {
        "train": args.out / "train.csv",
        "validation": args.out / "validation.csv",
        "test": args.out / "test.csv",
        "quarantine_conflicts": args.out / "quarantine_conflicts.csv",
    }
    for name in SPLITS:
        write_csv(output_paths[name], rows, split_indices[name], SOURCE_URL)
    write_csv(output_paths["quarantine_conflicts"], rows, quarantine_indices, SOURCE_URL)

    split_group_sets = {
        name: {rows[index]["group_id"] for index in indices} for name, indices in split_indices.items()
    }
    cross_group_overlap = any(
        split_group_sets[left] & split_group_sets[right]
        for left, right in itertools.combinations(SPLITS, 2)
    )
    cross_exact_train_text, cross_near_compare_text = cross_split_similarity_counts(
        rows, split_indices
    )
    split_statistics = {
        name: split_stats(rows, split_indices[name]) for name in SPLITS
    }
    group_sizes = sorted(
        ((group_id, len(members)) for group_id, members in groups.items()),
        key=lambda item: item[1],
        reverse=True,
    )
    near_examples = []
    for left, right, score in near_pairs[:10]:
        near_examples.append(
            {
                "score": round(score, 6),
                "left_source_row": rows[left]["source_row"],
                "right_source_row": rows[right]["source_row"],
                "left_group": rows[left]["group_id"],
                "right_group": rows[right]["group_id"],
                "same_group": rows[left]["group_id"] == rows[right]["group_id"],
                "left_text": rows[left]["train_text"].replace("\n", " ")[:180],
                "right_text": rows[right]["train_text"].replace("\n", " ")[:180],
            }
        )
    below_threshold_examples = []
    for left, right, score in [pair for pair in near_pairs if pair[2] < 0.80][:10]:
        below_threshold_examples.append(
            {
                "score": round(score, 6),
                "left_source_row": rows[left]["source_row"],
                "right_source_row": rows[right]["source_row"],
                "left_text": rows[left]["train_text"].replace("\n", " ")[:180],
                "right_text": rows[right]["train_text"].replace("\n", " ")[:180],
            }
        )

    manifest = {
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "source_downloaded_at_utc": file_mtime_utc(args.raw),
        "source_readme_downloaded_at_utc": file_mtime_utc(SOURCE_README_PATH) if SOURCE_README_PATH.exists() else None,
        "source_url": SOURCE_URL,
        "source_readme_url": SOURCE_README_URL,
        "source_sha256": sha256_file(args.raw),
        "source_readme_sha256": sha256_file(SOURCE_README_PATH) if SOURCE_README_PATH.exists() else None,
        "license": LICENSE,
        "seed": args.seed,
        "fractions": FRACTIONS,
        "thresholds": {"char_5gram_jaccard_group": 0.80},
        "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
        "split_method": split_diagnostics["method"],
        "split_diagnostics": split_diagnostics,
        "python_version": platform.python_version(),
        "runtime": "Python standard library only",
        "source_invalid_rows": invalid_rows,
        "outputs": {
            name: {"path": str(path).replace("\\", "/"), "sha256": sha256_file(path)}
            for name, path in output_paths.items()
        },
        "split_group_counts": {name: len(split_group_sets[name]) for name in SPLITS},
        "split_row_counts": {name: len(split_indices[name]) for name in SPLITS},
        "split_statistics": split_statistics,
        "cross_split_exact_train_text": cross_exact_train_text,
        "cross_split_jaccard_ge_080": cross_near_compare_text,
        "quarantine_row_count": len(quarantine_indices),
    }
    manifest_path = args.out / "split_manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    def class_counts(indices: list[int]) -> Counter:
        return Counter(rows[index]["label"] for index in indices)

    report_lines = [
        "# Báo cáo kiểm tra chất lượng dữ liệu SMS",
        "",
        f"- Thời điểm tạo: `{manifest['generated_at_utc']}`",
        f"- Thời điểm tải file gốc theo timestamp local: `{manifest['source_downloaded_at_utc']}`",
        f"- Nguồn CSV: `{SOURCE_URL}`",
        f"- README nguồn: `{SOURCE_README_URL}`",
        f"- SHA-256 nguồn: `{manifest['source_sha256']}`",
        f"- SHA-256 README nguồn: `{manifest['source_readme_sha256']}`",
        f"- Giấy phép tác giả công bố: **{LICENSE}**",
        f"- Seed: `{args.seed}`; ngưỡng gom nhóm character 5-gram Jaccard: `>= 0.80`",
        f"- Preprocessing spec: `{PREPROCESSING_SPEC_VERSION}`; Python `{platform.python_version()}`; thư viện ngoài: không dùng",
        "",
        "## Kiểm tra đầu vào và tiền xử lý",
        "",
        f"- Mẫu đọc hợp lệ: **{len(rows):,}**; mẫu bị loại do thiếu/rỗng hoặc nhãn không hợp lệ: **{sum(issues.values()):,}**.",
        "- Cột bắt buộc `message`, `label`: **đạt**; nhãn hợp lệ chỉ gồm `0` và `1`.",
        f"- Phân bố lớp sau tiền xử lý: `0` = {sum(1 for row in rows if row['label'] == 0):,}, `1` = {sum(1 for row in rows if row['label'] == 1):,}.",
        f"- Số mẫu thiếu/rỗng: **{issues['missing_or_empty_message']:,}**; nhãn thiếu/không hợp lệ: **{issues['invalid_or_missing_label']:,}**.",
        "- `train_text` dùng cho train/inference được NFC hóa, chuẩn hóa xuống dòng/khoảng trắng và che email, điện thoại, tài khoản, OTP/mã xác nhận cùng giá trị query nhạy cảm trong URL. `compare_text` là biểu diễn riêng, tiếp tục chuẩn hóa URL/số thành token.",
        "",
        "## Trùng lặp và gom nhóm",
        "",
        f"- Số mẫu trùng nguyên văn (phần dư sau mẫu đầu của mỗi khóa): **{sum(count - 1 for count in exact_raw.values() if count > 1):,}**.",
        f"- Số mẫu trùng sau preprocessing (phần dư): **{sum(count - 1 for count in exact_normalized.values() if count > 1):,}**.",
        f"- Số nhóm sau liên kết các cặp Jaccard >= 0.80: **{len(groups):,}**; nhóm lớn nhất: **{group_sizes[0][1] if group_sizes else 0:,}** mẫu.",
        f"- Nhóm mâu thuẫn nhãn bị cách ly: **{len(conflicts):,}** nhóm / **{len(quarantine_indices):,}** mẫu; không tự sửa nhãn.",
        "",
        "### Nhóm lớn cần rà soát",
        "",
    ]
    for group_id, size in group_sizes[:10]:
        labels = sorted({rows[index]['label'] for index in groups[group_id]})
        report_lines.append(f"- `{group_id}`: {size} mẫu; nhãn={labels}; split=" + assignment.get(group_id, "quarantine"))
    report_lines += [
        "",
        "### Cặp gần ngưỡng 0.80",
        "",
        "Các cặp dưới đây nằm trong khoảng Jaccard 0.75–<0.85 và được lưu để rà soát; `same_group=true` nghĩa là đã được liên kết.",
        "",
    ]
    for example in near_examples:
        report_lines.append(f"- source_row `{example['left_source_row']}` ↔ `{example['right_source_row']}`; Jaccard `{example['score']}`; groups `{example['left_group']}`/`{example['right_group']}`; same_group=`{example['same_group']}`.")
        report_lines.append(f"  - A: `{example['left_text']}`")
        report_lines.append(f"  - B: `{example['right_text']}`")
    if not near_examples:
        report_lines.append("- Không có cặp trong khoảng 0.75–<0.85 theo phép đo này.")
    report_lines += [
        "",
        "### Ví dụ dưới ngưỡng liên kết (0.75 <= Jaccard < 0.80)",
        "",
        "Đây chỉ là các ứng viên để rà thủ công về khả năng cùng kịch bản; không được coi là gộp nhầm hay leakage đã xác minh.",
        "",
    ]
    for example in below_threshold_examples:
        report_lines.append(f"- source_row `{example['left_source_row']}` ↔ `{example['right_source_row']}`; Jaccard `{example['score']}`.")
        report_lines.append(f"  - A: `{example['left_text']}`")
        report_lines.append(f"  - B: `{example['right_text']}`")
    if not below_threshold_examples:
        report_lines.append("- Không có cặp ứng viên trong khoảng này.")
    report_lines += [
        "",
        "## Chia tập theo nhóm",
        "",
        f"- Mục tiêu: train 70%, validation 15%, test 15%; seed cố định `{args.seed}`; không oversample/tạo mẫu tổng hợp.",
        f"- Phương pháp: `{split_diagnostics['method']}`, {split_diagnostics['restarts']} lần khởi tạo xác định; nhóm không bị tách. Nếu một lớp có dưới 3 nhóm, không ép lớp đó xuất hiện ở cả 3 tập.",
    ]
    for name in SPLITS:
        stats = split_statistics[name]
        labels = stats["labels"]
        report_lines.append(
            f"- **{name}**: {stats['rows']:,} mẫu, {stats['groups']:,} nhóm; "
            f"nhãn 0={labels.get('0', 0):,}, nhãn 1={labels.get('1', 0):,}; "
            f"nhóm 1 mẫu={stats['singleton_groups']:,}, nhóm nhiều mẫu={stats['multi_member_groups']:,}; "
            f"nhóm lớn nhất={stats['largest_group']:,}; trùng dư theo train_text={stats['duplicate_train_text_surplus']:,}."
        )
    report_lines += [
        f"- Kiểm tra group_id giao giữa các tập: **{'KHÔNG' if not cross_group_overlap else 'CÓ'}**.",
        f"- Trùng exact theo `train_text` giữa các tập: `{json.dumps(cross_exact_train_text, ensure_ascii=False)}`.",
        f"- Cặp Jaccard >= 0.80 giữa các tập theo `compare_text`: `{json.dumps(cross_near_compare_text, ensure_ascii=False)}`.",
        "- Các cặp gần trùng đã được gom trước khi chia; vì vậy một nhóm không bị tách qua train/validation/test.",
        "",
        "## File đầu ra và hash",
        "",
    ]
    for name, item in manifest["outputs"].items():
        report_lines.append(f"- `{item['path']}` — SHA-256 `{item['sha256']}`")
    report_lines += [
        f"- Manifest: `{manifest_path.as_posix()}`",
        "- Các file CSV đầu ra có cột `text`, `label`, `group_id`, `source_row`, `source_url`; `text` là train_text đã chuẩn hóa. `compare_text` không được xuất và không dùng làm đặc trưng.",
        "",
        "## Giới hạn còn lại",
        "",
        "- Character 5-gram Jaccard không nhận biết mọi biến thể cùng kịch bản; paraphrase, thay đổi thứ tự câu hoặc khác chính tả có thể vẫn lọt qua.",
        "- Các nhóm gần ngưỡng và nhóm lớn cần rà soát thủ công trước khi chốt test; pipeline chưa tuyên bố dữ liệu hoàn toàn không leakage.",
        "- Masking dùng regex bảo thủ để giữ yêu cầu/phủ định và ngữ nghĩa tin nhắn; không thể bảo đảm nhận diện 100% PII. Cần port đúng đặc tả `sms_preprocessing.py` sang Android và kiểm thử parity.",
        "- Chưa train và chưa fit TF-IDF theo đúng phạm vi công việc hiện tại.",
    ]
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(report_lines) + "\n", encoding="utf-8")
    print(json.dumps(manifest, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
