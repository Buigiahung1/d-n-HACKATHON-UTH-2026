"""Score one URL offline using V4 by default; older models remain explicit options."""

import argparse
import json
from pathlib import Path

import joblib

from prepare import DomainGroups, normalized_url
from train_url import sha256

ROOT = Path(__file__).resolve().parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("url", nargs="?", help="URL text. Omit to enter it locally when prompted.")
    parser.add_argument("--run", type=Path)
    choice = parser.add_mutually_exclusive_group()
    choice.add_argument("--v2", action="store_true", help="Use the locked v2 research model.")
    choice.add_argument("--shape", action="store_true", help="Use the two-threshold follow-up experiment.")
    choice.add_argument("--v3", action="store_true", help="Use the locked V3 URL-only experiment.")
    choice.add_argument("--v4", action="store_true", help="Use the selected V4 model (default).")
    parser.add_argument("--psl", type=Path, default=ROOT / "raw" / "public_suffix_list.dat")
    args = parser.parse_args()
    args.v4 = args.v4 or not any((args.v2, args.shape, args.v3))
    value = args.url if args.url is not None else input("URL: ")
    try:
        url, _, _, _ = normalized_url(value, DomainGroups(args.psl))
    except ValueError as error:
        parser.exit(2, json.dumps({"status": "unusable_input", "reason": str(error)}) + "\n")
    rows = [{"url_text": url.split("://", 1)[1]}]
    generation = "url_v3" if args.v3 else ("url_v2" if args.v2 or args.shape else "url_v1")
    if args.v4:
        generation = "url_v4"
    run = args.run or ROOT / "trained" / generation
    if args.shape or args.v3 or args.v4:
        from url_v2_shape import shape_outputs, url_shape

        name = "url_v2_shape" if args.shape else generation
        lock_file = "shape_model_lock.json" if args.shape else "model_lock.json"
        model = json.loads((run / lock_file).read_text(encoding="utf-8"))
        artifact = run / (name + ".joblib")
        if sha256(artifact) != model["model_sha256"]:
            parser.error("Model artifact hash mismatch")
        bundle = joblib.load(artifact)
        infer = shape_outputs
        if args.v3 or args.v4:
            from url_v3 import outputs

            if sha256(args.psl) != model["psl_sha256"]:
                parser.error("Public Suffix List differs from the model lock")
            if args.v3 and any(expert["mix"] != 0.0 for expert in bundle.values()):
                infer = outputs
        values, cutoffs = infer(bundle, rows)
        score = float(values[0])
        thresholds = {key: float(values[0]) for key, values in cutoffs.items()}
        status = "below_threshold"
        if score >= thresholds["strong"]:
            status = "strong_signal"
        elif score >= thresholds["review"]:
            status = "needs_review"
        print(json.dumps({
            "model": name, "shape": url_shape(rows[0]), "score": score,
            "thresholds": thresholds, "status": status,
        }))
        return
    if args.v2:
        from url_v2 import components, design

        model = json.loads((run / "model_lock.json").read_text(encoding="utf-8"))
        artifact = run / "url_v2.joblib"
        if sha256(artifact) != model["artifact_sha256"]:
            parser.error("Model artifact hash mismatch")
        bundle = joblib.load(artifact)
        if (bundle["name"], bundle["threshold"]) != (model["name"], model["threshold"]):
            parser.error("Model operating point differs from the lock")
        name = model["name"]
        score = float(components(bundle, design(rows))[name][0])
    threshold = model["threshold"]
    print(json.dumps({
        "model": name, "score": score, "threshold": threshold,
        "status": "phishing_signal" if score >= threshold else "below_threshold",
    }))


if __name__ == "__main__":
    main()
