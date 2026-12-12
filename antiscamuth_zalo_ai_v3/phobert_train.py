"""Train on exact V2 grouped fit/dev; existing known validation only. No locked test access."""
import argparse,collections,json,random,shutil,sys,zipfile,time,platform
from pathlib import Path
from types import SimpleNamespace
from phobert_assets import check,Segmenter,files,sha
from text_models import normalize
BASE=Path(__file__).resolve().parent
class ProjectSource:
    def __init__(self,root,kind):
        self.root=Path(root);base='model/data/processed' if kind=='sms' else 'model/data/external/vnphish/raw/data';ext='csv' if kind=='sms' else 'jsonl';m='model/data/processed/split_manifest.json' if kind=='sms' else 'model/data/external/vnphish/source_split_manifest.json';self.names=[m]+[f'{base}/{s}.{ext}' for s in ('train','validation')]
    def infolist(self):return [SimpleNamespace(filename=n) for n in self.names]
    def read(self,i):
        n=i.filename
        if n not in self.names:raise ValueError('Source not allowlisted')
        return (self.root/n).read_bytes()

def data(root,archive,kind):
    import numpy as np
    from source_data import load,decontaminate,sha as hashbytes
    from train_text import merge_groups
    base='model/data/processed' if kind=='sms' else 'model/data/external/vnphish/raw/data'
    z=zipfile.ZipFile(archive) if archive else ProjectSource(root,kind)
    try:a,b,h=load(z,base,kind)
    finally:
        if archive:z.close()
    a,au=decontaminate(a,b);a,mg=merge_groups(a);y=np.array([r[1] for r in a]);g=np.array([r[2] for r in a]);locked=json.loads((BASE/'references/phobert_locked_split.json').read_text())[kind];tr=np.array(locked['fit']);dv=np.array(locked['dev']);ref=json.loads((BASE/'models'/f'{kind}_frozen.json').read_text());gh=lambda ix:hashbytes('\n'.join(sorted(set(g[ix]))).encode())
    if locked['source_sha256']!=h or hashbytes(json.dumps(a,ensure_ascii=False,separators=(',',':')).encode())!=locked['clean_sha256'] or sorted([*tr,*dv])!=list(range(len(a))):raise ValueError('Locked source/row fingerprint mismatch')
    if gh(tr)!=ref['fit_groups_sha256'] or gh(dv)!=ref['dev_groups_sha256'] or len(tr)!=ref['fit_n'] or len(dv)!=ref['dev_n']:raise ValueError('V2 split mismatch')
    assert not set(g[tr])&set(g[dv]);return [a[i] for i in tr],[a[i] for i in dv],b,sorted(map(str,set(y))),{'source_sha256':h,'audit':au,'merged':mg,'fit_groups_sha256':gh(tr),'dev_groups_sha256':gh(dv),'official_test_opened':False}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',default='.');p.add_argument('--archive');p.add_argument('--assets',type=Path,required=True);p.add_argument('--out',type=Path,required=True);p.add_argument('--task',choices=['scenario','sms'],default='scenario');p.add_argument('--epochs',type=int,choices=[1,2,3,4,5],default=3);p.add_argument('--batch-size',type=int,choices=[1,2,4],default=2);p.add_argument('--seed',type=int,default=42);p.add_argument('--smoke',action='store_true');a=p.parse_args()
    print('Loading training dependencies...',flush=True)
    import torch,numpy as np,transformers
    from transformers import AutoTokenizer,AutoModelForSequenceClassification,DataCollatorWithPadding
    from torch.utils.data import DataLoader
    from sklearn.metrics import log_loss
    from source_data import metrics
    if not torch.cuda.is_available():raise RuntimeError('CUDA unavailable; refusing automatic CPU fallback')
    out=a.out.resolve();assets=a.assets.resolve()
    if out.exists():raise ValueError('Output already exists; choose a new folder')
    if shutil.disk_usage(out.parent if out.parent.exists() else BASE).free<8*1024**3:raise RuntimeError('Require >=8 GiB free for checkpoint safety')
    torch.set_num_threads(2);random.seed(a.seed);np.random.seed(a.seed);torch.manual_seed(a.seed);torch.cuda.manual_seed_all(a.seed)
    print('Checking data and model assets...',flush=True);fit,dev,known,labels,protocol=data(a.root,a.archive,a.task);manifest=check(assets);seg=Segmenter(assets)
    tok=AutoTokenizer.from_pretrained(assets/'base',local_files_only=True,trust_remote_code=False,use_fast=False);model=AutoModelForSequenceClassification.from_pretrained(assets/'base',local_files_only=True,trust_remote_code=False,num_labels=len(labels),id2label=dict(enumerate(labels)),label2id={l:i for i,l in enumerate(labels)})
    for v in model.parameters():v.requires_grad=False
    for mod in [model.roberta.encoder.layer[-2:],model.classifier]:
        for v in mod.parameters():v.requires_grad=True
    model.to('cuda');batch=a.batch_size;accum=32//batch
    def encode_rows(rr,tag):
        result=[]
        for i,(text,y,g) in enumerate(rr):
            item=tok(seg(normalize(text)),max_length=128,truncation=True,padding=False);item['labels']=labels.index(y);result.append(dict(item))
            if (i+1)%200==0:print(tag,'segmented',i+1,'/',len(rr),flush=True)
        return result
    if a.smoke:fit=fit[:8];dev=dev[:4];known=[];accum=2
    tr=encode_rows(fit,'fit');dv=encode_rows(dev,'development');kv=encode_rows(known,'known validation') if known else []
    coll=DataCollatorWithPadding(tok,padding=True,pad_to_multiple_of=8,return_tensors='pt');loader=DataLoader(tr,batch_size=batch,shuffle=True,generator=torch.Generator().manual_seed(a.seed),num_workers=0,collate_fn=coll)
    counts=np.bincount([x['labels'] for x in tr],minlength=len(labels));weights=torch.tensor(len(tr)/(len(labels)*np.maximum(counts,1)),dtype=torch.float32,device='cuda');opt=torch.optim.AdamW([v for v in model.parameters() if v.requires_grad],lr=2e-5,weight_decay=.01);scaler=torch.amp.GradScaler('cuda');out.mkdir(parents=True);torch.cuda.reset_peak_memory_stats()
    def write(n,v):(out/n).write_text(json.dumps(v,ensure_ascii=False,indent=2),encoding='utf8')
    def predict(rr):
        model.eval();probs=[]
        with torch.inference_mode():
            for x in DataLoader(rr,batch_size=batch,collate_fn=coll,num_workers=0):
                x.pop('labels');probs.extend(model(**{k:v.to('cuda') for k,v in x.items()}).logits.float().softmax(1).cpu().tolist())
        pp=np.array(probs);assert np.isfinite(pp).all();return pp
    def epoch():
        model.train();total=0.;opt.zero_grad(set_to_none=True)
        for i,x in enumerate(loader):
            x={k:v.to('cuda') for k,v in x.items()};y=x.pop('labels');end=min(((i//accum)+1)*accum,len(loader));begin=(i//accum)*accum;n=min(end*batch,len(tr))-begin*batch
            with torch.amp.autocast('cuda',dtype=torch.float16):loss=torch.nn.functional.cross_entropy(model(**x).logits,y,weight=weights,reduction='sum')
            if not bool(torch.isfinite(loss)):raise RuntimeError('Non-finite loss')
            scaler.scale(loss/n).backward();total+=float(loss.detach())
            if i+1==end:scaler.unscale_(opt);torch.nn.utils.clip_grad_norm_([v for v in model.parameters() if v.requires_grad],1.);scaler.step(opt);scaler.update();opt.zero_grad(set_to_none=True)
            if (i+1)%40==0:print('batch',i+1,'/',len(loader),'loss',round(total/min((i+1)*batch,len(tr)),4),flush=True)
        return total/len(tr)
    if a.smoke:
        old=model.classifier.out_proj.weight.detach().clone();loss=epoch();predict(dv)
        if torch.equal(old,model.classifier.out_proj.weight):raise RuntimeError('Classifier not updated')
        write('smoke.json',{'status':'SMOKE_PASS_NOT_FULL_TRAINING','loss':loss,'gpu':torch.cuda.get_device_name(0),'peak_vram':torch.cuda.max_memory_reserved()});print('PHOBERT GPU SMOKE PASS',flush=True);return
    def evaluate(rr,pp):
        yy=[labels[x['labels']] for x in rr];return metrics(yy,[labels[i] for i in pp.argmax(1)],labels)
    history=[];best=-1.;best_epoch=0;best_path=None
    for ep in range(1,a.epochs+1):
        loss=epoch();pp=predict(dv);m=evaluate(dv,pp);history.append({'epoch':ep,'train_weighted_loss':loss,'dev_macro_f1':m['macro_f1'],'dev_unweighted_log_loss':float(log_loss([r['labels'] for r in dv],pp,labels=list(range(len(labels)))))})
        write('history.json',history);print(history[-1],flush=True)
        if m['macro_f1']>best+1e-6:
            new=out/f'checkpoint_{ep}';model.save_pretrained(new,safe_serialization=True);tok.save_pretrained(new);best=m['macro_f1'];best_epoch=ep;best_path=new
        if ep-best_epoch>=2:break
    del model,opt;torch.cuda.empty_cache();model=AutoModelForSequenceClassification.from_pretrained(best_path,local_files_only=True,trust_remote_code=False,use_safetensors=True).to('cuda');pp=predict(dv);assert abs(evaluate(dv,pp)['macro_f1']-best)<1e-8;kp=predict(kv);report={'status':'TRAINED_RESEARCH','task':a.task,'labels':labels,'checkpoint':best_path.name,'checkpoint_sha256':files(best_path),'assets_manifest_sha256':sha(assets/'asset_manifest.json'),'upstream_revision':manifest['revision'],'protocol':protocol,'fit_n':len(tr),'dev_n':len(dv),'known_validation_n':len(kv),'seed':a.seed,'best_epoch':best_epoch,'history':history,'dev':evaluate(dv,pp),'known_validation':evaluate(kv,kp),'scope':'known validation; not independent, not Zalo ground truth','runtime':{'python':platform.python_version(),'torch':torch.__version__,'transformers':transformers.__version__,'gpu':torch.cuda.get_device_name(0),'peak_vram':torch.cuda.max_memory_reserved()},'configuration':{'partial_layers':2,'batch_size':batch,'accumulation':accum,'max_length':128,'learning_rate':2e-5,'mixed_precision':'fp16'}};write('training_report.json',report);print('PHOBERT TRAINED:',report['known_validation']['macro_f1'],flush=True)
if __name__=='__main__':main()
