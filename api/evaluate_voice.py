"""Recompute held-speaker dev predictions; paired cluster intervals, no final test."""
import io
import time
import zipfile
import hashlib
import json
import numpy as np
import torch
import soundfile as sf
from sklearn.metrics import roc_auc_score
from threadpoolctl import threadpool_limits
from api.train_voice import metrics
from api.train_wav import BUNDLE,CACHE,Head,extract,clip
from api.voice import ROOT,BUNDLE as LFCC,score,decode


def run():
    torch.set_num_threads(4)
    data = json.loads((ROOT/"voice-study.json").read_text())
    rows = [r for r in data["manifest"] if r[4]=="dev"]
    model = json.loads(LFCC.read_text())
    config = json.loads((ROOT/"wav-study.json").read_text())
    folder = CACHE/("wav11-"+config["run"])
    if hashlib.sha256((folder/"best.pt").read_bytes()).hexdigest()!=config["sha256"]:
        raise ValueError("Checkpoint mismatch")
    net = BUNDLE.get_model().eval().cuda()
    head = Head(net).cuda()
    head.load_state_dict(torch.load(folder/"best.pt",weights_only=True))
    head.eval()
    @torch.no_grad()
    def predict(batch):
        x = torch.from_numpy(np.stack([clip(v) for v in batch])).cuda()
        with torch.autocast("cuda"):
            return head(extract(net,x)).float().sigmoid().cpu().numpy()
    noise = np.random.default_rng(42)
    y = np.array([int(r[3]=="spoof") for r in rows])
    speakers = np.array([r[1] for r in rows])
    wave,base,latency = [],[],[]
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
        for key,_,_,_,_,digest in rows:
            x = decode(z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac"))
            if hashlib.sha256(x[:64000].tobytes()).hexdigest()!=digest:
                raise ValueError("PCM mismatch")
            buf = io.BytesIO()
            sf.write(buf,x,16000,format="WAV",subtype="ULAW")
            wave.append([x,x[:16000],x+noise.normal(0,x.std()/10,len(x)).astype("float32"),decode(buf.getvalue())])
            t = time.perf_counter()
            base.append(score(x,model))
            elapsed = time.perf_counter()
            predict([x])
            latency.append([(elapsed-t)*1000,(time.perf_counter()-elapsed)*1000])
    report = {"ms_lfcc_wav":np.percentile(latency,[50,95],axis=0).tolist()}
    for i,kind in enumerate(["clean","first_second","snr20","ulaw"]):
        scores = np.concatenate([predict([r[i] for r in wave[j:j+16]]) for j in range(0,len(rows),16)])
        report[kind] = metrics(y,scores,config["threshold"])
        if not i:
            clean = scores
    rng = np.random.default_rng(42)
    clusters = [np.flatnonzero(speakers==s) for s in sorted(set(speakers))]
    intervals = []
    base = np.array(base)
    for _ in range(2000):
        ids = np.concatenate([clusters[k] for k in rng.integers(len(clusters),size=len(clusters))])
        if len(set(y[ids]))<2:
            continue
        a,b = (roc_auc_score(y[ids],p[ids]) for p in [base,clean])
        intervals.append([a,b,b-a])
    report["paired_auc_lfcc_wav_delta"] = np.percentile(intervals,[2.5,97.5],axis=0).tolist()
    report["valid_replicates"] = len(intervals)
    (ROOT/"voice-comparison.json").write_text(json.dumps(report,indent=2))
    print(report)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
