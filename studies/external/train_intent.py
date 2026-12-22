"""NC academic auxiliary detector. Labels cover a single complete message. No text or IDs in the runtime file."""
from pathlib import Path
import os,sys,re,json,hashlib,collections
for k in ('OMP_NUM_THREADS','OPENBLAS_NUM_THREADS','MKL_NUM_THREADS'):os.environ[k]='1'
import numpy as np
from sklearn.feature_extraction.text import CountVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.metrics import confusion_matrix
from sklearn.model_selection import GroupKFold
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]/'training'))
from features import normalize
PATS=dict(line.split('\t')for line in (HERE/'intent.tsv').read_text(encoding='utf8').splitlines())
REG=[re.compile(r'\b(?:'+x+r')\b',re.ASCII) for x in PATS.values()]
SHA=['67773741f009bde8551a2e9b8d09455fd947e7a723b37c1c39b052ae6a321d4c','2a961829deba06d487536c1a3d88625b8f3cf767d57597f7100d1b4ba6df2acf','fc3a86cc3e56f3219d136256dedc4eb47e34174b6f45551ac0d612ed412c5bd0']
def featurize(t):
    x=np.array([bool(p.search(t))for p in REG],dtype=float)
    # Two separate families of evidence. Exclude receipts and negative instructions.
    act=bool(x[0] or x[1] or x[4] or x[2] or x[12] or x[11] or x[20])
    motive=bool(x[5:11].any() or x[3] or x[21])
    return x,act and motive and not x[14] and not x[16]
def groups(rows,limit):
    parent=list(range(len(rows)))
    def root(i):
        while i!=parent[i]:
            parent[i]=parent[parent[i]];i=parent[i]
        return i
    def union(i,j):
        a,b=root(i),root(j);parent[max(a,b)]=min(a,b)
    ix={}
    forbidden={s for s,t in rows[limit:]}
    blocked={i for i,(s,t)in enumerate(rows[:limit])if s in forbidden}
    edges=[]
    for i,(seed,t)in enumerate(rows):
        if i<limit:edges.append((i,ix.setdefault(seed,i)))
    # Purge entire source seeds shared across partitions and direct text matches first.
    # Build train groups on remaining texts. A purged generic greeting must not bridge unrelated seeds.
    mat=CountVectorizer(binary=True,analyzer='char',ngram_range=(3,3),dtype=np.int32).fit_transform([t for _,t in rows])
    size=mat.getnnz(axis=1)
    for s in range(0,len(rows),128):
        a=(mat[s:s+128]@mat.T).tocoo()
        i,j=a.row+s,a.col
        keep=(i<j)&(a.data>=.8*(size[i]+size[j]-a.data))
        for u,v in zip(i[keep],j[keep]):
            if u<limit<=v:blocked.add(int(u))
            elif v<limit:edges.append((int(u),int(v)))
    for u,v in edges:
        if u not in blocked and v not in blocked:union(u,v)
    ix={}
    for i,(seed,t) in enumerate(rows[:limit]):
        if i not in blocked:union(i,ix.setdefault(seed,i))
    return np.array([root(i) if i not in blocked else -1 for i in range(limit)])
def report(y,p):
    tn,fp,fn,tp=map(int,confusion_matrix(y,p,labels=[0,1]).ravel())
    return dict(n=len(y),tp=tp,tn=tn,fp=fp,fn=fn,f1=round(2*tp/max(1,2*tp+fp+fn),4),fpr=round(fp/max(1,fp+tn),4))
def select(y,p,en):
    candidates=[]
    for threshold in [0.,.5,1.,1.5,2.,2.5,3.,4.]:
        q=report(y,(p>threshold)&en)
        candidates.append(((max(0,q['fpr']-.03),-q['f1'],q['fpr']),threshold))
    return min(candidates)[1]
def fit(x,y):
    model=LogisticRegression(C=.35,class_weight='balanced',max_iter=500,tol=1e-7,solver='lbfgs').fit(x,y)
    if model.n_iter_[0]>=500:raise RuntimeError
    return model
def calibrate(x,y,g,en):
    scores=np.zeros(len(y))
    for a,b in GroupKFold(4).split(x,y,g):
        if set(g[a])&set(g[b]):raise RuntimeError
        scores[b]=fit(x[a],y[a]).decision_function(x[b])
    return select(y,scores,en)
def main(src,out):
    raw=[];sets=[]
    for i,k in enumerate(['train','validation','test']):
        data=(src/f'vn-{k}.jsonl').read_bytes()
        if hashlib.sha256(data).hexdigest()!=SHA[i]:raise ValueError(k)
        rows=[json.loads(s)for s in data.splitlines()]
        if k=='train':raw=rows
        # Only matching keys from validation and test used for overlap exclusion. No labels or predictions.
        sets.extend((v['seed_id'],normalize(v['text'])) for v in rows)
    g=groups(sets,len(raw))
    chosen=[];seen=set();reasons=collections.Counter()
    for i,r in enumerate(raw):
        if g[i]<0:reasons['linked_to_other_partition']+=1;continue
        if r['label']!='benign' and r['risk_tier']!='high-risk':reasons['non_high_positive']+=1;continue
        if sets[i][1] in seen:reasons['duplicate']+=1;continue
        seen.add(sets[i][1]);chosen.append(i)
    g=g[chosen];y=np.array([int(raw[i]['label']!='benign') for i in chosen])
    vec,en=zip(*(featurize(sets[i][1])for i in chosen));x=np.stack(vec);en=np.array(en)
    oof=np.zeros(len(y),bool);folds=[];assign=np.full(len(y),-1)
    for j,(a,b) in enumerate(StratifiedGroupKFold(5,shuffle=True,random_state=42).split(x,y,g)):
        if set(g[a])&set(g[b]) or (assign[b]>=0).any():raise RuntimeError
        assert len(set(y[a]))==len(set(y[b]))==2
        theta=calibrate(x[a],y[a],g[a],en[a])
        lr=fit(x[a],y[a]);oof[b]=(lr.decision_function(x[b])>theta)&en[b]
        assign[b]=j
        folds.append(dict(theta=theta,train=report(y[a],(lr.decision_function(x[a])>theta)&en[a]),validation=report(y[b],oof[b])))
    assert min(assign)>=0
    lr=fit(x,y);theta=calibrate(x,y,g,en)
    out.mkdir(exist_ok=False)
    report12=dict(origin='Phạm Thế Minh / VNPhish, CC BY-NC 4.0, synthetic only; no commercial release.',revision='06412ab3d6104d70eca6a692526ca57ec113a3f3',sha=SHA,excluded=reasons,retained=len(y),groups=len(set(g)),theta=theta,folds=folds,oof=report(y,oof))
    (out/'intent-study.json').write_text(json.dumps(report12,indent=2,ensure_ascii=False),encoding='utf8')
    (out/'out_of_fold.csv').write_bytes(('source_index,component,fold,label,predicted\n'+''.join(f'{i},{g[j]},{assign[j]},{y[j]},{int(oof[j])}\n' for j,i in enumerate(chosen))).encode())
    rows=['UTH_INTENT12_NC',str(float(lr.intercept_[0]-theta))]+[f'{k}\t{v}\t{w}'for (k,v),w in zip(PATS.items(),lr.coef_[0])]
    (out/'intent12.txt').write_bytes(('\n'.join(rows)+'\n').encode())
    print(len(set(g)),len(y),theta,report12['oof'])
if __name__=='__main__':main(*map(Path,sys.argv[1:]))
