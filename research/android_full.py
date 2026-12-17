"""Full Android companion; fresh isolated demo vault, no browser or persistent secrets."""
from getpass import getpass
import os
from pathlib import Path
import secrets
import sys
import tempfile
from api.secure import create
from api.capabilities import snapshot
from api.guard import clam
from api.transport_tls import start_https

ROOT=Path(__file__).resolve().parents[1]


def configure_free_review():
    """Session-only opt-in; never pick up a general or potentially billed API key."""
    os.environ.pop("UTH_GEMINI_FREE_CONFIRMED", None)
    os.environ.pop("UTH_GEMINI_FREE_KEY", None)
    print("Gemini chi nhan loai dau hieu khi nguoi danh gia 18+ dong y. Khong gui link hoac tin nhan.")
    choice = input("Chi go FREE neu da xac nhan du an Google Free Tier KHONG lien ket thanh toan. Enter = chi dung AI local: ")
    if choice.strip() == "FREE":
        key = getpass("Khoa rieng cho may chu (de trong de tat Gemini): ").strip()
        if key and key.isascii() and key.isprintable() and not any(c.isspace() for c in key):
            os.environ["UTH_GEMINI_FREE_KEY"] = key
            os.environ["UTH_GEMINI_FREE_CONFIRMED"] = "1"
            print("Da nhan cau hinh, chua xac minh khoa hay goi dich vu.")
            return
    print("Chi dung AI local.")


def main():
    if sys.argv[1:] not in ([],["--check"],["--free-review"]):
        raise SystemExit("Expected --check, --free-review or no arguments")
    if clam()!="ready":
        raise SystemExit("Full profile requires ClamAV engine and definitions")
    modules=snapshot(False)
    if any(v not in ("ready","verified","warming") for v in modules.values()):
        raise SystemExit("Missing modules: "+str(modules))
    from api.video import session
    from api.voice import whisper
    from api.server import assess
    session()
    whisper()
    if "MODEL_ERROR" in assess("Kiểm tra kết nối")["evidence"]:
        raise SystemExit("SMS model unavailable")
    print("FULL: SMS, audio, ASR, video, QR/OCR dependency checks, YARA and ClamAV ready.",flush=True)
    if sys.argv[1:] == ["--check"]:
        return
    if sys.argv[1:] == ["--free-review"]:
        configure_free_review()
    owner=getpass("Admin password (12+): ")
    judge=getpass("Different Judge password (12+): ")
    if owner==judge or min(len(owner.strip()),len(judge.strip()))<12 or max(len(owner),len(judge))>128:
        raise SystemExit("Use separate passwords of 12 to 128 characters")
    with tempfile.TemporaryDirectory(dir=ROOT/"research/audio-cache") as tmp:
        with create(Path(tmp)/"vault.sqlite",secrets.token_bytes(32),secrets.token_hex(32),
                    port=8091,judge=secrets.token_hex(32)) as server:
            server.passwords={"owner":owner.encode(),"judge":judge.encode()}
            start_https(server,os.environ)
            print("FULL Android on loopback 8091. Temporary isolated demo. Zalo live off. Ctrl+C stops.",flush=True)
            try:
                server.serve_forever()
            except KeyboardInterrupt:
                pass


if __name__=="__main__":
    main()
