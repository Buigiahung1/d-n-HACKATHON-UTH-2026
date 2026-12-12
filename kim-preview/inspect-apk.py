"""Inspect the uploaded APK without installing it or changing the worktree."""

import hashlib
import io
import subprocess
import sys
from pathlib import Path
import zipfile


def main() -> None:
    revision = sys.argv[1] if len(sys.argv) > 1 else "origin/duy-tân"
    variant = sys.argv[2] if len(sys.argv) > 2 else "debug"
    path = f"app/build/outputs/apk/{variant}/app-{variant}.apk"
    apk = subprocess.run(
        ["git", "show", f"{revision}:{path}"],
        check=True,
        capture_output=True,
    ).stdout
    with zipfile.ZipFile(io.BytesIO(apk)) as archive:
        names = archive.namelist()
        dex = b"".join(archive.read(name) for name in names if name.endswith(".dex"))
        assets = [name for name in names if name.startswith("assets/")]
        model_asset = archive.read("assets/android_weights.json.gz.bin")
    markers = (
        "KimServices", "RiskFeed", "SqliteCaseRepository", "SmsAnalysisWorker",
        "ModelSmsAnalyzer", "OfficialInboxStore", "android_weights.json.gz.bin",
    )
    print(f"Revision: {revision}")
    print(f"APK: {path}")
    print(f"Size: {len(apk)} bytes")
    print(f"SHA-256: {hashlib.sha256(apk).hexdigest()}")
    print(f"Assets: {assets}")
    reference = Path("app/src/main/assets/android_weights.json.gz")
    if reference.exists():
        print(f"Model matches Kim's asset: {model_asset == reference.read_bytes()}")
    print("DEX markers:")
    for marker in markers:
        print(f"  {marker}: {marker.encode() in dex}")


if __name__ == "__main__":
    main()
