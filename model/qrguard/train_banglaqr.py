"""Train/evaluate a small offline QR-image authenticity candidate.

The source is synthetic. Splitting is by source_benign_image_name so a benign
QR and its modified variants cannot cross train/test. Raw images stay outside
the repository; only the candidate state and metrics are written to output.
"""
from __future__ import annotations
import argparse, csv, hashlib, json, random, time, zipfile
from pathlib import Path
from collections import defaultdict
import numpy as np

def sha(p):
    h=hashlib.sha256()
    with open(p,'rb') as f:
        for b in iter(lambda:f.read(1024*1024),b''): h.update(b)
    return h.hexdigest()

def metrics(y,p):
    from sklearn.metrics import precision_score,recall_score,f1_score,confusion_matrix,accuracy_score
    tn,fp,fn,tp=confusion_matrix(y,p,labels=[0,1]).ravel().tolist()
    return {'n':len(y),'accuracy':float(accuracy_score(y,p)),'precision':float(precision_score(y,p,zero_division=0)),
            'recall':float(recall_score(y,p,zero_division=0)),'f1':float(f1_score(y,p,zero_division=0)),
            'confusion_matrix':[[tn,fp],[fn,tp]],'false_positive_rate':fp/(tn+fp) if tn+fp else None,
            'false_negative_rate':fn/(fn+tp) if fn+tp else None}

def main():
    ap=argparse.ArgumentParser(); ap.add_argument('--root',type=Path,required=True); ap.add_argument('--out',type=Path,required=True)
    ap.add_argument('--epochs',type=int,default=3); ap.add_argument('--seed',type=int,default=42); a=ap.parse_args()
    random.seed(a.seed); np.random.seed(a.seed)
    import torch
    from PIL import Image
    from sklearn.model_selection import GroupShuffleSplit
    from torch import nn
    from torch.utils.data import Dataset,DataLoader
    from torchvision import transforms
    a.out.mkdir(parents=True,exist_ok=True)
    meta=a.root/'metadata.csv'
    rows=list(csv.DictReader(meta.open(encoding='utf-8-sig')))
    assert len(rows)==50000 and {r['label'] for r in rows}=={'benign','malicious'}
    for r in rows: r['group']=r['source_benign_image_name'] or r['image_name']
    groups=np.array([r['group'] for r in rows]); y=np.array([r['label']=='malicious' for r in rows])
    train_idx,heldout=next(GroupShuffleSplit(n_splits=1,test_size=.30,random_state=a.seed).split(rows,y,groups))
    val_rel,test_rel=next(GroupShuffleSplit(n_splits=1,test_size=2/3,random_state=a.seed).split(heldout,y[heldout],groups[heldout]))
    val_idx=heldout[val_rel]; test_idx=heldout[test_rel]
    # 70/10/20 approximately; all groups remain disjoint.
    assert not set(groups[train_idx])&set(groups[val_idx]) and not set(groups[train_idx])&set(groups[test_idx])
    tf=transforms.Compose([transforms.Grayscale(1),transforms.Resize((64,64)),transforms.ToTensor()])
    class QR(Dataset):
        def __init__(self,idx): self.idx=list(map(int,idx))
        def __len__(self): return len(self.idx)
        def __getitem__(self,i):
            r=rows[self.idx[i]]
            folder='malicious' if r['label']=='malicious' else 'benign'
            # Zip members are extracted once into external training storage.
            im=Image.open(a.root/'images'/folder/(r['image_name']+'.png')).convert('L')
            return tf(im),torch.tensor(float(r['label']=='malicious')),r
    loaders={k:DataLoader(QR(v),batch_size=256,shuffle=k=='train',num_workers=0) for k,v in {'train':train_idx,'val':val_idx,'test':test_idx}.items()}
    class Net(nn.Module):
        def __init__(self):
            super().__init__(); self.net=nn.Sequential(nn.Conv2d(1,16,5,2),nn.ReLU(),nn.MaxPool2d(2),nn.Conv2d(16,32,3,2),nn.ReLU(),nn.Flatten(),nn.Linear(32*7*7,64),nn.ReLU(),nn.Dropout(.2),nn.Linear(64,1))
        def forward(self,x): return self.net(x).squeeze(1)
    torch.manual_seed(a.seed); model=Net(); opt=torch.optim.AdamW(model.parameters(),lr=1e-3); loss=nn.BCEWithLogitsLoss()
    started=time.perf_counter(); best=(-1,None)
    for epoch in range(a.epochs):
        model.train(); total=0
        for x,t,_ in loaders['train']:
            opt.zero_grad(); l=loss(model(x),t); l.backward(); opt.step(); total+=float(l)*len(t)
        model.eval(); probs=[];truth=[]
        with torch.no_grad():
            for x,t,_ in loaders['val']: probs.extend(torch.sigmoid(model(x)).tolist()); truth.extend(t.tolist())
        vm=metrics(np.array(truth,dtype=int),np.array(probs)>=.5)
        print(json.dumps({'epoch':epoch+1,'loss':total/len(train_idx),'val':vm},ensure_ascii=True),flush=True)
        if vm['f1']>best[0]: best=(vm['f1'],model.state_dict())
    model.load_state_dict(best[1]); model.eval()
    def evaluate(name,loader):
        prob=[]; yy=[]; details=defaultdict(list)
        with torch.no_grad():
            for x,t,rs in loader:
                prob.extend(torch.sigmoid(model(x)).tolist()); yy.extend(t.tolist())
                for field in ['provider_family','attack_type']:
                    details[field].extend(rs[field])
        pred=np.array(prob)>=.5; yy=np.array(yy,dtype=int); out={'overall':metrics(yy,pred),'by_provider':{},'by_attack':{}}
        for field in ['provider_family','attack_type']:
            key='by_provider' if field=='provider_family' else 'by_attack'
            for val in sorted(set(details[field])):
                mask=np.array([item==val for item in details[field]]); out[key][val]=metrics(yy[mask],pred[mask])
        return out
    report={'dataset':'BanglaQR-Quish','doi':'10.17632/pz95pr8pyd.1','license':'CC BY 4.0','rows':len(rows),
      'archive_sha256':sha(a.root.parent.parent/'mendeley-v1-all.zip'),'metadata_sha256':sha(meta),
      'split':'grouped by source_benign_image_name; no group leakage','counts':{k:len(v) for k,v in {'train':train_idx,'val':val_idx,'test':test_idx}.items()},
      'model':'small grayscale CNN, 64x64, 3 conv/linear stages; trained from scratch; no pretrained weights',
      'epochs':a.epochs,'seed':a.seed,'training_seconds':time.perf_counter()-started,'validation':evaluate('val',loaders['val']),'test':evaluate('test',loaders['test']),
      'limitations':['synthetic generated QR images','does not establish real-camera performance','image authenticity classifier is separate from payload URL/payment analyzer'],
      'production_promoted':False}
    torch.save(model.state_dict(),a.out/'banglaqr_cnn_candidate.pt')
    (a.out/'metrics.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    (a.out/'model_manifest.json').write_text(json.dumps({'model':'banglaqr-cnn-candidate-v1','metrics_sha256':sha(a.out/'metrics.json'),'production_promoted':False},indent=2)+'\n',encoding='utf8')
    print(json.dumps({'test':report['test'],'out':str(a.out)},ensure_ascii=True))
if __name__=='__main__': main()
