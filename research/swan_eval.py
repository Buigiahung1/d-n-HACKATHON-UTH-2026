"""One-off, memory-only external challenge using the authors' 18 public examples.
Korshunov, Chen, Garner & Marcel, IJCB 2023, https://swan-df.github.io/
No media files, speaker IDs, crops, transcripts or per-person scores are written.
"""
from collections import Counter
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import pickle
import re
from time import perf_counter
from urllib.request import build_opener, HTTPRedirectHandler

import av
import numpy as np
from sklearn.metrics import roc_auc_score
from threadpoolctl import threadpool_limits

from api import video
from research.selective_v8 import (get_inputs, extract, feature_key, predict,
                                   quality_flags, summarize, MODELS)

ROOT=Path(__file__).resolve().parent
BASE="https://swan-df.github.io/"
INDEX="2469bd0cc524f2f70252a396d952676917816216dd1e48ae2a050728c206f2ad"
FILE=ROOT/"swan-v8.json"
LOCK=ROOT/"swan-lock-v8.json"


def targets(raw):
    if sha256(raw).hexdigest()!=INDEX:
        raise ValueError("Public example index changed; verify the authors' labels")
    paths=re.findall(r'[^\s"\'<>]*\.mp4',raw.decode())
    if len(set(paths))!=18 or len(paths)!=18:
        raise ValueError("Incomplete gallery")
    for i,path in enumerate(paths):
        pair=i//6+1
        if not re.fullmatch(f"videos/pair{pair}/[a-zA-Z0-9_-]+[.]mp4",path) or path.endswith("-vc.mp4")!=(i%6>=2):
            raise ValueError("Unexpected gallery order")
    return paths


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,*args):
        return None


def fetch(path,limit):
    with build_opener(NoRedirect()).open(BASE+path,timeout=25) as response:
        data=response.read(limit+1)
        if response.status!=200 or not 0<len(data)<=limit:
            raise ValueError("Invalid media size or response")
        return data


def ratio(a,b):
    return int(a)/int(b) if b else None


def decision_summary(labels,values,accept):
    y=np.asarray(labels,bool)
    p=np.asarray(values,float)
    valid=np.isfinite(p)
    keep=np.asarray(accept,bool)
    if not (y.shape==keep.shape==p.shape) or not len(y) or (keep&~valid).any() or ((p[valid]<0)|(p[valid]>1)).any():
        raise ValueError("Invalid decisions")
    pred=p>=.5
    tp,tn,fp,fn=map(int,[(keep&y&pred).sum(),(keep&~y&~pred).sum(),
                          (keep&~y&pred).sum(),(keep&y&~pred).sum()])
    return dict(n=len(y),spoof=int(y.sum()),scored=int(valid.sum()),decided=int(keep.sum()),
                coverage=ratio(keep.sum(),len(y)),tp=tp,tn=tn,fp=fp,fn=fn,
                abstain_real=int((~keep&~y).sum()),abstain_fake=int((~keep&y).sum()),
                auc_scored=float(roc_auc_score(y[valid],p[valid])) if len(np.unique(y[valid]))==2 else None,
                precision=ratio(tp,tp+fp),recall=ratio(tp,tp+fn),fpr=ratio(fp,tn+fp),fnr=ratio(fn,tp+fn),
                f1=ratio(2*tp,2*tp+fp+fn),positive_capture=ratio(tp,y.sum()),
                selective_error=ratio(fp+fn,keep.sum()))


def waveform(raw):
    # Identical decode for both models, no path access or ASR.
    with av.open(BytesIO(raw),format="mov",options={"enable_drefs":"0","use_absolute_path":"0",
                 "protocol_whitelist":"pipe"}) as container:
        if len(container.streams.audio)!=1 or not 0<(container.duration or 0)<=30*av.time_base:
            raise ValueError("Unsupported audio track")
        stream=container.streams.audio[0]
        stream.codec_context.thread_count=1
        converter=av.AudioResampler(format="fltp",layout="mono",rate=16000)
        parts=[]
        count=0
        for frame in container.decode(stream):
            for f in converter.resample(frame):
                parts.append(f.to_ndarray().ravel())
                count+=f.samples
            if count>=64000:
                break
        if count<64000:
            parts.extend(f.to_ndarray().ravel() for f in converter.resample(None))
        x=np.concatenate(parts)[:64000].astype(np.float64)
        if len(x)<8000 or not np.isfinite(x).all():
            raise ValueError("Invalid audio")
        return x


