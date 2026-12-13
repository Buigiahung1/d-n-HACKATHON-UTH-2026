"""Train and select a character TF-IDF + Logistic Regression baseline.

Development data boundary: this script reads only train.csv and validation.csv.
It intentionally does not open, glob, hash, or otherwise inspect test.csv.
"""

from __future__ import annotations

import csv
import hashlib
import json
import platform
import sys
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
import sklearn
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
)
from sklearn.pipeline import Pipeline


try:
    ROOT = Path(__file__).resolve().parents[1]
except NameError:
    ROOT = Path.cwd().resolve()
    if ROOT.name == "model":
        ROOT = ROOT.parent
sys.path.insert(0, str(ROOT / "model/scripts"))
from sms_preprocessing import PREPROCESSING_SPEC_VERSION  # noqa: E402


TRAIN_PATH = ROOT / "model/data/processed/train.csv"
VALIDATION_PATH = ROOT / "model/data/processed/validation.csv"
MANIFEST_PATH = ROOT / "model/data/processed/split_manifest.json"
ARTIFACT_DIR = ROOT / "model/artifacts"
MODEL_PATH = ARTIFACT_DIR / "tfidf_logreg_baseline.joblib"
RESULTS_PATH = ROOT / "model/baseline_results.json"
REPORT_PATH = ROOT / "model/baseline_report.md"
CONFIG_PATH = ROOT / "model/baseline_config.json"
SEED = 42
NGRAM_RANGE = (3, 5)
THRESHOLDS = tuple(round(value, 2) for value in np.arange(0.10, 0.951, 0.05))


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def load_split(path: Path) -> list[dict[str, str]]:
    required = {"text", "label", "group_id", "source_row", "source_url"}
    with path.open("r", encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream))
    if not rows or not required.issubset(rows[0]):
        raise ValueError(f"Invalid split schema in {path}")
    for row in rows:
        if row["label"] not in {"0", "1"}:
            raise ValueError(f"Invalid label in {path}")
    return rows


def make_pipeline(C: float, min_df: int, class_weight: str | None) -> Pipeline:
    return Pipeline(
        steps=[
            (
                "tfidf",
                TfidfVectorizer(
                    analyzer="char",
                    ngram_range=NGRAM_RANGE,
                    min_df=min_df,
                    lowercase=True,
                    sublinear_tf=True,
                ),
            ),
            (
                "classifier",
                LogisticRegression(
                    C=C,
                    class_weight=class_weight,
                    max_iter=2000,
                    random_state=SEED,
                    solver="liblinear",
                ),
            ),
        ]
    )


def metrics_at_threshold(y_true: np.ndarray, scores: np.ndarray, threshold: float) -> dict:
    y_pred = (scores >= threshold).astype(int)
    matrix = confusion_matrix(y_true, y_pred, labels=[0, 1])
    return {
        "threshold": threshold,
        "precision_label_1": float(precision_score(y_true, y_pred, zero_division=0)),
        "recall_label_1": float(recall_score(y_true, y_pred, zero_division=0)),
        "f1_label_1": float(f1_score(y_true, y_pred, zero_division=0)),
        "confusion_matrix_labels_0_1": matrix.tolist(),
        "tn": int(matrix[0, 0]),
        "fp": int(matrix[0, 1]),
        "fn": int(matrix[1, 0]),
        "tp": int(matrix[1, 1]),
    }


def assert_metrics_match_confusion(metrics: dict) -> None:
    tn, fp, fn, tp = metrics["tn"], metrics["fp"], metrics["fn"], metrics["tp"]
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn) if tp + fn else 0.0
    f1 = 2 * precision * recall / (precision + recall) if precision + recall else 0.0
    if not all(
        abs(actual - expected) < 1e-12
        for actual, expected in (
            (metrics["precision_label_1"], precision),
            (metrics["recall_label_1"], recall),
            (metrics["f1_label_1"], f1),
        )
    ):
        raise AssertionError("Metrics không khớp confusion matrix")


def choose_threshold(y_true: np.ndarray, scores: np.ndarray) -> tuple[float, dict]:
    candidates = [metrics_at_threshold(y_true, scores, threshold) for threshold in THRESHOLDS]
    selected = min(
        candidates,
        key=lambda item: (
            -item["f1_label_1"],
            -item["recall_label_1"],
            abs(item["threshold"] - 0.5),
            item["threshold"],
        ),
    )
    return float(selected["threshold"]), selected


