"""Small, non-identifying status snapshot. No inference, network or input files."""
from functools import lru_cache
import hashlib
import importlib.util
from pathlib import Path
import threading
from time import monotonic

from api import guard

RESEARCH = Path(__file__).resolve().parents[1] / "research"
CACHE = RESEARCH / "audio-cache"
EXPECTED = {
    "lfcc-v1.json": "81f3ac22d9dc2fcdf675770c809819691f9c13d77296da4c173a84903ba08163",
    "matched-lfcc.json": "f4ac70384cbecedf1c069a0fc93d10033805458bbc24867021dc3ea09c9bb2c5",
    "audio-cache/whisper/model.bin": "dcb76c6586fc06cbdac6dd21f14cfd129cc4cdd9dce19bf4ffa62e59cbe6e6d1",
    "audio-cache/video-guard-v2/deepfakeguard_v2.onnx": "87facafa6ff2752f9e4d463ee22a43c369efa7e247eb627886f2b42c50ee9212",
    "audio-cache/vie.traineddata": "79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1",
}


@lru_cache(maxsize=16)
def _matches(name, size, modified):
    with (RESEARCH/name).open("rb") as stream:
        return hashlib.file_digest(stream,"sha256").hexdigest() == EXPECTED[name]


def verified(name):
    try:
        meta = (RESEARCH/name).stat()
        return _matches(name,meta.st_size,meta.st_mtime_ns)
    except OSError:
        return False


def installed(*names):
    return all(importlib.util.find_spec(name) is not None for name in names)


_lock = threading.Lock()
_state = "unavailable"
_last = None


def prepare_scanner():
    """One process-wide asynchronous startup, not one scanner per account."""
    global _state, _last
    def warm():
        global _state
        try:
            ready = guard.clam() == "ready"
        except Exception:
            ready = False
        with _lock:
            _state = "ready" if ready else "unavailable"

    with _lock:
        if _state == "warming" or (_last is not None and monotonic()-_last < 60):
            return
        _state, _last = "warming", monotonic()
        threading.Thread(target=warm,daemon=True,name="clam-warmup").start()


def snapshot(core):
    modules = dict.fromkeys(("qr","ocr","audio","asr","video","clamav"),"disabled")
    modules["sms"] = "ready"  # SMS weights are loaded before the HTTP listener.
    try:
        guard.rules()
        modules["yara"] = "ready"
    except Exception:
        modules["yara"] = "unavailable"
    if not core:
        prepare_scanner()
        modules["clamav"] = _state if _state!="ready" or guard.scanner.pid else "unavailable"
        dependencies = {
            "qr": installed("cv2","PIL"),
            "ocr": installed("cv2","PIL","tesserocr") and verified("audio-cache/vie.traineddata"),
            "audio": installed("numpy","scipy","soundfile") and verified("lfcc-v1.json") and verified("matched-lfcc.json"),
            "asr": installed("faster_whisper") and verified("audio-cache/whisper/model.bin") and
                   all((CACHE/"whisper"/n).is_file() for n in ("config.json","tokenizer.json","vocabulary.txt")),
            "video": installed("av","cv2","onnxruntime") and verified("audio-cache/video-guard-v2/deepfakeguard_v2.onnx")
        }
        for name,ok in dependencies.items():
            modules[name] = "verified" if ok else "unavailable"
    return modules
