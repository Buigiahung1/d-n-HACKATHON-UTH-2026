"""Fine-tune final transformer layer only on the LFCC pilot split (CUDA)."""
import hashlib
import json
import time
import zipfile
import numpy as np
import torch
import torchaudio
from torch import nn
from sklearn.metrics import roc_curve
from api.voice import ROOT, decode
from api.train_voice import metrics, SHA

CACHE = ROOT/"audio-cache"
torch.hub.set_dir(str(CACHE/"torch"))
BUNDLE = torchaudio.pipelines.WAV2VEC2_BASE


def clip(x):
    # Repeat short utterances instead of learning zero-padding lengths.
    return np.resize(x,32000)


def extract(net,x):
    with torch.no_grad(),torch.autocast("cuda",dtype=torch.float16):
        return net.extract_features(x,num_layers=11)[0][-1].half()


class Head(nn.Module):
    def __init__(self,net):
        super().__init__()
        self.last = net.encoder.transformer.layers[-1].requires_grad_(True)
        self.fc = nn.Sequential(nn.LayerNorm(1536),nn.Dropout(.2),nn.Linear(1536,1))

    def forward(self,x):
        x = self.last(x)[0].float()
        return self.fc(torch.cat([x.mean(1),x.std(1)],1)).flatten()


def main():
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA required for this experiment")
    torch.manual_seed(42)
    torch.set_num_threads(4)
    print(torch.cuda.get_device_name(),torch.version.cuda,flush=True)
    study = json.loads((ROOT/"voice-study.json").read_text())
    rows = study["manifest"]
    assert study["archive"]==SHA and {r[4] for r in rows}=={"train","dev"}
    assert not {r[1] for r in rows if r[4]=="train"} & {r[1] for r in rows if r[4]=="dev"}
    run = hashlib.sha256(json.dumps(rows).encode()).hexdigest()[:12]
    folder = CACHE/("wav11-"+run)
    folder.mkdir(parents=True,exist_ok=True)
    net = BUNDLE.get_model().eval().requires_grad_(False).cuda()
    parts = []
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
        for i in range(0,len(rows),16):
            path = folder/f"{i}.npy"
            if not path.exists():
                batch = []
                for key,_,_,_,_,digest in rows[i:i+16]:
                    x = decode(z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac"))
                    if hashlib.sha256(x[:64000].tobytes()).hexdigest()!=digest:
                        raise ValueError("Audio mismatch")
                    batch.append(clip(x))
                a = extract(net,torch.tensor(np.stack(batch),device="cuda")).cpu().numpy()
                np.save(folder/"temp.npy",a)
                (folder/"temp.npy").replace(path)
            parts.append(np.load(path))
    features = torch.from_numpy(np.concatenate(parts)).cuda()
    del parts
    labels = torch.tensor([int(r[3]=="spoof") for r in rows],device="cuda",dtype=torch.float32)
    tr,va = [torch.tensor([i for i,r in enumerate(rows) if r[4]==part],device="cuda") for part in ("train","dev")]
    head = Head(net).cuda()
    optimizer = torch.optim.AdamW([{"params":head.last.parameters(),"lr":1e-5},
                                   {"params":head.fc.parameters(),"lr":3e-4}],weight_decay=.01)
    scaler = torch.amp.GradScaler("cuda")
    loss = nn.BCEWithLogitsLoss()
    log = []
    checkpoint = folder/"resume.pt"
    best,stale = float("inf"),0
    if checkpoint.exists():
        state = torch.load(checkpoint,map_location="cpu",weights_only=True)
        head.load_state_dict(state["head"])
        optimizer.load_state_dict(state["optimizer"])
        scaler.load_state_dict(state["scaler"])
        log,best,stale = state["log"],state["best"],state["stale"]
        torch.cuda.set_rng_state(state["rng"])
    y = labels[va].cpu().numpy()
    for epoch in range(len(log),10):
        if stale>=2:
            break
        head.train()
        total = 0.
        optimizer.zero_grad(set_to_none=True)
        for group in tr[torch.randperm(len(tr),device="cuda")].split(64):
            for ids in group.split(16):
                with torch.autocast("cuda"):
                    err = loss(head(features[ids]),labels[ids])
                total += err.item()*len(ids)
                scaler.scale(err*(len(ids)/len(group))).backward()
            scaler.unscale_(optimizer)
            nn.utils.clip_grad_norm_(head.parameters(),1.)
            scaler.step(optimizer)
            scaler.update()
            optimizer.zero_grad(set_to_none=True)
        head.eval()
        with torch.no_grad(),torch.autocast("cuda"):
            logits = torch.cat([head(features[b]) for b in va.split(16)]).float()
            val = loss(logits,labels[va]).item()
        log.append([epoch+1,total/len(tr),val])
        print(log[-1],flush=True)
        if val<best:
            best,stale = val,0
            torch.save(head.state_dict(),folder/"best.pt")
        else:
            stale+=1
        torch.save(dict(head=head.state_dict(),optimizer=optimizer.state_dict(),scaler=scaler.state_dict(),
                        log=log,best=best,stale=stale,rng=torch.cuda.get_rng_state()),folder/"tmp.pt")
        (folder/"tmp.pt").replace(checkpoint)
    head.load_state_dict(torch.load(folder/"best.pt",weights_only=True))
    head.eval()
    with torch.no_grad(),torch.autocast("cuda"):
        p = torch.cat([head(features[b]) for b in va.split(16)]).float().sigmoid().cpu().numpy()
    f,r,t = roc_curve(y,p,drop_intermediate=False)
    threshold = float(t[1+np.argmin(abs(f[1:]+r[1:]-1))])
    report = metrics(y,p,threshold)
    report.update(threshold=threshold,curve=log,run=run,peak_allocated_mb=torch.cuda.max_memory_allocated()/2**20,
                  sha256=hashlib.sha256((folder/"best.pt").read_bytes()).hexdigest())
    (ROOT/"wav-study.json").write_text(json.dumps(report,indent=2))
    print(report)


if __name__=="__main__":
    main()