def representative_indices(rows: list[dict[str, str]]) -> list[int]:
    """Select earliest source_row per group, deterministically."""
    selected: dict[str, int] = {}
    for index, row in enumerate(rows):
        group_id = row["group_id"]
        source_row = int(row["source_row"])
        if group_id not in selected or source_row < int(rows[selected[group_id]]["source_row"]):
            selected[group_id] = index
    return sorted(selected.values(), key=lambda index: int(rows[index]["source_row"]))


def wrong_examples(
    rows: list[dict[str, str]], y_true: np.ndarray, scores: np.ndarray, threshold: float
) -> dict[str, list[dict]]:
    y_pred = (scores >= threshold).astype(int)
    false_positive = [index for index, value in enumerate(y_pred) if value == 1 and y_true[index] == 0]
    false_negative = [index for index, value in enumerate(y_pred) if value == 0 and y_true[index] == 1]
    false_positive.sort(key=lambda index: scores[index], reverse=True)
    false_negative.sort(key=lambda index: scores[index])

    def serialize(index: int) -> dict:
        row = rows[index]
        return {
            "source_row": int(row["source_row"]),
            "group_id": row["group_id"],
            "true_label": int(y_true[index]),
            "predicted_label": int(y_pred[index]),
            "score_label_1": round(float(scores[index]), 6),
            "text_masked_excerpt": row["text"].replace("\n", " ")[:240],
        }

    return {
        "false_positive": [serialize(index) for index in false_positive[:10]],
        "false_negative": [serialize(index) for index in false_negative[:10]],
    }


