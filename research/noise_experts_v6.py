"""Development-only paired intervention: one additional noisy view per train clip.

Keep V4 speaker/attack partitions and V5 gate/classifier hyperparameters.
No external evaluation data, classifier export or threshold search.
"""
import json
from pathlib import Path
import zipfile

import numpy as np
from threadpoolctl import threadpool_limits

from research.domains_v4 import (MODES, ROOT, UNSEEN, bootstrap, data, decode,
    describe, dump, lfcc, prepare, sha, stats, transform, weights)
from research.experts_v5 import clf


def noise_view(x, digest):
    rng = np.random.default_rng(int(sha(("v6:"+digest).encode())[:16],16))
    # Do not use the exact 20 dB challenge as the training recipe.
    snr = int(rng.choice([12,16,18,22,24,28]))
    return lfcc(transform(x, "snr"+str(snr), rng))


def augment(domain, train):
    wanted = {row[4] for row in train}
    noisy = {}
    rows, held = data(domain)
    archive = ROOT/("VoiceSpoof-VN.zip" if domain=="VN" else "audio-cache/ASV2019-LA.zip")
    with zipfile.ZipFile(archive) as z:
        for speaker,key,method,_,known,_,_ in rows:
            if speaker in held or method in UNSEEN or (known and known not in wanted):
                continue
            try:
                x = decode(z.read(f"LA/ASVspoof2019_LA_train/flac/{key}.flac"))
            except ValueError:
                continue
            digest = sha(x[:64000].tobytes())
            if digest in wanted:
                noisy[digest] = noise_view(x,digest)
                if len(noisy)==len(wanted):
                    break
    if set(noisy)!=wanted or len(wanted)!=len(train):
        raise ValueError("Incomplete or duplicate train views")
    return np.vstack([np.vstack((r[3],noisy[r[4]])) for r in train])


def run():
    prior = json.loads((ROOT/"experts-v5.json").read_text())
    split = json.loads((ROOT/"domains-v4.json").read_text())
    if (prior["script"]!=sha((ROOT/"experts_v5.py").read_bytes()) or
            prior["prior"]!=sha((ROOT/"domains_v4.py").read_bytes())):
        raise ValueError("Protocol mismatch")
    report = dict(script=sha(Path(__file__).read_bytes()),threshold=.5,
                  scope="V4 train-only development holdouts, A05/A06 vs bona fide")
    occupied, matrices, probes, experts = set(), [], {}, []
    for domain in ("VN","LA"):
        train, probe, _ = prepare(domain,occupied)
        if describe(train)!=split[domain]["train"] or describe(probe)!=split[domain]["probe"]:
            raise ValueError("Partition drift")
        x = augment(domain,train)
        y = np.repeat([r[2] for r in train],3)
        experts.append(clf().fit(x,y,sample_weight=weights(np.zeros(len(y),int),y)))
        matrices.append((x,y))
        probes[domain] = [r for r in probe if not r[2] or r[1] in UNSEEN]
    x,y = (np.concatenate(block) for block in zip(*matrices))
    domains = np.repeat([0,1],[len(block[1]) for block in matrices])
    gate = clf().fit(x,domains,sample_weight=weights(domains,y))
    for idx,(domain,probe) in enumerate(probes.items()):
        groups,_,y,features,_ = map(np.asarray,zip(*probe))
        report[domain] = {}
        for i,mode in enumerate(MODES):
            x = features[:,i]
            alpha = gate.predict_proba(x)[:,1]
            a,b = (model.predict_proba(x)[:,1] for model in experts)
            p = (1-alpha)*a+alpha*b
            metrics = stats(y,p)
            v5 = prior[domain]["unseen"][mode]["routed"]["auc"]
            report[domain][mode] = dict(metrics=metrics, v5_auc=v5,
                delta_auc=metrics["auc"]-v5, gate_error=float(np.mean((alpha>=.5)!=idx)),
                auc_ci95=bootstrap(y,groups,[np.zeros(len(y)),p])["ci95_mix_minus_target"])
            # Constant scores have AUC .5. Convert the bootstrap contrast to absolute AUC.
            report[domain][mode]["auc_ci95"] = [v+.5 for v in report[domain][mode]["auc_ci95"]]
    dump("noise-experts-v6.json",report)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
