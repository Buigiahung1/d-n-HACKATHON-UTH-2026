"""Fixed diagnostics only: no fitting, threshold search or eval audio access."""
import hashlib
import json
import time
import zipfile
from pathlib import Path

import numpy as np
from sklearn.metrics import roc_auc_score
from threadpoolctl import threadpool_limits

from api.quality import quality_flags
from api.robust import transform
from api.voice import ROOT, decode, lfcc, score


def summarize(rows, model):
    labels, speakers, scores, usable, features = [], [], [], [], []
    for speaker, label, audio in rows:
        labels.append(int(label == "spoof"))
        speakers.append(speaker)
        scores.append(score(audio, model))
        usable.append(not quality_flags(audio))
        features.append(lfcc(audio))
    y, p, g, keep = map(np.asarray, (labels, scores, speakers, usable))
    errors = (p >= model["threshold"]) != y
    within = [roc_auc_score(y[g==s], p[g==s]) for s in sorted(set(g)) if len(set(y[g==s])) == 2]
    return dict(n=len(rows), auc=roc_auc_score(y,p), paired_speakers=len(within),
                macro_within_speaker_auc=float(np.mean(within)) if within else None,
                error_all=float(errors.mean()), coverage=float(keep.mean()),
                error_kept=float(errors[keep].mean()) if keep.any() else None,
                class_coverage=[float(keep[y==label].mean()) for label in (0,1)]), np.asarray(features)


def load(archive, split, manifest):
    rows = []
    with zipfile.ZipFile(archive) as source:
        for speaker, key, _, label, digest in manifest:
            if label not in ("bonafide","spoof"):
                raise ValueError("Unexpected protocol label")
            audio = decode(source.read(f"LA/ASVspoof2019_LA_{split}/flac/{key}.flac"))
            if hashlib.sha256(audio[:64000].tobytes()).hexdigest() != digest:
                raise ValueError("Unexpected PCM")
            rows.append((speaker, label, audio[:64000]))
    return rows


def run():
    raw = (ROOT/"lfcc-v1.json").read_bytes()
    lock = json.loads((ROOT/"external-lock.json").read_text())["lfcc-v1"]
    model = json.loads(raw)
    assert [hashlib.sha256(raw).hexdigest(),model["threshold"]] == lock
    vn = json.loads((ROOT/"voice-study.json").read_text())["manifest"]
    vn = [(s,k,m,l,h) for k,s,m,l,part,h in vn if part == "dev"]
    la = json.loads((ROOT/"external-asv.json").read_text())["manifest"]
    assert not {row[-1] for row in vn} & {row[-1] for row in la}
    result = {"scope":"Frozen VN LFCC; VN dev and previously seen LA diagnostic only; quality gating is descriptive, not a deployment decision."}
    means = []
    for name, archive, split, manifest in (
        ("VN",ROOT/"VoiceSpoof-VN.zip","train",vn),
        ("LA",ROOT/"audio-cache/ASV2019-LA.zip","dev",la)):
        rows = load(archive,split,manifest)
        result[name] = {}
        for mode in ("clean","snr20","ulaw","short"):
            rng = np.random.default_rng(42)
            samples = [(s,l,transform(x,mode,rng)) for s,l,x in rows]
            stats, features = summarize(samples, model)
            result[name][mode] = stats
            if mode=="clean":
                means.append(features.mean(axis=0))
    shift = np.abs((means[0]-means[1])/model["scale"])
    result["mean_absolute_domain_shift_in_train_sd"] = {
        name:float(block.mean()) for name,block in zip(("mean","std","delta_std"),np.split(shift,3))}
    return result


if __name__=="__main__":
    with threadpool_limits(1):
        report = run()
    with (ROOT/"audio-diagnostics-v3.json").open("x",encoding="utf-8") as out:
        json.dump(report,out,indent=2)
