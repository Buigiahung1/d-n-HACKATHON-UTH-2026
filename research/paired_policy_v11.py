"""Application policy comparison on already-seen V8 development clips; never external."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
from time import perf_counter
from zipfile import ZipFile

import numpy as np
from threadpoolctl import threadpool_limits

from api.voice import ROOT, acoustic, decode
from research.paired_audio_v9 import summarize


def delta_ci(groups, mask, old, new):
    n=int(groups.max())+1
    draws=np.random.default_rng(20261217).multinomial(n,np.ones(n)/n,size=2000)
    counts=draws@np.bincount(groups[mask],minlength=n)
    diff=draws@np.bincount(groups[mask],weights=(new[mask].astype(int)-old[mask]),minlength=n)
    ok=counts>0
    return np.percentile(diff[ok]/counts[ok],[2.5,97.5]).tolist() if ok.any() else None


def run():
    prior=json.loads((ROOT/"selective-v8.json").read_text())
    split=json.loads((ROOT/"voice-study.json").read_text())["split"]
    records=[]
    seen=set()
    manifest=sha256()
    with ZipFile(ROOT/"VoiceSpoof-VN.zip") as source:
        protocol=source.read(next(k for k in source.namelist() if ".cm.dev." in k))
        if sha256(protocol).hexdigest()!=prior["audit"]["protocol"]:
            raise ValueError("Protocol drift")
        selected=[]
        for row in protocol.decode().splitlines():
            speaker,key,_,_,label=row.split()
            if split.get(speaker) not in ("holdout",None):
                continue
            if label not in ("bonafide","spoof"):
                raise ValueError("Unknown label")
            info=source.getinfo(f"LA/ASVspoof2019_LA_dev/flac/{key}.flac")
            selected.append((info,speaker,label=="spoof"))
        for info,speaker,label in sorted(selected,key=lambda row:row[0].header_offset):
            x=decode(source.read(info))
            digest=sha256(x[:64000].tobytes()).hexdigest()
            if digest in seen:
                raise ValueError("Duplicate")
            seen.add(digest)
            manifest.update(digest.encode())
            start=perf_counter()
            timeline,flags,votes,spoof,_,_=acoustic(x)
            elapsed=(perf_counter()-start)*1000
            if set(flags)&{"LFCC_UNAVAILABLE","AUX_UNAVAILABLE"}:
                raise RuntimeError("Invalid model pair")
            first={"SPOOF_SIGNAL":True,"NO_SPOOF_SIGNAL":False}.get(timeline[0]["assessment"])
            consensus=None if flags else spoof
            review=True if True in votes else consensus
            records.append((speaker,label,len(timeline),first,consensus,review,elapsed,flags))
    if manifest.hexdigest()!=prior["manifest"] or len(records)!=prior["all"]["n"]:
        raise ValueError("Different clip manifest")
    report=dict(scope="Known VN cm.dev clips. LFCC pair, no transcript. Not a blind test.",
                manifest=manifest.hexdigest(),script=sha256(Path(__file__).read_bytes()).hexdigest(),
                voice=sha256((ROOT.parent/"api/voice.py").read_bytes()).hexdigest())
    for name,rows in (("all",records),("multi",[r for r in records if r[2]>1])):
        speaker,y,count,first,consensus,review,latency,reasons=zip(*rows)
        speaker,idx=np.unique(speaker,return_inverse=True)
        y=np.asarray(y)
        output=report[name]=dict(speakers=len(speaker),windows=dict(Counter(count)),
            reasons=dict(Counter(flag for flags in reasons for flag in flags)),
            acoustic_ms_p50_p95_p99=np.percentile(latency,[50,95,99]).tolist())
        for key,predictions in (("first",first),("consensus",consensus),("review",review)):
            result=output[key]=summarize(list(zip(y.tolist(),predictions)))
            if key!="first":
                old=np.array([bool(p) for p in first])
                new=np.array([bool(p) for p in predictions])
                result["delta_ci95_positive_capture"]=delta_ci(idx,y,old,new)
                result["delta_ci95_review_real"]=delta_ci(idx,~y,old,new)
    return report


if __name__=="__main__":
    destination=ROOT/"paired-policy-v11.json"
    if destination.exists():
        raise FileExistsError(destination)
    with threadpool_limits(1):
        result=run()
    with destination.open("x",encoding="utf8") as out:
        json.dump(result,out,indent=2,allow_nan=False)
