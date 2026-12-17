"""Local LFCC countermeasure. No pickle or remote audio URLs."""
import io
import json
from hashlib import sha256
from functools import lru_cache
from pathlib import Path
from threading import Lock
import numpy as np
import soundfile as sf
from scipy.fft import dct
from scipy.signal import resample_poly

ROOT = Path(__file__).resolve().parents[1] / "research"
BUNDLE = ROOT / "lfcc-v1.json"
LOCK = Lock()
freq = np.linspace(0, 41, 257)
BANK = np.maximum(0,1-np.abs(freq[:,None]-np.arange(1,41))).astype("float32")


def decode(data):
    try:
        audio = sf.SoundFile(io.BytesIO(data))
    except sf.LibsndfileError as error:
        raise ValueError("Invalid audio") from error
    with audio as f:
        if f.format not in ("WAV","FLAC") or not 8000 <= f.samplerate <= 48000 or f.channels > 2:
            raise ValueError("Expected mono/stereo WAV or FLAC")
        if not .5 <= f.frames/f.samplerate <= 30:
            raise ValueError("Expected 0.5 to 30 seconds")
        channels = f.read(dtype="float32",always_2d=True)
        # Opposite channel excursions can cancel when averaged. Validate before mixing.
        if len(channels)!=f.frames or not np.isfinite(channels).all() or np.abs(channels).max()>2:
            raise ValueError("Unusable audio")
        x = channels.mean(axis=1)
        if np.std(x)<1e-5:
            raise ValueError("Unusable audio")
        return resample_poly(x,16000,f.samplerate).astype("float32")


def lfcc(x):
    x = x[:64000]
    x = x[1:] - .97*x[:-1]
    frames = np.lib.stride_tricks.sliding_window_view(x,400)[::160]
    power = np.abs(np.fft.rfft(frames*np.hamming(400),512))**2
    c = dct(np.log(np.maximum(power @ BANK,1e-10)),norm="ortho")[:,:20]
    return np.concatenate([c.mean(0),c.std(0),np.diff(c,axis=0).std(0)])


def score(x, model):
    z = (lfcc(x)-model["mean"])/model["scale"]
    return float(1/(1+np.exp(-np.clip(z @ model["coef"]+model["bias"],-60,60))))


@lru_cache(maxsize=1)
def whisper():
    from faster_whisper import WhisperModel
    return WhisperModel(str(ROOT/"audio-cache/whisper"), device="cpu", compute_type="int8",
                        cpu_threads=4, local_files_only=True)


def _window(x):
    from api.quality import quality_flags, tree_score
    flags = quality_flags(x[:64000])
    value = None
    spoof = None
    try:
        raw=BUNDLE.read_bytes()
        if sha256(raw).hexdigest()!="81f3ac22d9dc2fcdf675770c809819691f9c13d77296da4c173a84903ba08163":
            raise ValueError("Artifact changed")
        model = json.loads(raw)
        value = score(x,model)
        if not np.isfinite(value) or not 0<=value<=1:
            raise ValueError("Invalid score")
        spoof = value >= model["threshold"]
    except (OSError, ValueError, KeyError, TypeError, ArithmeticError):
        flags.append("LFCC_UNAVAILABLE")
    auxiliary = None
    try:
        raw=(ROOT/"matched-lfcc.json").read_bytes()
        if sha256(raw).hexdigest()!="f4ac70384cbecedf1c069a0fc93d10033805458bbc24867021dc3ea09c9bb2c5":
            raise ValueError("Artifact changed")
        candidate=json.loads(raw)
        auxiliary=tree_score(lfcc(x),candidate)
        if not np.isfinite(auxiliary) or not 0<=auxiliary<=1:
            raise ValueError("Invalid auxiliary score")
        if spoof is not None and (auxiliary>=candidate["threshold"])!=spoof:
            flags.append("MODEL_DISAGREEMENT")
    except (OSError,ValueError,KeyError,TypeError,ArithmeticError):
        auxiliary=None
        flags.append("AUX_UNAVAILABLE")
    return flags, spoof, value, auxiliary


def windows(x):
    # Keep the original first window. Anchor the last one at EOF, never pad silence.
    width = 64000
    starts = [0]
    while starts[-1]+width < len(x):
        starts.append(min(starts[-1]+width, len(x)-width))
    for start in starts:
        yield start, x[start:start+width]


def acoustic(x):
    """Fixed LFCC pair only, no transcript or contextual decisions."""
    if x.ndim!=1 or not 8000 <= len(x) <= 480000 or not np.isfinite(x).all():
        raise ValueError("Expected 0.5 to 30 seconds at 16 kHz")
    timeline = []
    flags = []
    votes = set()
    for start, segment in windows(x):
        reasons, vote, primary, secondary = _window(segment)
        if not timeline:
            # Keep the V8 numeric fields scoped to the first window.
            value = primary if vote is not None else None
            auxiliary = secondary
        flags.extend(reasons)
        if not reasons and vote is not None:
            votes.add(vote)
        timeline.append(dict(startMs=start//16, endMs=(start+len(segment))//16,
                             assessment="INSUFFICIENT_DATA" if reasons or vote is None else
                             "SPOOF_SIGNAL" if vote else "NO_SPOOF_SIGNAL", reasons=reasons))
    if len(votes)>1:
        flags.append("AUDIO_TEMPORAL_CONFLICT")
    flags = list(dict.fromkeys(flags))
    spoof = next(iter(votes)) if len(votes)==1 else None
    return timeline, flags, votes, spoof, value, auxiliary


def analyze_audio(data):
    from api.server import assess
    from api.campaign import add_context_evidence
    x = decode(data)
    timeline, flags, votes, spoof, value, auxiliary = acoustic(x)
    evidence = flags.copy()
    if True in votes and flags:
        evidence.append("AUDIO_PARTIAL_SIGNAL")
    try:
        with LOCK:
            parts,_ = whisper().transcribe(x, language="vi",beam_size=1,vad_filter=True)
            transcript = " ".join(s.text for s in parts).strip()
    except Exception:
        transcript = ""
    result = assess(transcript)
    add_context_evidence(result,transcript)
    result["contentRisk"] = result["risk"] if transcript else "INSUFFICIENT_DATA"
    result["identity"] = "UNVERIFIED"
    result["voiceAssessment"] = ("INSUFFICIENT_DATA" if flags or spoof is None
                                 else "SPOOF_SIGNAL" if spoof else "NO_SPOOF_SIGNAL")
    if not transcript:
        evidence.append("NO_TRANSCRIPT")
    if spoof and not flags:
        evidence.append("SPOOF_SIGNAL")
    result["audio"] = {"spoofScore":float(value) if value is not None else None,
                       "scoreScope":"FIRST_WINDOW","windows":timeline,
                       "uncertainty":{"abstained":bool(flags),"reasons":list(flags),
                                      "calibrated":False,"inspectedSamples":len(x)},
                       "quality":"limited" if flags or spoof is None else "nominal",
                       "model":"lfcc-v1","matchedScore":auxiliary}
    if result["risk"] != "HIGH_RISK":
        result["risk"] = "REVIEW" if True in votes or result["risk"]=="REVIEW" else "INSUFFICIENT_DATA"
    result["evidence"] += evidence
    result["action"] += " Không xác nhận danh tính bằng giọng nói. Gọi lại số quen thuộc."
    return result
