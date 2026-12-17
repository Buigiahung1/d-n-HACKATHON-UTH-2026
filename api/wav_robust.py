"""Wav2Vec2 pilot ablation: add paired augmented views and a scheduled LR."""
import time,json,hashlib,zipfile
import numpy as np
import torch
from torch import nn
from api.train_wav import BUNDLE,Head,extract,clip,CACHE,ROOT
from api.robust import transform
from api.voice import decode
from api.train_voice import metrics
from sklearn.metrics import roc_curve


def main():
    torch.manual_seed(42)
    torch.set_num_threads(3)
    start=time.monotonic()
    report=json.loads((ROOT/"wav-study.json").read_text())
    folder=CACHE/("wav11-"+report["run"])
    out=CACHE/"wav-robust1"
    out.mkdir(exist_ok=True)
    rows=json.loads((ROOT/"voice-study.json").read_text())["manifest"]
    assert hashlib.sha256(json.dumps(rows).encode()).hexdigest()[:12]==report["run"]
    net=BUNDLE.get_model().eval().requires_grad_(False).cuda()
    head=Head(net).cuda()
    clean=torch.from_numpy(np.concatenate([np.load(folder/f"{i}.npy") for i in range(0,len(rows),16)])).cuda()
    tr,va=[torch.tensor([i for i,r in enumerate(rows) if r[4]==p],device="cuda") for p in ("train","dev")]
    labels=torch.tensor([int(r[3]=="spoof") for r in rows],device="cuda",dtype=torch.float32)
    views=[]
    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
        for i in range(0,len(rows),16):
            dest=out/f"{i}.npy"
            if not dest.exists():
                batch=[]
                for key,_,_,_,part,digest in rows[i:i+16]:
                    x=decode(z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac"))
                    assert hashlib.sha256(x[:64000].tobytes()).hexdigest()==digest
                    rng=np.random.default_rng(int(hashlib.sha256(key.encode()).hexdigest()[:16],16))
                    mode=rng.choice(["snr10","snr20","snr30","room","ulaw","rate","gain","shift","clip"])
                    if part=="dev":
                        mode="snr20"
                    batch.append(clip(transform(x,mode,rng)))
                a=extract(net,torch.from_numpy(np.stack(batch)).cuda()).cpu().numpy()
                np.save(out/"tmp.npy",a)
                (out/"tmp.npy").replace(dest)
            views.append(np.load(dest))
    aug=torch.from_numpy(np.concatenate(views)).cuda()
    opt=torch.optim.AdamW([{"params":head.last.parameters(),"lr":1e-5},
                           {"params":head.fc.parameters(),"lr":3e-4}],weight_decay=.01)
    schedule=torch.optim.lr_scheduler.CosineAnnealingLR(opt,T_max=10)
    scaler=torch.amp.GradScaler("cuda")
    loss=nn.BCEWithLogitsLoss()
    checkpoint=out/"resume.pt"
    log,best,stale=[],float("inf"),0
    if checkpoint.exists():
        saved=torch.load(checkpoint,map_location="cpu",weights_only=True)
        for k,obj in enumerate((head,opt,schedule,scaler)):
            obj.load_state_dict(saved["states"][k])
        log,best,stale=saved["progress"]
        torch.cuda.set_rng_state(saved["rng"])
    def infer(features):
        with torch.no_grad(),torch.autocast("cuda"):
            return torch.cat([head(features[b]) for b in va.split(16)]).float()
    for epoch in range(len(log),10):
        if stale>=2:
            break
        head.train()
        total=0.
        opt.zero_grad(set_to_none=True)
        for group in tr[torch.randperm(len(tr),device="cuda")].split(64):
            for ids in group.split(16):
                x=torch.where(torch.rand(len(ids),1,1,device="cuda")<.5,aug[ids],clean[ids])
                with torch.autocast("cuda"):
                    err=loss(head(x),labels[ids])
                scaler.scale(err*len(ids)/len(group)).backward()
                total+=err.item()*len(ids)
            scaler.unscale_(opt)
            nn.utils.clip_grad_norm_(head.parameters(),1.)
            scaler.step(opt)
            scaler.update()
            opt.zero_grad(set_to_none=True)
        schedule.step()
        head.eval()
        val=loss(infer(clean),labels[va]).item()
        log.append([epoch+1,total/len(tr),val])
        if val<best:
            best,stale=val,0
            torch.save(head.state_dict(),out/"best.pt")
        else:
            stale+=1
        torch.save(dict(states=[obj.state_dict() for obj in (head,opt,schedule,scaler)],
                        progress=(log,best,stale),rng=torch.cuda.get_rng_state()),out/"tmp.pt")
        (out/"tmp.pt").replace(checkpoint)
    head.load_state_dict(torch.load(out/"best.pt",weights_only=True))
    head.eval()
    y=labels[va].cpu().numpy()
    p=infer(clean).sigmoid().cpu().numpy()
    f,r,t=roc_curve(y,p,drop_intermediate=False)
    threshold=float(t[1+np.argmin(abs(f[1:]+r[1:]-1))])
    report=dict(clean=metrics(y,p,threshold),snr20=metrics(y,infer(aug).sigmoid().cpu().numpy(),threshold),
                threshold=threshold,curve=log,seconds=time.monotonic()-start,peak_mib=torch.cuda.max_memory_allocated()/2**20,
                sha256=hashlib.sha256((out/"best.pt").read_bytes()).hexdigest())
    (ROOT/"wav-robust.json").write_text(json.dumps(report,indent=2))


if __name__=="__main__":
    main()
