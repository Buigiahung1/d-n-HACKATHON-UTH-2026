"""Install only the reviewed debug APK on a single authorized Android target."""
import hashlib
import http.client
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / "release/UTH-3.0-v8/AntiScamUTH-debug.apk"
if (ROOT/"AntiScamUTH-debug.apk").is_file():
    APK = ROOT/"AntiScamUTH-debug.apk"
DIGEST = "6a4552910994d9e37797d6337e03f184030d63e9b41b77942db6d5146505ffc3"
PACKAGE = "com.uth.smsguard.uth2026"
HEALTH = "/api/v2/health"
PORT = "tcp:8091"


def find_adb():
    roots = [ROOT/"tools/android-sdk"]
    roots.extend(Path(os.environ[k]) for k in ("ANDROID_HOME", "ANDROID_SDK_ROOT") if os.getenv(k))
    for root in roots:
        candidate = root/"platform-tools/adb.exe"
        if candidate.is_file():
            return candidate
    return shutil.which("adb.exe")


def host_ready():
    conn = http.client.HTTPConnection("127.0.0.1", 8091, timeout=4)
    try:
        conn.request("GET", HEALTH)
        response = conn.getresponse()
        return response.status == 200 and json.loads(response.read(16384)).get("api") == "ready"
    except (http.client.HTTPException, OSError, ValueError, AttributeError):
        return False
    finally:
        conn.close()


def device_ready(data):
    status, _, raw = data.replace("\r\n", "\n").partition("\n\n")
    try:
        return status.split()[:2] in (["HTTP/1.0", "200"], ["HTTP/1.1", "200"]) and json.loads(raw).get("api") == "ready"
    except (ValueError, AttributeError):
        return False


def install(adb, apk, check_only=False):
    devices = [line.split() for line in adb("devices").splitlines()
               if line.strip() and not line.startswith(("List of devices", "*"))]
    if len(devices) != 1 or devices[0][1:2] != ["device"]:
        print("Connect exactly one trusted USB device/emulator; authorize USB debugging. No installation attempted.")
        return 2
    target = ("-s", devices[0][0])
    if check_only:
        print("Device ready. Host API:", "ready" if host_ready() else "offline")
        return 0
    if "Success" not in adb(*target, "install", "-r", str(apk)).splitlines():
        print("Install failed. Existing data retained; no uninstall attempted.")
        return 1
    if not adb(*target, "shell", "pm", "path", PACKAGE).startswith("package:"):
        print("Could not verify package.")
        return 1
    print("Debug APK installed. Existing app data retained.")
    if not host_ready():
        print("Host API offline. Start START_DEMO.bat and retry; offline SMS is still available.")
        return 3
    mappings = [line.split()[-1] for line in adb(*target, "reverse", "--list").splitlines()
                if line.split()[-2:-1] == [PORT]]
    if mappings and mappings != [PORT]:
        print("Port 8091 already maps elsewhere. Existing tunnel unchanged.")
        return 3
    if not mappings:
        adb(*target, "reverse", "--no-rebind", PORT, PORT)
    # ADB reverse can close both directions when nc sees EOF before the HTTP reply.
    probe = r"(printf 'GET /api/v2/health HTTP/1.0\r\nHost: 127.0.0.1:8091\r\nConnection: close\r\n\r\n'; sleep 2) | toybox nc -w 5 -W 5 127.0.0.1 8091"
    if not device_ready(adb(*target, "shell", "-T", probe)):
        print("Device API unverified. Check the USB tunnel and toybox nc support.")
        return 3
    print("API ready from Android. Open AntiScam UTH and select USB analysis.")
    return 0


def main():
    executable = find_adb()
    if not executable:
        print("Missing adb.exe. Check Android SDK platform-tools.")
        return 1
    if not APK.is_file() or hashlib.sha256(APK.read_bytes()).hexdigest() != DIGEST:
        print("Reviewed APK missing or SHA-256 mismatch. Stopped.")
        return 1
    print("APK SHA-256 verified:", APK.name)

    def adb(*args):
        result = subprocess.run([executable, *args], capture_output=True,
                                timeout=180 if "install" in args else 15)
        if result.returncode:
            raise RuntimeError("ADB command failed")
        # Windows ADB can return CR CR LF even with -T. Normalize before text decoding.
        return result.stdout.replace(b"\r\r\n", b"\r\n").decode("utf-8", errors="replace")

    try:
        return install(adb, APK, "--check-only" in sys.argv[1:])
    except (OSError, RuntimeError, subprocess.TimeoutExpired):
        print("ADB failed or timed out. Check device authorization, installed signature and USB connection. No uninstall attempted.")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