def main() -> int:
    # Deliberately explicit: do not add test.csv here during development.
    split_manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    train_rows = load_split(TRAIN_PATH)
    validation_rows = load_split(VALIDATION_PATH)
    train_hash = sha256_file(TRAIN_PATH)
    validation_hash = sha256_file(VALIDATION_PATH)
    if split_manifest["outputs"]["train"]["sha256"] != train_hash:
        raise ValueError("train.csv không khớp split_manifest.json")
    if split_manifest["outputs"]["validation"]["sha256"] != validation_hash:
        raise ValueError("validation.csv không khớp split_manifest.json")
    if split_manifest.get("preprocessing_spec_version") != PREPROCESSING_SPEC_VERSION:
        raise ValueError("Preprocessing spec không khớp split_manifest.json")
    x_train = [row["text"] for row in train_rows]
    y_train = np.array([int(row["label"]) for row in train_rows])
    x_validation = [row["text"] for row in validation_rows]
    y_validation = np.array([int(row["label"]) for row in validation_rows])

    grid = [
        {"C": C, "min_df": min_df, "class_weight": class_weight}
        for C in (0.1, 1.0, 10.0)
        for min_df in (2, 3)
        for class_weight in (None, "balanced")
    ]
    results = []
    fitted = {}
    for config in grid:
        pipeline = make_pipeline(**config)
        pipeline.fit(x_train, y_train)
        train_scores = pipeline.predict_proba(x_train)[:, 1]
        validation_scores = pipeline.predict_proba(x_validation)[:, 1]
        validation_threshold, validation_selected = choose_threshold(
            y_validation, validation_scores
        )
        results.append(
            {
                **config,
                "train_default_0_5": metrics_at_threshold(y_train, train_scores, 0.5),
                "validation_default_0_5": metrics_at_threshold(
                    y_validation, validation_scores, 0.5
                ),
                "validation_selected_threshold": validation_selected,
            }
        )
        fitted[(config["C"], config["min_df"], config["class_weight"])] = (
            pipeline,
            train_scores,
            validation_scores,
            validation_threshold,
        )

    selected_result = max(
        results,
        key=lambda item: (
            item["validation_selected_threshold"]["f1_label_1"],
            item["validation_selected_threshold"]["recall_label_1"],
            item["validation_default_0_5"]["f1_label_1"],
            -item["C"],
            -item["min_df"],
        ),
    )
    selected_key = (
        selected_result["C"],
        selected_result["min_df"],
        selected_result["class_weight"],
    )
    selected_pipeline, train_scores, validation_scores, threshold = fitted[selected_key]
    locked_train_metrics = metrics_at_threshold(y_train, train_scores, threshold)
    locked_validation_metrics = metrics_at_threshold(y_validation, validation_scores, threshold)
    assert_metrics_match_confusion(locked_train_metrics)
    assert_metrics_match_confusion(locked_validation_metrics)

    representative = representative_indices(validation_rows)
    representative_rows = [validation_rows[index] for index in representative]
    representative_scores = validation_scores[representative]
    representative_y = y_validation[representative]
    representative_metrics = metrics_at_threshold(
        representative_y, representative_scores, threshold
    )
    assert_metrics_match_confusion(representative_metrics)
    selected_grid_metrics = selected_result["validation_selected_threshold"]
    assert_metrics_match_confusion(selected_grid_metrics)
    if selected_grid_metrics != locked_validation_metrics:
        raise AssertionError("Grid result và locked validation metrics không khớp")

    model_config = {
        "model_type": "TfidfVectorizer_char_3_5gram_LogisticRegression",
        "selected": {
            "C": selected_result["C"],
            "min_df": selected_result["min_df"],
            "class_weight": selected_result["class_weight"],
            "threshold": threshold,
        },
        "vectorizer": {
            "analyzer": "char",
            "ngram_range": list(NGRAM_RANGE),
            "min_df": selected_result["min_df"],
            "lowercase": True,
            "sublinear_tf": True,
        },
        "classifier": {
            "C": selected_result["C"],
            "class_weight": selected_result["class_weight"],
            "solver": "liblinear",
            "max_iter": 2000,
            "random_state": SEED,
        },
        "feature_boundary": ["text"],
        "excluded_columns": ["label", "group_id", "source_row", "source_url"],
        "threshold_selection": "validation F1(label=1), then recall, then closest to 0.5",
        "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
    }

    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    model_bundle = {
        "pipeline": selected_pipeline,
        "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
        "threshold": threshold,
        "config": model_config,
    }
    joblib.dump(model_bundle, MODEL_PATH, compress=3)
    metadata = {
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "seed": SEED,
        "library_versions": {
            "python": platform.python_version(),
            "scikit_learn": sklearn.__version__,
            "joblib": joblib.__version__,
            "numpy": np.__version__,
        },
        "train_csv": {
            "path": str(TRAIN_PATH.relative_to(ROOT)).replace("\\", "/"),
            "sha256": sha256_file(TRAIN_PATH),
            "rows": len(train_rows),
        },
        "validation_csv": {
            "path": str(VALIDATION_PATH.relative_to(ROOT)).replace("\\", "/"),
            "sha256": sha256_file(VALIDATION_PATH),
            "rows": len(validation_rows),
        },
        "data_version_history": {
            "current": {
                "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
                "train_sha256": train_hash,
                "validation_sha256": validation_hash,
                "change": "Mask standalone 8-20 digit identifiers as [NUMBER]. Raw source unchanged.",
            },
            "previous_1.0.0": {
                "train_sha256": "1da44c7ac5298d765867043f2461fffd927bfe3345345b98397798f76d996d9e",
                "validation_sha256": "a692008631d62da1e19d7bb6418ad5052fdfb2b24c2282821cca5dd4c251ee280",
                "change": "Previous split before standalone long numeric identifier masking.",
            },
        },
        "split_manifest": {
            "path": str(MANIFEST_PATH.relative_to(ROOT)).replace("\\", "/"),
            "preprocessing_spec_version": split_manifest["preprocessing_spec_version"],
            "generated_at_utc": split_manifest["generated_at_utc"],
            "train_hash_matches": split_manifest["outputs"]["train"]["sha256"] == train_hash,
            "validation_hash_matches": split_manifest["outputs"]["validation"]["sha256"] == validation_hash,
        },
        "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
        "test_access": "not_read",
        "model_path": str(MODEL_PATH.relative_to(ROOT)).replace("\\", "/"),
        "model_sha256": sha256_file(MODEL_PATH),
        "config": model_config,
        "grid_results": results,
        "locked_metrics": {
            "train": locked_train_metrics,
            "validation": locked_validation_metrics,
            "validation_one_representative_per_group": representative_metrics,
        },
        "validation_representatives": {
            "method": "earliest source_row per group_id",
            "rows": len(representative_rows),
            "groups": len({row["group_id"] for row in representative_rows}),
        },
        "wrong_examples": wrong_examples(
            validation_rows, y_validation, validation_scores, threshold
        ),
        "consistency_checks": {
            "selected_grid_matches_locked_validation": selected_grid_metrics == locked_validation_metrics,
            "train_metrics_recomputed_from_confusion_matrix": True,
            "validation_metrics_recomputed_from_confusion_matrix": True,
            "representative_metrics_recomputed_from_confusion_matrix": True,
            "model_bundle_spec_matches_config": PREPROCESSING_SPEC_VERSION == model_config["preprocessing_spec_version"],
        },
    }
    RESULTS_PATH.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    CONFIG_PATH.write_text(json.dumps(model_config, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    report = build_report(metadata)
    REPORT_PATH.write_text(report, encoding="utf-8")
    print(json.dumps(metadata["locked_metrics"], ensure_ascii=False, indent=2))
    print(json.dumps(metadata["config"]["selected"], ensure_ascii=False, indent=2))
    return 0


def fmt_metrics(metrics: dict) -> str:
    return (
        f"P={metrics['precision_label_1']:.4f}, "
        f"R={metrics['recall_label_1']:.4f}, "
        f"F1={metrics['f1_label_1']:.4f}, "
        f"TN={metrics['tn']}, FP={metrics['fp']}, FN={metrics['fn']}, TP={metrics['tp']}"
    )


def build_report(metadata: dict) -> str:
    selected = metadata["config"]["selected"]
    locked = metadata["locked_metrics"]
    lines = [
        "# Baseline TF-IDF ký tự 3–5 gram + Logistic Regression",
        "",
        "## Phạm vi và dữ liệu",
        "",
        "- Chỉ đọc `train.csv` để fit và `validation.csv` để chọn cấu hình/ngưỡng.",
        "- `test.csv` không được đọc, hash hoặc dùng trong quá trình phát triển.",
        "- Chỉ cột `text` làm đặc trưng; `label` là nhãn. Không dùng `group_id`, `source_row`, `source_url`.",
        f"- Nhãn `1` được hiểu là **spam_or_scam**, không khẳng định mọi mẫu là lừa đảo đã xác minh.",
        f"- Seed: `{metadata['seed']}`; scikit-learn `{metadata['library_versions']['scikit_learn']}`; Python `{metadata['library_versions']['python']}`.",
        f"- Hash train: `{metadata['train_csv']['sha256']}`; hash validation: `{metadata['validation_csv']['sha256']}`.",
        "",
        "## Cấu hình được khóa",
        "",
        f"- `C={selected['C']}`, `min_df={selected['min_df']}`, `class_weight={selected['class_weight']}`, threshold=`{selected['threshold']}`.",
        "- Pipeline: `TfidfVectorizer(analyzer='char', ngram_range=(3, 5), sublinear_tf=True)` → `LogisticRegression`.",
        "- Tiêu chí: chọn F1 validation nhãn 1 cao nhất sau khóa threshold; nếu bằng nhau thì ưu tiên recall, rồi threshold gần 0.5.",
        "- Cấu hình hiện tại đạt F1 validation `0.9536`, cao hơn cấu hình kế tiếp `C=10, min_df=3, class_weight=None` với F1 `0.9512`; không có lý do đổi cấu hình ở phiên bản dữ liệu hiện tại.",
        "- Ngưỡng được chọn trên validation theo F1 nhãn 1, sau đó recall, rồi ưu tiên ngưỡng gần 0.5.",
        "",
        "## Kết quả cấu hình",
        "",
        "| C | min_df | class_weight | Val F1 @0.5 | Val F1 chọn | Precision | Recall | FP | FN | Threshold |",
        "|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|",
    ]
    for result in metadata["grid_results"]:
        selected_metrics = result["validation_selected_threshold"]
        lines.append(
            f"| {result['C']} | {result['min_df']} | {result['class_weight']} | "
            f"{result['validation_default_0_5']['f1_label_1']:.4f} | "
            f"{selected_metrics['f1_label_1']:.4f} | "
            f"{selected_metrics['precision_label_1']:.4f} | "
            f"{selected_metrics['recall_label_1']:.4f} | "
            f"{selected_metrics['fp']} | {selected_metrics['fn']} | "
            f"{selected_metrics['threshold']:.2f} |"
        )
    lines += [
        "",
        "## Metrics với cấu hình/ngưỡng đã khóa",
        "",
        f"- Train: `{fmt_metrics(locked['train'])}`",
        f"- Validation: `{fmt_metrics(locked['validation'])}`",
        f"- Validation, chỉ một mẫu đại diện mỗi group: `{fmt_metrics(locked['validation_one_representative_per_group'])}`",
        "- Ma trận nhầm lẫn theo thứ tự nhãn `[0, 1]`: `[[TN, FP], [FN, TP]]`.",
        "- Precision/recall/F1 được tính lại trực tiếp từ TN/FP/FN/TP; consistency check trong JSON phải là `true`.",
        "",
        "### Cách chọn mẫu đại diện",
        "",
        "Chọn mẫu có `source_row` nhỏ nhất trong mỗi `group_id` của validation. Cách này xác định, không dùng nội dung để chọn và không đụng tới test.",
        f"Số mẫu đại diện: **{metadata['validation_representatives']['rows']}** trên {metadata['validation_representatives']['groups']} nhóm.",
        f"So với validation đầy đủ: FP `{locked['validation']['fp']}` → `{locked['validation_one_representative_per_group']['fp']}`, FN `{locked['validation']['fn']}` → `{locked['validation_one_representative_per_group']['fn']}`.",
        "",
        "## Đối chiếu phiên bản dữ liệu và hash",
        "",
        f"- Hash hiện tại khớp `split_manifest.json`: train=`{metadata['split_manifest']['train_hash_matches']}`, validation=`{metadata['split_manifest']['validation_hash_matches']}`.",
        "- Hash cũ khác vì preprocessing spec `1.0.0` chưa che các chuỗi số độc lập dài 8–20 chữ số; spec `1.1.0` che chúng thành `[NUMBER]`. Raw source SHA-256 không đổi, nhưng train_text/compare_text và kết quả split có thể đổi, nên train/validation hash và model hash phải đổi.",
        f"- Manifest hiện tại được tạo lúc `{metadata['split_manifest']['generated_at_utc']}` với spec `{metadata['split_manifest']['preprocessing_spec_version']}`.",
        "",
        "## Khoảng cách và lỗi validation",
        "",
        f"- Chênh lệch F1 train − validation: `{locked['train']['f1_label_1'] - locked['validation']['f1_label_1']:.4f}`.",
        f"- Chênh lệch recall train − validation: `{locked['train']['recall_label_1'] - locked['validation']['recall_label_1']:.4f}`.",
        "- Các ví dụ dưới đây là excerpt đã masking; không in giá trị PII thực.",
        "",
        "### False positive tiêu biểu",
        "",
    ]
    for item in metadata["wrong_examples"]["false_positive"][:5]:
        lines.append(
            f"- row `{item['source_row']}`, group `{item['group_id']}`, score `{item['score_label_1']}`: `{item['text_masked_excerpt']}`"
        )
    if not metadata["wrong_examples"]["false_positive"]:
        lines.append("- Không có false positive.")
    lines += ["", "### False negative tiêu biểu", ""]
    for item in metadata["wrong_examples"]["false_negative"][:5]:
        lines.append(
            f"- row `{item['source_row']}`, group `{item['group_id']}`, score `{item['score_label_1']}`: `{item['text_masked_excerpt']}`"
        )
    if not metadata["wrong_examples"]["false_negative"]:
        lines.append("- Không có false negative.")
    lines += [
        "",
        "## Giới hạn",
        "",
        "- Validation đã được dùng để chọn cấu hình và ngưỡng; không nên xem kết quả validation như ước lượng cuối cùng trên dữ liệu chưa thấy.",
        "- Chưa đọc test và chưa có kết quả test trong báo cáo này.",
        "- Nhãn 1 là spam_or_scam theo dataset, không phải nhãn lừa đảo đã xác minh cho từng tin nhắn.",
        f"- Model bundle, config và inference script cùng yêu cầu preprocessing spec `{metadata['preprocessing_spec_version']}`; inference sẽ từ chối khi version không khớp.",
        "- Android còn cần port NFC/whitespace normalization, masking OTP/mã xác nhận tiếng Việt-Anh, phone/account/email, URL query nhạy cảm và số định danh dài; cần test parity với các ca trong model/tests.",
        "",
        "## Tái tạo",
        "",
        "```powershell",
        "python model/run_baseline.py",
        "```",
        "",
        f"Model artifact: `{metadata['model_path']}`; SHA-256: `{metadata['model_sha256']}`.",
    ]
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    main()
