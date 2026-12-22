"""Local chronological audit. No automatic deployment, no saved text or identifiers."""
import sys,os,re,json,argparse,hashlib
from datetime import datetime,timezone,timedelta
from collections import defaultdict
from pathlib import Path
from run import train,ys,X,summary,require,mask_key
from train_eval import utc,validate
def clusters(rows):
    """Connected components of source keys, equal texts, or >=0.8 Jaccard trigrams.
    Length and globally ordered prefix filters only prune impossible matches."""
    parent=list(range(len(rows)))
    def find(i):
        while parent[i]!=i:
            parent[i]=parent[parent[i]];i=parent[i]
        return i
    def join(a,b):
        a,b=find(a),find(b)
        if a!=b:parent[max(a,b)]=min(a,b)
    index={}; seen={}; candidates=defaultdict(list)
    for i,c in enumerate(rows):
        for k in ('contributor','incident','campaign','seed','source_group','thread'):
            join(i,index.setdefault((k,c[k]),i))
        seq=[mask_key(t['text']) for t in c['turns']]
        # Compare each turn and each visible window, never use this grouping as a feature.
        for s in sorted(set(seq+[' '.join(seq[max(0,j-3):j+1]) for j in range(len(seq))]+[' '.join(seq)])):
            if not s:raise ValueError('No usable normalized text')
            if s in seen:
                join(i,seen[s]);continue
            seen[s]=i
            if len(s)<12:continue
            g=frozenset(s[j:j+3]for j in range(len(s)-2))
            pref=sorted(g)[:len(g)-(4*len(g)+4)//5+1]
            checked=set()
            for key in pref:
                for other,h in candidates[key]:
                    if h in checked or find(i)==find(other):continue
                    checked.add(h)
                    if 5*min(len(g),len(h))<4*max(len(g),len(h)):continue
                    v=len(g&h)
                    if 5*v>=4*(len(g)+len(h)-v):join(i,other)
                candidates[key].append((i,g))
    return [find(i) for i in range(len(rows))]
def windows(rows,dates):
    cuts=[utc(d) for d in dates]
    require(len(cuts)>=3 and all(a<b for a,b in zip(cuts,cuts[1:])),'Invalid cutoffs')
    gs=clusters(rows);blocks=defaultdict(list)
    for i,g in enumerate(gs):blocks[g].append(i)
    used=set()
    for j,(start,stop) in enumerate(zip(cuts,cuts[1:])):
        a=[];b=[]
        for g,inds in blocks.items():
            born=min(utc(rows[i]['turns'][0]['at']) for i in inds)
            known=max(utc(rows[i]['available_at']) for i in inds)
            end=max(utc(rows[i]['turns'][-1]['at']) for i in inds)
            if max(known,end)<start-timedelta(minutes=5):a.extend(inds)
            elif born>=start and end<stop and known<stop:
                require(g not in used,'Repeated validation group')
                used.add(g);b.extend(inds)
        require(not ({gs[i]for i in a}&{gs[i]for i in b}),'Group crossing')
        yield j==len(cuts)-2,a,b
def prefixes(chats):
    for c in chats:
        prior=[]
        for t in c['turns']:
            now=utc(t['at'])
            prior=[(d,x)for d,x in prior if (now-d).total_seconds()<120][-3:]
            if not t['routable']:prior=[]
            seq=tuple(x for d,x in prior)+(t['text'],)
            yield dict(seq=seq,target=int(t['action']=='H'))
            if t['routable']:prior.append((now,t['text']))
            if t.get('withdrawn') is True:prior=[]
def evaluate(rows,dates):
    # Fixed training schedule. No tuning or user metadata as model input.
    result=[]
    for i,(final,ix,jx) in enumerate(windows(rows,dates)):
        a=list(prefixes(rows[j] for j in ix));b=list(prefixes(rows[j] for j in jx))
        require(len(set(ys(a)))==2 and len(set(ys(b)))==2,'Both classes required in every time block')
        m=train(a,.15)
        score=lambda e:summary(e,m.decision_function(X(e)),0.5)
        result.append(dict(stage='test' if final else 'validation',start=dates[i],end=dates[i+1],
            train_chats=len(ix),held_chats=len(jx),excluded=len(rows)-len(ix)-len(jx),
            train=score(a),held=score(b)))
    return result
def main(src,dates,out):
    rows=[json.loads(line) for line in src.read_text(encoding='utf8').splitlines() if line.strip()]
    validate(rows,True)
    for c in rows:
        require(c['kind']!='UNKNOWN' and c.get('source_ref','').strip() and c.get('consent_ref','').strip(),'Confirmed source, consent and outcome required')
        for t in c['turns']:
            require(type(t.get('routable')) is bool and type(t.get('withdrawn')) is bool and 0<len(t['text'])<=4096,'Specify route and withdrawal status')
            require(t.get('label_scope')=='visible_prefix','Labels must be assigned to the visible prefix only')
    require(utc(dates[-1])<=datetime.now(timezone.utc),'Study window not yet complete')
    result=evaluate(rows,dates)
    with out.open('x',encoding='utf8')as f:
        json.dump(dict(sha256=hashlib.sha256(src.read_bytes()).hexdigest(),C=.15,threshold=.5,
          scope='Research only, per-turn visible-prefix classification. No model activation.',folds=result),f,indent=2)
if __name__=='__main__':
    q=argparse.ArgumentParser()
    q.add_argument('input',type=Path);q.add_argument('report',type=Path);q.add_argument('dates',nargs='+')
    args=q.parse_args()
    try:main(args.input,args.dates,args.report)
    except (ValueError,TypeError,KeyError,IndexError,AttributeError):sys.exit('Blocked. Check metadata, consent, timestamps, group overlap and class counts. No raw text printed.')
