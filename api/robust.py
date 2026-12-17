"""VoiceSpoof-VN train protocol only. Reuse fixed pilot IDs; never read official eval."""
import collections as C
import hashlib
import io
import json
import random
import sqlite3
import time
import zipfile
from concurrent.futures import ThreadPoolExecutor
import numpy as np
import soundfile as sf
from scipy.signal import fftconvolve,resample_poly
from threadpoolctl import threadpool_limits
from api.voice import ROOT,decode,lfcc
from api.train_voice import SHA

CACHE=ROOT/"audio-cache"/"robust1.sqlite"
MODES=("clean","snr10","snr20","snr30","ulaw","short","room","rate","gain","shift","clip")


def transform(x,mode,rng):
    if mode.startswith("snr"):
        n=rng.normal(size=len(x))
        return (x+n*x.std()/n.std()*10**(-int(mode[3:])/20)).astype("float32")
    if mode=="room":
        h=rng.normal(size=3600)*np.exp(-np.arange(3600)/800)*.025
        h[0]=1
        return fftconvolve(x,h)[:len(x)].astype("float32")
    if mode=="ulaw":
        buf=io.BytesIO()
        sf.write(buf,x,16000,format="WAV",subtype="ULAW")
        return sf.read(io.BytesIO(buf.getvalue()),dtype="float32")[0]
    if mode=="rate":
        return resample_poly(resample_poly(x,1,2),2,1)[:len(x)]
    if mode=="gain":
        return np.clip(x*rng.uniform(.25,1.45),-1,1)
    if mode=="shift":
        return np.roll(x,int(rng.integers(-1600,1601)))
    if mode=="clip":
        limit=np.abs(x).max()*rng.uniform(.5,.85)
        return np.clip(x,-limit,limit)
    if mode=="short":
        return x[:16000]
    if mode!="clean":
        raise ValueError(mode)
    return x


def ordering(rows,study):
    used={r[0] for r in study["manifest"]}
    pilot=[r[:5] for r in study["manifest"]]
    rng=random.Random(42)
    rng.shuffle(rows)
    pools=[C.defaultdict(list),C.defaultdict(list)]
    for speaker,key,_,method,label in rows:
        if study["split"][speaker]=="train" and key not in used:
            pools[int(label=="spoof")][speaker,method].append([key,speaker,method,label,"train"])
    def cycle(pool):
        while pool:
            keys=list(pool)
            rng.shuffle(keys)
            for k in keys:
                yield pool[k].pop()
                if not pool[k]:
                    del pool[k]
    streams=list(map(cycle,pools))
    yield from pilot
    for i in range(17650):
        yield next(streams[int(i%20>=9)])


def extract():
    study=json.loads((ROOT/"voice-study.json").read_text())
    path=ROOT/"VoiceSpoof-VN.zip"
    if path.stat().st_size!=3812512893 or study["archive"]!=SHA:
        raise ValueError("Unexpected archive")
    db=sqlite3.connect(CACHE)
    db.execute("CREATE TABLE IF NOT EXISTS features(id TEXT PRIMARY KEY, speaker, method, label, part, pcm UNIQUE, mode, clean, extra)")
    db.execute("CREATE TABLE IF NOT EXISTS metadata(sha,mtime)")
    if not db.execute("SELECT 1 FROM metadata WHERE sha=? AND mtime=?",(SHA,path.stat().st_mtime_ns)).fetchone():
        with path.open("rb") as f:
            if hashlib.file_digest(f,"sha256").hexdigest()!=SHA:
                raise ValueError("Checksum mismatch")
        db.execute("INSERT INTO metadata VALUES(?,?)",(SHA,path.stat().st_mtime_ns))
        db.commit()
    pilot={r[0]:r[-1] for r in study["manifest"]}
    done={r[0] for r in db.execute("SELECT id FROM features")}
    def process(row):
        key,speaker,method,label,part=row
        raw=z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac")
        try:
            x=decode(raw)
        except (ValueError,sf.LibsndfileError):
            if key in pilot:
                raise
            return None
        pcm=hashlib.sha256(x[:64000].tobytes()).hexdigest()
        if key in pilot and pcm!=pilot[key]:
            raise ValueError("Pilot changed")
        rng=np.random.default_rng(int(hashlib.sha256(key.encode()).hexdigest()[:16],16))
        # Randomness depends only on utterance id, never class. Dev transformations are probes.
        mode=str(rng.choice(["snr10","snr20","snr30","room","ulaw","rate","gain","shift","clip"]))
        modes=[mode] if part=="train" else MODES[1:]
        return (*row,pcm,mode,lfcc(x).tobytes(),np.stack([lfcc(transform(x,m,rng)) for m in modes]).tobytes())
    start=time.monotonic()
    with zipfile.ZipFile(path) as z, ThreadPoolExecutor(5) as workers:
        rows=[s.split() for s in z.read(next(k for k in z.namelist() if "cm.train." in k)).decode().splitlines()]
        work=[r for r in ordering(rows,study) if r[0] not in done]
        for i in range(0,len(work),100):
            for result in workers.map(process,work[i:i+100]):
                if result:
                    db.execute("INSERT OR IGNORE INTO features VALUES(?,?,?,?,?,?,?,?,?)",result)
            db.commit()
            if i%2500==0:
                print(i,round(time.monotonic()-start,1),flush=True)
    print(db.execute("SELECT part,label,count(*),count(distinct speaker) FROM features GROUP BY part,label").fetchall())
    db.close()


if __name__=="__main__":
    with threadpool_limits(1):
        extract()
