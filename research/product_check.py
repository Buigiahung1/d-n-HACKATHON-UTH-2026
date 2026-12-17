"""Local startup preflight. Optional modules must never disable SMS."""
import sys
import webbrowser

from api import guard
from research.android_install import host_ready


def main():
    if host_ready():
        print("Mini SOC already running: http://127.0.0.1:8091/")
        flags = {arg.lower() for arg in sys.argv[1:]}
        if "--check" not in flags:
            if "--no-browser" not in flags:
                webbrowser.open("http://127.0.0.1:8091/")
            return 10
    try:
        from api.video import session
        session()
        print("Video ONNX: CPU ready (research only)")
    except Exception:
        print("Video ONNX unavailable. Check dependencies and model digest.")
    try:
        guard.rules()
        print("YARA: ready")
    except Exception:
        print("YARA unavailable.")
    ready = guard.LIBRARY.is_file() and guard.database_ready()
    print("ClamAV:", "binary and databases present" if ready else "incomplete")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
