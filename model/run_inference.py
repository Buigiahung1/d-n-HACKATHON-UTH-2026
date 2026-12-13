"""Local inference entry point using the same preprocessing spec as training."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

import joblib


try:
    ROOT = Path(__file__).resolve().parents[1]
except NameError:
    ROOT = Path.cwd().resolve()
    if ROOT.name == "model":
        ROOT = ROOT.parent
sys.path.insert(0, str(ROOT / "model/scripts"))
from sms_preprocessing import PREPROCESSING_SPEC_VERSION, preprocess_message  # noqa: E402


MODEL_PATH = ROOT / "model/artifacts/tfidf_logreg_baseline.joblib"


def predict(message: str) -> dict:
    bundle = joblib.load(MODEL_PATH)
    bundle_spec = bundle.get("preprocessing_spec_version")
    config_spec = bundle.get("config", {}).get("preprocessing_spec_version")
    if bundle_spec != PREPROCESSING_SPEC_VERSION or config_spec != PREPROCESSING_SPEC_VERSION:
        raise RuntimeError(
            f"Preprocessing spec mismatch: bundle={bundle_spec}, config={config_spec}, "
            f"runtime={PREPROCESSING_SPEC_VERSION}"
        )
    train_text = preprocess_message(message)
    score = float(bundle["pipeline"].predict_proba([train_text])[0, 1])
    threshold = float(bundle["threshold"])
    return {
        "label": int(score >= threshold),
        "score_label_1": round(score, 6),
        "threshold": threshold,
        "preprocessing_spec_version": PREPROCESSING_SPEC_VERSION,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--text", required=True, help="SMS cần phân loại; không được ghi lại vào log")
    args = parser.parse_args()
    print(json.dumps(predict(args.text), ensure_ascii=False))
    return 0


if __name__ == "__main__":
    main()
