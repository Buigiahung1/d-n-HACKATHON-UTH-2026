from pathlib import Path
import os,sys,hashlib,json,collections,itertools,csv
ROOT=Path(__file__).resolve().parent
sys.path.insert(0,str(ROOT/'baseline'))
from train_ai_review import load
from train_eval import mask_key,require
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def parts(chat):
    lines=[mask_key(t['text']) for t in chat['turns']]
    return set(lines+[' '.join(lines[:n]) for n in range(1,len(lines)+1)])
def grams(x):return set(x[i:i+3] for i in range(len(x)-2))
def audit(chats):
    shared={};split={};finger={};prefix={};seen=set(); pairs=0; max_j=0
    for c in chats:
        f=c['dev_fold']
        require(c['id'] not in seen,'Duplicate id')
        seen.add(c['id'])
        for key in [c['family'],c['seed']]+c['source']:
            require(split.setdefault(key,f)==f,'source/family/seed across folds')
        seq=[]
        for t in c['turns']:
            seq.append(mask_key(t['text']))
            require(prefix.setdefault(tuple(seq),t['action'])==t['action'],'conflicting prefix '+c['id'])
        for s in parts(c):
            require(shared.setdefault(s,f)==f,'exact overlap '+c['id'])
            if s not in finger: finger[s]=(grams(s),f,c['id'])
    for (x,a,i),(y,b,j) in itertools.combinations(finger.values(),2):
        if a==b:continue
        pairs+=1
        if min(len(x),len(y))<max_j*max(len(x),len(y)):continue
        jac=len(x&y)/max(1,len(x|y));max_j=max(jac,max_j)
        if jac>=.80:raise ValueError('near overlap '+i+' '+j+' '+str(jac))
    return dict(chats=len(chats),turns=sum(len(c['turns']) for c in chats),unique_prefixes=len(prefix),cross_fold_pairs_checked=pairs,max_trigram_jaccard=max_j,counts=collections.Counter(t['action'] for c in chats for t in c['turns']))
def parse(fname,groups=None):
    out=[];stem=fname.stem
    for n,row in enumerate(fname.read_text(encoding='utf-8').splitlines(),1):
        if not row or row.startswith('#'):continue
        family,labs,*texts=row.split('|')
        require(len(labs)==len(texts)>0 and set(labs)<=set('ULRH'),'invalid labels')
        idx=stem+'-'+str(n)
        out.append(dict(id=idx,origin='AI_SYNTHETIC_AI_REVIEWED',dev_fold=groups[family] if groups else 5,
             family=family,source=['AI-'+family],seed=idx,turns=[dict(text=t,action=l)for l,t in zip(labs,texts)]))
    return out
def data():
    path=ROOT/'baseline/review.csv'
    require(sha(path)=='0ffb41e976ec6fff757d1a94aee1bd37d8b7477f02b72e26bd3aa32c2ac3ec8e','wrong review file')
    a,_=load(path)
    b=parse(ROOT/'data/extra.psv',{c['family']:c['dev_fold'] for c in a})
    return a,b
if __name__=='__main__':
    a,b=data()
    print(audit(a+b))