def save(path,data):
    with path.open("x",encoding="utf8") as out:
        json.dump(data,out,indent=2,allow_nan=False)


def run():
    if FILE.exists() or LOCK.exists():
        raise FileExistsError("Locked challenge: do not re-open as unseen")
    prior=json.loads((ROOT/"selective-lock-v8.json").read_text())
    models,known,cache=get_inputs()
    digests={v:sha256(pickle.dumps(m,protocol=5)).hexdigest() for v,m in models.items()}
    if digests!=prior["models"] or cache!=prior["cache"]:
        raise ValueError("Estimator drift")
    video.session()
    paths=targets(fetch("",300000))
    save(LOCK,dict(index=INDEX,source=BASE,code=sha256(Path(__file__).read_bytes()).hexdigest(),
        video_code=sha256(Path(video.__file__).read_bytes()).hexdigest(),models=digests,
        design="All 3 ordered pairs: originals x2, four swaps with converted audio. No tuning. Video median over all scored; decision only when consistent. Audio V6 vs V7 on identical first <=4 s, unique PCM; secondary first 320px swap per pair plus both originals. Descriptive only.",
        threshold=.5,margin=.1))
    yv=[]; scores=[]; keep=[]; elapsed=[]
    ya=[]; xa=[]; bad=[]; first=[]
    seen=set()
    reasons=Counter()
    manifest=sha256()
    for i,path in enumerate(paths):
        label=i%6>=2
        yv.append(label)
        try:
            raw=fetch(path,24*2**20)
        except (OSError,ValueError):
            reasons["unavailable_or_size"]+=1
            scores.append(None); keep.append(False)
            continue
        manifest.update(sha256(raw).digest())
        start=perf_counter()
        try:
            result=video.analyze(raw)
        except ValueError:
            result={"video":{},"evidence":["VIDEO_FORMAT"]}
        elapsed.append((perf_counter()-start)*1000)
        s=result["video"].get("medianSpoof")
        scores.append(s)
        keep.append(s is not None and "VIDEO_DISAGREEMENT" not in result["evidence"])
        reasons.update(result["evidence"])
        try:
            x=waveform(raw)
        except (ValueError,av.error.FFmpegError,OSError):
            reasons["audio_unusable"]+=1
            continue
        finally:
            del raw
        h=sha256(x.tobytes()).digest()
        if h in seen:
            reasons["audio_duplicate"]+=1
            continue
        seen.add(h)
        features=extract(x)
        if feature_key(features) in known:
            reasons["prior_feature"]+=1
            continue
        xa.append(features); ya.append(label); bad.append(bool(quality_flags(x)))
        first.append(i%6<3)
    out=dict(scope="Author-selected public examples, only three dependent pairs. Not a population estimate.",
             manifest=manifest.hexdigest(),counts=dict(reasons),video=decision_summary(yv,scores,keep),
             video_ms_p50_p95=np.percentile(elapsed,[50,95]).tolist() if elapsed else None,audio={})
    if xa:
        y,x,limited=map(np.asarray,(ya,xa,bad))
        for name,mask in (("unique",np.ones(len(y),bool)),("one_variant",np.asarray(first))):
            if not mask.any():
                continue
            group=out["audio"][name]=dict(n=int(mask.sum()),spoof=int(y[mask].sum()))
            for version,sel in MODELS.items():
                prob=predict(*models[version],np.ascontiguousarray(x[mask,sel]))
                group[version]=summarize(y[mask],prob,limited[mask])
    save(FILE,out)
    print("External pilot completed; video decisions:",sum(keep),"of",len(yv),"audio unique:",len(ya))


if __name__=="__main__":
    with threadpool_limits(1):
        run()
