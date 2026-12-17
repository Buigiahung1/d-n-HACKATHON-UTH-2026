"""Local, in-memory dev microbenchmark. No transcripts or audio output."""
import io
import json
import time
import zipfile

import numpy as np
import soundfile as sf

from api.server import assess
from api.voice import ROOT, analyze_audio, decode


def measure(fn, items):
    times, missing = [], 0
    for item in items:
        start = time.perf_counter()
        result = fn(item)
        times.append((time.perf_counter() - start) * 1000)
        missing += "NO_TRANSCRIPT" in result["evidence"]
    return dict(first_ms=times[0], warm_n=len(times)-1,
                p50_p95_p99_ms=np.percentile(times[1:], [50,95,99]).tolist(),
                no_transcript_total=missing)


def clips():
    manifest = json.loads((ROOT/"voice-study.json").read_text())["manifest"]
    keys = [k for k,_,_,_,part,_ in manifest if part == "dev"]
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as archive:
        for key in keys[:21]:
            x = decode(archive.read(f"LA/ASVspoof2019_LA_train/flac/{key}.flac"))
            buf = io.BytesIO()
            sf.write(buf, np.resize(x, 240000), 16000, format="WAV")
            yield buf.getvalue()


if __name__ == "__main__":
    print("SMS", measure(assess, ["doi so, ck ngay"]*101))
    print("VN dev repeated to 15s", measure(analyze_audio, clips()))
