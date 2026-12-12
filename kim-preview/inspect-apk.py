"""Inspect the uploaded APK without installing it or changing the worktree."""

import argparse
import hashlib
import io
import subprocess
from pathlib import Path
import zipfile


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("revision", nargs="?", default="origin/duy-tân")
    parser.add_argument("variant", nargs="?", default="debug")
    source = parser.add_mutually_exclusive_group()
    source.add_argument("--apk", type=Path, help="Inspect a freshly built local APK")
    source.add_argument("--git-path", help="Inspect a named APK stored in the revision")
    parser.add_argument("--require-kim", action="store_true", help="Fail if Kim's integration is absent")
    args = parser.parse_args()
    path = args.git_path or f"app/build/outputs/apk/{args.variant}/app-{args.variant}.apk"
    apk = args.apk.read_bytes() if args.apk else subprocess.run(
        ["git", "show", f"{args.revision}:{path}"],
        check=True,
        capture_output=True,
    ).stdout
    with zipfile.ZipFile(io.BytesIO(apk)) as archive:
        corrupt_entry = archive.testzip()
        names = archive.namelist()
        dex = b"".join(archive.read(name) for name in names if name.endswith(".dex"))
        assets = [name for name in names if name.startswith("assets/")]
        model_asset = archive.read("assets/android_weights.json.gz.bin")
    markers = (
        "KimServices", "RiskFeed", "SqliteCaseRepository", "SmsAnalysisWorker",
        "ModelSmsAnalyzer", "OfficialInboxStore", "InboxCategory", "SmsHistoryResult",
        "android_weights.json.gz.bin",
    )
    print(f"Source: {args.apk if args.apk else args.revision}")
    print(f"APK: {args.apk if args.apk else path}")
    print(f"Size: {len(apk)} bytes")
    print(f"SHA-256: {hashlib.sha256(apk).hexdigest()}")
    print(f"DEX SHA-256: {hashlib.sha256(dex).hexdigest()}")
    print(f"ZIP integrity: {'OK' if corrupt_entry is None else 'CORRUPT: ' + corrupt_entry}")
    print(f"Assets: {assets}")
    reference = Path("app/src/main/assets/android_weights.json.gz")
    if reference.exists():
        print(f"Model matches Kim's asset: {model_asset == reference.read_bytes()}")
    print("DEX markers:")
    for marker in markers:
        print(f"  {marker}: {marker.encode() in dex}")
    if args.require_kim and (corrupt_entry is not None or any(
        marker.encode() not in dex for marker in
        ("KimServices", "RiskFeed", "SqliteCaseRepository", "SmsAnalysisWorker")
    )):
        raise SystemExit("APK does not contain Kim's complete integration")


if __name__ == "__main__":
    main()
