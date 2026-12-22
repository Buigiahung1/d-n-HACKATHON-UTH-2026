"""Research only. All writes go to a fresh folder, all learning is local CPU."""
import os
for name in ('OMP_NUM_THREADS','OPENBLAS_NUM_THREADS','MKL_NUM_THREADS'):os.environ[name]='1'
from inputs import *
from features import fields,feats,normalize
import numpy as np, sklearn,platform, argparse
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score
from train_eval import metrics
import fit as old
P=json.loads((ROOT/'protocol.json').read_text(encoding='utf8'))
def examples(cs,h,depth=4,complete=False):
    for c in cs:
        ts=c['turns']
        for j,t in enumerate(ts):
            if h and t['action']=='H':break
            past=tuple(q['text'] for q in ts[max(0,j+1-depth):j+1])
            future=ts[j+1:j+1+h]
            y=int(t['action']=='H') if not h else int(any(q['action']=='H' for q in future))
            if len(future)<h and (not y or complete):continue
            yield dict(id=c['id'],i=j+1,seq=past,target=y,topic=c['family'],fold=c['dev_fold'])
def X(rows):
    return np.stack([feats(r['seq']) for r in rows])
def ys(rows):return np.array([r['target'] for r in rows])
def train(rows,C):
    counts=collections.Counter(r['seq'] for r in rows)
    w=np.array([1/counts[r['seq']] for r in rows])
    y=ys(rows)
    # equal total weight per class computed using training samples only
    totals=np.bincount(y,weights=w,minlength=2)
    require(min(totals)>0,'single-class train')
    w=w*w.sum()/(2*totals[y])
    lr=LogisticRegression(C=C,solver='lbfgs',tol=1e-7,max_iter=500)
    lr.fit(X(rows),y,sample_weight=w)
    require(lr.n_iter_[0]<500,'convergence')
    return lr
def summary(rows,score,thr=0):
    y=ys(rows)
    pred=np.array(score)>thr
    m=metrics(y,pred)
    m['accuracy']=round((m['tn']+m['tp'])/len(y),4)
    if len(set(y))>1:m['ap']=round(float(average_precision_score(y,score)),4)
    return m
def inner(ori,ext,h,depth):
    options=[]
    for C in P['Cs']:
        res=[];hold=[]
        for f in sorted(set(c['dev_fold']for c in ori)):
            aa=[c for c in ori+ext if c['dev_fold']!=f]
            bb=[c for c in ori if c['dev_fold']==f]
            require(not {c['family'] for c in aa}&{c['family']for c in bb},'inner fold leakage')
            trainset=list(examples(aa,h,depth))
            val=list(examples(bb,h,depth))
            m=train(trainset,C)
            res.extend(m.decision_function(X(val)))
            hold.extend(val)
        for thr in P['thresholds']:
            v=summary(hold,res,thr)
            options.append(dict(C=C,threshold=thr,score=v))
    def key(x):
        m=x['score'];q=m['fpr'];f=m['f1'] or 0.
        return (max(0.,q-P['inner_fpr_targets'][h]),-f,q,x['C'],abs(x['threshold']))
    return min(options,key=key)
def score_rows(rr,ss,name,results):
    for r,z in zip(rr,ss):
        k=(r['id'],r['i'])
        d=results.setdefault(k,dict(id=r['id'],turn=r['i'],fold=r['fold'],family=r['topic'],H=r['target']))
        require(d['H']==r['target'] and name not in d,'duplicated predictions')
        d[name]=float(z)
def chat(rr,ss):
    allc=collections.defaultdict(list)
    for r,s in zip(rr,ss):allc[r['id']].append((r['target'],s>0))
    h=[v for v in allc.values() if any(a for a,b in v)]
    neg=[v for v in allc.values() if not any(a for a,b in v)]
    return dict(positive=len(h),with_hit=sum(any(a and b for a,b in v) for v in h),negative=len(neg),
                with_false_alert=sum(any(b for a,b in v) for v in neg),first_H_detected=sum(bool(next(b for a,b in v if a))for v in h))
