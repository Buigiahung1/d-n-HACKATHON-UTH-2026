"""Run from repo root with the project interpreter. Only temporary fixture data."""
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile
import threading

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from api.secure import create


def main():
    package = "java/com/uth/smsguard"
    with tempfile.TemporaryDirectory(dir=ROOT / ".gradle-local/.tmp") as temp:
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", temp,
                        ROOT / f"app/src/main/{package}/DemoTransport.java",
                        ROOT / f"app/src/main/{package}/MobilePolicy.java",
                        ROOT / f"app/src/test/{package}/DemoTransportFixture.java"], check=True)
        os.environ["UTH_JUDGE_PASSWORD"] = secrets.token_hex(20)
        os.environ["UTH_OWNER_PASSWORD"] = secrets.token_hex(20)
        with create(Path(temp)/"db", secrets.token_bytes(32), secrets.token_hex(24),
                    judge=secrets.token_hex(24)) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            try:
                subprocess.run(["java", "-cp", temp, "com.uth.smsguard.DemoTransportFixture",
                                str(server.server_port)], check=True, timeout=60)
            finally:
                server.shutdown()


if __name__ == "__main__":
    main()
