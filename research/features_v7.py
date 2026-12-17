"""Sequential ZIP reads; V4 train-only partitions, V6 paired views. No audio export."""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import json
import zipfile
from pathlib import Path

import numpy as np
from scipy.fft import dct
from threadpoolctl import threadpool_limits

from api.voice import BANK
from research.domains_v4 import (ROOT, MODES, TRAIN_AUG, UNSEEN, data, decode,
                                 describe, sha, transform)

OUT = ROOT/"audio-cache"/"lfcc-phase-v7.npz"
WINDOW = np.hamming(400)


def extract(x):
    x = x[:64000]
    pre = x[1:] - .97*x[:-1]
    frames = np.lib.stride_tricks.sliding_window_view(pre,400)[::160]
    fft = np.fft.rfft(frames*WINDOW,512)
    mag = np.abs(fft)
    bank = mag**2 @ BANK
    cep = dct(np.log(np.maximum(bank,1e-10)),norm="ortho")[:,:20]
    base = [cep.mean(0),cep.std(0),np.diff(cep,axis=0).std(0)]
    # Use the upper half of frames by wideband energy, not the quiet channel floor.
    energy = bank.sum(axis=1)
    keep = energy >= np.median(energy)
    bands = bank.reshape(len(bank),20,2).sum(axis=2)
    floor = np.partition(bands,len(bands)//10,axis=0)[len(bands)//10]
    active = np.maximum(bands[keep]-floor,0)
    level = np.log1p(1000*active/(1e-10+active.sum(axis=1,keepdims=True)))
    # Spectral flatness per 500 Hz band. Phase curvature removes constant delay.
    m = mag[keep,1:].reshape(-1,16,16) + 1e-10
    flat = np.log(m.mean(2))-np.log(m).mean(2)
    unit = fft[keep]/(mag[keep]+1e-10)
    phase = (unit[:,2:]*unit[:,:-2]*unit[:,1:-1].conj()**2).real
    curvature = phase[:,:240].reshape(-1,16,15).mean(2)
    return np.concatenate(base+[level.mean(0),level.std(0),flat.mean(0),flat.std(0),
                                curvature.mean(0),curvature.std(0)])


def select(domain):
    rows,held = data(domain)
    counts = Counter()
    selected = []
    for s,k,m,l,h,c,a in rows:
        test = s in held
        if not test and m in UNSEEN:
            continue
        if domain=="LA":
            cap = (100 if m=="-" else 50 if m in UNSEEN else 25) if test else (92 if m=="-" else 23)
            if counts[s,m]>=cap:
                continue
        elif test and counts["held",l]>=500:
            continue
        counts[s,m]+=1
        if test:
            counts["held",l]+=1
        selected.append((s,k,m,l,h,c,a,test))
    return selected


def build(row,raw):
    s,k,m,l,h,c,a,test = row
    x = decode(raw)
    digest = sha(x[:64000].tobytes())
    if h and h!=digest:
        raise ValueError("Unexpected PCM")
    rng = np.random.default_rng(int(sha(k.encode())[:16],16))
    mode = str(rng.choice(TRAIN_AUG))
    views = [extract(transform(x,t,rng)) for t in (MODES if test else ("clean",mode))]
    if c and not np.allclose(views[0][:60],np.frombuffer(c)):
        raise ValueError("Clean LFCC drift")
    if not test:
        if a and not np.allclose(views[1][:60],np.frombuffer(a)):
            raise ValueError("Augmented LFCC drift")
        rng = np.random.default_rng(int(sha(("v6:"+digest).encode())[:16],16))
        snr = int(rng.choice([12,16,18,22,24,28]))
        views.append(extract(transform(x,"snr"+str(snr),rng)))
    return s,m,l=="spoof",np.stack(views),digest


def run():
    if OUT.exists():
        raise FileExistsError(OUT)
    split = json.loads((ROOT/"domains-v4.json").read_text())
    if split["script"]!=sha((ROOT/"domains_v4.py").read_bytes()):
        raise ValueError("Split drift")
    arrays = {"script":sha(Path(__file__).read_bytes())}
    seen = set()
    for d in ("VN","LA"):
        rows = select(d)
        archive = ROOT/("VoiceSpoof-VN.zip" if d=="VN" else "audio-cache/ASV2019-LA.zip")
        results = [None]*len(rows)
        with zipfile.ZipFile(archive) as z, ThreadPoolExecutor(4) as pool:
            infos = [z.getinfo(f"LA/ASVspoof2019_LA_train/flac/{r[1]}.flac") for r in rows]
            order = sorted(range(len(rows)),key=lambda i:infos[i].header_offset)
            for start in range(0,len(order),48):
                pending = [(i,pool.submit(build,rows[i],z.read(infos[i]))) for i in order[start:start+48]]
                for i,job in pending:
                    results[i] = job.result()
        for section,test in (("train",False),("probe",True)):
            subset = [r for r,row in zip(results,rows) if row[-1]==test]
            if describe(subset)!=split[d][section]:
                raise ValueError("V4 partition mismatch")
            for r in subset:
                if r[-1] in seen:
                    raise ValueError("PCM overlap")
                seen.add(r[-1])
            if test:
                subset = [r for r in subset if not r[2] or r[1] in UNSEEN]
                arrays[d+"_groups"] = np.unique([r[0] for r in subset],return_inverse=True)[1]
            arrays[d+"_"+section+"_x"] = np.stack([r[3] for r in subset])
            arrays[d+"_"+section+"_y"] = np.array([r[2] for r in subset])
        print(d,"verified",flush=True)
    with OUT.open("xb") as stream:
        np.savez(stream,**arrays)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