def compare(ori,ext):
    allrep={};allrows={h:{}for h in range(3)}
    folds=[]
    for f in range(5):
        a=[c for c in ori if c['dev_fold']!=f]
        b=[c for c in ori if c['dev_fold']==f]
        e=[c for c in ext if c['dev_fold']!=f]
        require(not set(c['family'] for c in a+e)&set(c['family']for c in b),'outer leak')
        record=dict(fold=f,topics=sorted(set(c['family']for c in b)),original_train=len(a),supplement=len(e),validation=len(b),systems={})
        def add(name,h,r,s,**kw):
            key=name+'_'+str(h)
            record['systems'][key]=dict(val=summary(r,s),**kw)
            bag=allrep.setdefault(key,([],[]))
            bag[0].extend(r);bag[1].extend(s)
            score_rows(r,s,name,allrows[h])
        for name,aa,depth in [('old',a,4),('aug_char',a+e,4)]:
            for h in (0,):
                rr=list(examples(b,h))
                source=[row for c in aa for row in old.mkrows(c,h)]
                vals=[row for c in b for row in old.mkrows(c,h)]
                v,heads=old.model(aa,depth)
                head=heads[h]
                ss=head.decision_function(old.vector(v,vals,depth))
                tt=head.decision_function(old.vector(v,source,depth))
                missing=v.transform([x[0]for x,_,_ in vals]).getnnz(axis=1)==0
                ss[missing]=0
                add(name,h,rr,ss,train=summary(list(examples(aa,h)),tt),vocabulary=len(v.vocabulary_),empty=int(sum(missing)))
        for name,ex,depth,hs in [('behavior_only',[],4,[0]),('one_turn',e,1,[0]),('context',e,4,[0,1,2])]:
            for h in hs:
                best=inner(a,ex,h,depth)
                rr=list(examples(b,h,depth));rt=list(examples(a+ex,h,depth))
                lr=train(rt,best['C'])
                ss=lr.decision_function(X(rr))
                ts=lr.decision_function(X(rt))
                add(name,h,rr,ss-best['threshold'],train=summary(rt,ts,best['threshold']),inner=best)
                if name=='context' and not h:
                    add('context_zero',0,rr,ss)
        folds.append(record)
        print('Completed fold',f,flush=True)
    pooled={k:dict(turns=summary(r,s),**({'chats':chat(r,s)}if k.endswith('_0') else {}))for k,(r,s) in allrep.items()}
    for h in range(3):
        require(len(allrows[h])==len(list(examples(ori,h))),'missing original row')
    for h in (1,2):
        r=list(examples(ori,h,complete=True))
        pooled['context_complete_'+str(h)]=dict(turns=summary(r,[allrows[h][(x['id'],x['i'])]['context'] for x in r]))
    return dict(folds=folds,pooled=pooled),allrows
def jsonsave(f,d):f.write_text(json.dumps(d,ensure_ascii=False,indent=2,allow_nan=False),encoding='utf8')
def main(out):
    a,b=data()
    qa=audit(a+b)
    require(len(a)==90 and len(b)==100,'data size')
    out.mkdir(exist_ok=False,parents=True)
    report,log=compare(a,b)
    report.update(dataset=qa,raw=audit(a),extra=audit(b),scope='SYNTHETIC_AI_ONLY',versions=dict(python=platform.python_version(),numpy=np.__version__,sklearn=sklearn.__version__),hashes={p:sha(ROOT/p) for p in ('baseline/review.csv','baseline/cards.json','data/extra.psv','features.py','protocol.json','data/signals.txt','run.py','inputs.py')})
    old0=report['pooled']['old_0']['turns']
    require([old0[k]for k in ('tp','fp','fn','tn')]==[7,7,37,210],'baseline mismatch')
    jsonsave(out/'metrics.json',report)
    for h,turns in log.items():
        with (out/f'oof_{h}.csv').open('w',encoding='utf8',newline='') as f:
            w=csv.DictWriter(f,fieldnames=list(next(iter(turns.values()))))
            w.writeheader();w.writerows(turns.values())
    heads=[]
    for h in range(3):
        best=inner(a,b,h,4)
        m=train(list(examples(a+b,h)),best['C'])
        heads.append(dict(h=h,intercept=float(m.intercept_[0]),coef=m.coef_[0].tolist(),**best))
    jsonsave(out/'weights.json',dict(scope='SYNTHETIC_AI_ONLY',enabled_for_alerts=False,features=fields,signals=sha(ROOT/'data/signals.txt'),heads=heads))
    for k,r in report['pooled'].items():print(k,r)
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--out',type=Path,required=True)
    main(parser.parse_args().out)
