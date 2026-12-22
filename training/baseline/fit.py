"""Three streaming linear decision scores. Research only. No Android writes."""
import argparse, sys, struct, re, unicodedata as ud, json, hashlib
from pathlib import Path
from collections import Counter
import numpy as np
import scipy.sparse as sp
from sklearn.linear_model import LogisticRegression
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics import average_precision_score
from train_eval import require, utc, validate, components, folds, metrics, mask_key


ROOT=Path(__file__).resolve().parent
def norm(s):
    s=ud.normalize('NFKC',s[:1024]).lower()
    s=''.join(c for c in s if ud.category(c)!='Cf')
    s=re.sub(r'\S*(?:https?://|www\.|@)\S*',' url ',s)
    s=re.sub('[0-9]+',' so ',s)
    s=re.sub('[^a-zà-ỹ]+',' ',s)
    # limit to Latin letters used in Vietnamese after NFKC
    return ' '.join(re.sub('[^a-zà-öø-ÿăđĩũơưạ-ỹ]+',' ',s).split())[:320]

def mkrows(c,h):
    ts=c['turns']
    prior=[]
    for i,t in enumerate(ts):
        if i and 'at' in t and (utc(t['at'])-utc(ts[i-1]['at'])).total_seconds()>=120: prior=[]
        if h and t['action']=='H': break
        prior=([norm(t['text'])]+prior)[:4]
        x=tuple(prior)
        y=t['action']=='H'
        if h:
            future=ts[i+1:i+1+h]
            y=any(u['action']=='H' for u in future)
            if len(future)<h and not y: continue
        yield (x,int(y),c['id'])

def vector(v,rows,depth):
    return sp.hstack([v.transform([x[lag] if len(x)>lag else '' for x,_,_ in rows])
                      for lag in range(depth)],format='csr')
def model(chats,depth=4):
    # train-only vocabulary and IDF, current and three previous turns get different weights
    docs=sorted({norm(t['text']) for c in chats for t in c['turns']})
    v=TfidfVectorizer(analyzer='char',ngram_range=(3,5),binary=True,lowercase=False,
                      min_df=2,max_features=12000,dtype=np.float64).fit(docs)
    heads=[]
    for h in range(3):
        rr=[r for c in chats for r in mkrows(c,h)]
        ys=[r[1] for r in rr]
        require(len(set(ys))==2,'Horizon %d needs both training classes'%h)
        count=Counter(x[:depth] for x,y,i in rr)
        length=Counter(i for x,y,i in rr)
        weights=np.array([1/(count[x[:depth]]*length[i]) for x,y,i in rr])
        weights/=weights.mean()
        a=LogisticRegression(C=1.,class_weight='balanced',solver='liblinear',random_state=42,max_iter=1000)
        a.fit(vector(v,rr,depth),ys,sample_weight=weights)
        require(a.n_iter_.max()<1000,'no convergence')
        heads.append(a)
    return v,heads

def get_metrics(y,s):
    return dict(**metrics(y,[int(i>0) for i in s]),
        AP=round(float(average_precision_score(y,s)),5) if len(set(y))>1 else None)

def experiment(chats,real,windows):
    validate(chats,real)
    g,near=components(chats,real)
    held={}
    detail=[]
    for tag,ai,bi in folds(chats,g,windows):
        require(len(ai) and len(bi) and not set(g[ai])&set(g[bi]),'invalid or empty fold')
        a,b=([chats[i] for i in indices] for indices in [ai,bi])
        if windows:
            require(all(utc(c['available_at'])<utc(tag) for c in a),'late training label')
        entry=dict(fold=tag,train=len(a),validation=len(b),results={})
        used={mask_key(t['text']) for c in a for t in c['turns']}
        used.update(mask_key(' '.join(reversed(x))) for c in a for x,y,i in mkrows(c,0))
        for depth in [1,4]:
            v,heads=model(a,depth)
            for h,head in enumerate(heads):
                rr=[r for c in b for r in mkrows(c,h)]
                val=[r for r in rr if not {mask_key(r[0][0]),mask_key(' '.join(reversed(r[0])))}&used]
                require(val,'empty eligible validation')
                y=[r[1] for r in val]
                s=head.decision_function(vector(v,val,depth)).tolist()
                missing=np.flatnonzero(v.transform([x[0] for x,_,_ in val]).getnnz(axis=1)==0)
                # Explicit abstention counts as no alert in binary evaluation. Do not report fold AP if missing.
                for k in missing: s[k]=0.0
                name=('one' if depth==1 else 'context')+'_'+str(h)
                train=[r for c in a for r in mkrows(c,h)]
                ts=head.decision_function(vector(v,train,depth)).tolist()
                val_report=get_metrics(y,s)
                if len(missing):val_report['AP']=None
                entry['results'][name]=dict(purged=len(rr)-len(val),abstained=int(len(missing)),train=get_metrics([r[1] for r in train],ts),val=val_report)
                held.setdefault(name,[]).extend(zip(y,s))
        detail.append(entry)
    pooled={k:get_metrics(*zip(*r)) for k,r in held.items()}
    for k in pooled:
        if any(fold['results'][k]['abstained'] for fold in detail): pooled[k]['AP']=None
    return dict(chats=len(chats),turns=sum(len(c['turns']) for c in chats),groups=len(set(g)),
                similar_links=near,folds=detail,pooled=pooled)
