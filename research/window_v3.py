"""Paired VN development diagnostic, frozen model and threshold."""
import hashlib
import json
import zipfile

import numpy as np
from sklearn.metrics import roc_auc_score
from threadpoolctl import threadpool_limits

from api.voice import ROOT, BUNDLE, decode, score


def offsets(n):
    end = max(0, n - 64000)
    return sorted({0, end // 2, end})


def run():
    raw = BUNDLE.read_bytes()
    model = json.loads(raw)
    lock = json.loads((ROOT/"external-lock.json").read_text())["lfcc-v1"]
    if [hashlib.sha256(raw).hexdigest(), model["threshold"]] != lock:
        raise ValueError("Changed baseline")
    rows = json.loads((ROOT/"voice-study.json").read_text())["manifest"]
    train = {row[-1] for row in rows if row[4] == "train"}
    values = []
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as source:
        for key, _, _, label, split, digest in rows:
            if split != "dev":
                continue
            audio = decode(source.read(f"LA/ASVspoof2019_LA_train/flac/{key}.flac"))
            if digest in train or hashlib.sha256(audio[:64000].tobytes()).hexdigest() != digest:
                raise ValueError("Unexpected PCM or train overlap")
            if label not in ("bonafide", "spoof"):
                raise ValueError("Unexpected label")
            scores = [score(audio[i:i+64000], model) for i in offsets(len(audio))]
            values.append((label == "spoof", len(scores), scores[0], np.mean(scores)))
    y, count, first, mean = np.asarray(values).T
    report = {"lock": lock, "windows": int(count.sum())}
    for name, mask in (("all",count > 0), ("long",count > 1)):
        group = report[name] = {"n": int(mask.sum()), "spoof": int(y[mask].sum())}
        for policy, p in (("first",first), ("mean",mean)):
            group[policy] = {
                "auc": float(roc_auc_score(y[mask],p[mask])) if len(set(y[mask])) == 2 else None,
                "errors": int(np.sum((p[mask] >= model["threshold"]) != y[mask])),
            }
    return report


if __name__ == "__main__":
    with threadpool_limits(1):
        result = run()
    with (ROOT/"window-v3.json").open("x", encoding="utf8") as out:
        json.dump(result, out, indent=2, allow_nan=False)
