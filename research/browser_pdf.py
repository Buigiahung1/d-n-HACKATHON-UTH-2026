"""Run a real browser download against a temporary loopback Mini SOC."""
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile
import threading

from api.secure import create

ROOT = Path(__file__).resolve().parent

if __name__=="__main__":
    if sys.argv[1:] not in ([],["--capture"],["--core"]):
        raise SystemExit("Usage: python -m research.browser_pdf [--capture | --core]")
    with tempfile.TemporaryDirectory(dir=ROOT/"audio-cache") as folder:
        os.environ["UTH_JUDGE_PASSWORD"]="fixture-judge-ephemeral"
        os.environ.pop("UTH_OWNER_PASSWORD",None)
        if sys.argv[1:]==["--core"]:
            from research.portable import create_demo
            demo=create_demo(Path(folder),secrets.token_hex(24),os.environ["UTH_JUDGE_PASSWORD"])
        else:
            demo=create(Path(folder)/"demo.sqlite",os.urandom(32),secrets.token_hex(24),
                        "",0,secrets.token_hex(24))
        with demo as server:
            threading.Thread(target=server.serve_forever,daemon=True).start()
            try:
                env={k:os.environ[k] for k in ("PATH","SystemRoot","ProgramFiles","TEMP","TMP","USERPROFILE","LOCALAPPDATA") if k in os.environ}
                env["UTH_TEST_PORT"]=str(server.server_port)
                subprocess.run(["node",ROOT/"browser_pdf.cjs",*sys.argv[1:]],env=env,timeout=60,check=True)
            finally:
                server.shutdown()
