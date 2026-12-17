"""Fixed LA-train + VN-train source-mix probe, scored on existing VN dev only."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import random
import sqlite3
import zipfile

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_auc_score
from sklearn.preprocessing import StandardScaler
from threadpoolctl import threadpool_limits

from api.voice import ROOT, decode, lfcc


def vn_rows(cache, part):
    with sqlite3.connect(cache.resolve().as_uri() + "?mode=ro&immutable=1", uri=True) as db:
        rows = db.execute(
            "SELECT speaker, label, pcm, clean FROM features WHERE part=? ORDER BY id", (part,)
        ).fetchall()
    return [
        (speaker, label == "spoof", digest, np.frombuffer(feature, dtype=np.float64))
        for speaker, label, digest, feature in rows
    ]


def la_train(archive, excluded_pcm):
    split = "ASVspoof2019_LA_train"
    protocol = "LA/ASVspoof2019_LA_cm_protocols/ASVspoof2019.LA.cm.train.trn.txt"
    rows, counts = [], Counter()
    with zipfile.ZipFile(archive) as source:
        entries = source.read(protocol).decode().splitlines()
        random.Random(42).shuffle(entries)
        for line in entries:
            speaker, key, _, _, label = line.split()
            if label not in ("bonafide", "spoof"):
                raise ValueError("Unexpected LA label")
            group = speaker, label
            if counts[group] >= 80:
                continue
            audio = decode(source.read(f"LA/{split}/flac/{key}.flac"))
            digest = hashlib.sha256(audio[:64000].tobytes()).hexdigest()
            if digest in excluded_pcm:
                continue
            excluded_pcm.add(digest)
            rows.append((speaker, label == "spoof", digest, lfcc(audio)))
            counts[group] += 1
    return rows


def inputs(rows):
    speakers, labels, _, features = zip(*rows)
    y = np.array(labels)
    counts = Counter(zip(speakers, labels))
    weights = np.array([counts[key] ** -0.5 for key in zip(speakers, labels)])
    for mask in (y, ~y):
        weights[mask] /= 2 * weights[mask].sum()
    return np.stack(features), y, weights


def run():
    cache = ROOT / "audio-cache" / "robust1.sqlite"
    vn_train, vn_dev = [vn_rows(cache, part) for part in ("train", "dev")]
    assert not {row[0] for row in vn_train} & {row[0] for row in vn_dev}
    assert not {row[2] for row in vn_train} & {row[2] for row in vn_dev}
    la = la_train(ROOT / "audio-cache" / "ASV2019-LA.zip", {r[2] for r in vn_train + vn_dev})
    vn_train, la, vn_dev = map(inputs, (vn_train, la, vn_dev))
    report = dict(
        protocol="Clean LFCC, fixed LR C=1; inverse sqrt speaker-class weighting; "
                 "equal class/source mass; LA cm.train only; VN dev AUC, no threshold",
        train_n={"VN": len(vn_train[1]), "LA": len(la[1])},
        dev_n=len(vn_dev[1]),
        vn_dev_auc={},
    )
    for name, sources in (("VN", (vn_train,)), ("LA", (la,)), ("VN+LA", (vn_train, la))):
        x, y, w = [np.concatenate(arrays) for arrays in zip(*sources)]
        w *= len(w) / w.sum()
        scaler = StandardScaler().fit(x, sample_weight=w)
        model = LogisticRegression(C=1, max_iter=1200).fit(scaler.transform(x), y, sample_weight=w)
        scores = model.decision_function(scaler.transform(vn_dev[0]))
        report["vn_dev_auc"][name] = roc_auc_score(vn_dev[1], scores)
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    with threadpool_limits(1):
        result = run()
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(result, output, indent=2)
