"""Prospective, opt-in real-Zalo evaluation only. No fitting, raw text export, or live account access."""
import argparse,csv,json,hashlib,collections,datetime,zipfile,time,io
from pathlib import Path
from service import Engine,BASE
from text_models import normalize,grams5
from phobert_train import ProjectSource
LABELS={'normal','spam_advertisement','scam_pattern','insufficient_evidence'}
REVIEW={'REFUSE_SENSITIVE_REQUEST','VERIFY_PAYMENT','VERIFY_LINK_RISK','VERIFY_LINK','VERIFY_MESSAGE','REVIEW_SMS_SIGNAL'}

def audit_against_training(rows,root,archive):
    from source_data import load
    from sklearn.feature_extraction.text import CountVectorizer
    import numpy as np
    old=[]
    for kind,base in [('sms','model/data/processed'),('scenario','model/data/external/vnphish/raw/data')]:
        z=zipfile.ZipFile(archive) if archive else ProjectSource(root,kind)
        try:a,b,_=load(z,base,kind);old.extend(r[0] for r in a+b)
        finally:
            if archive:z.close()
    x=CountVectorizer(analyzer=grams5,binary=True,dtype=np.int32).fit_transform(old+[r['text'] for r in rows]);sz=np.asarray(x.getnnz(axis=1));c=(x[:len(old)]@x[len(old):].T).tocoo();groups=set()
    for i,j,n in zip(c.row,c.col,c.data):
        if n/max(1,sz[i]+sz[len(old)+j]-n)>=.8:groups.add(rows[j]['group_id'])
    return groups

def evaluate(rows,engine):
    from sklearn.metrics import cohen_kappa_score
    import numpy as np
    aa=[r['reviewer_a_label'] for r in rows];bb=[r['reviewer_b_label'] for r in rows];agree=sum(a==b for a,b in zip(aa,bb));counts=collections.Counter();grp=collections.defaultdict(lambda:[0,0,0,0]);kinds=collections.defaultdict(collections.Counter);errors=0
    for r in rows:
        lab=r['reviewer_a_label']
        if lab!=r['reviewer_b_label']:counts['disagreement_excluded']+=1;continue
        try:action=engine.analyze(r['text'])['action']
        except Exception:errors+=1;action='ANALYSIS_ERROR'
        kinds[lab][action]+=1
        if lab not in ('scam_pattern','normal'):continue
        # Failures count as missed positives / non-success on normals, not automatically safe.
        pred=action in REVIEW;g=grp[r['group_id']]
        if lab=='scam_pattern':idx=3 if pred else 2
        else:idx=1 if pred or action=='ANALYSIS_ERROR' else 0
        g[idx]+=1
    def metric(a):
        tn,fp,fn,tp=map(int,a);return {'tn':tn,'fp':fp,'fn':fn,'tp':tp,'recall':tp/(tp+fn) if tp+fn else None,'precision':tp/(tp+fp) if tp+fp else None,'fpr':fp/(fp+tn) if fp+tn else None,'f1':2*tp/(2*tp+fp+fn) if 2*tp+fp+fn else None}
    a=np.array(list(grp.values()),dtype=int).reshape(-1,4);m=metric(a.sum(0));rng=np.random.default_rng(42);samples=[]
    if len(a)>=2:
        for _ in range(1000):
            v=metric(a[rng.integers(len(a),size=len(a))].sum(0));
            if v['recall'] is not None and v['fpr'] is not None:samples.append([v['recall'],v['fpr']])
    ci={k:np.quantile(np.array(samples)[:,i],[.025,.975]).tolist() for i,k in enumerate(['recall','fpr'])} if samples else None
    kap=cohen_kappa_score(aa,bb,labels=sorted(LABELS));return {'n':len(rows),'agreement':agree/len(rows),'cohen_kappa':float(kap) if np.isfinite(kap) else None,'excluded_disagreement':counts['disagreement_excluded'],'groups':len(grp),'risk_review_vs_normal':m,'group_bootstrap_95_ci':ci,'action_by_label':{k:dict(v) for k,v in kinds.items()},'analysis_errors':errors,'scope':'User-asserted consented real Zalo corpus; agreed scam_pattern vs normal review signal, not verified criminal fraud. Spam and insufficient evidence separate. Not end-to-end SDK delivery. No claim of representativeness.'}

def main():
    p=argparse.ArgumentParser();p.add_argument('--csv',required=True);p.add_argument('--root',default='.');p.add_argument('--archive');p.add_argument('--phobert-run');p.add_argument('--phobert-assets');a=p.parse_args();path=Path(a.csv);raw=path.read_bytes();rows=list(csv.DictReader(io.StringIO(raw.decode('utf-8-sig'))));seen=set();ids=set()
    if not rows:raise SystemExit('No reviewed real Zalo data supplied')
    for r in rows:
        if r['source']!='real_zalo' or r['consent'].lower()!='yes' or not r['group_id'] or not r['sample_id'] or not r['text'].strip() or len(r['text'])>8000:raise ValueError('Invalid consent/source/group/text')
        if r['reviewer_a_label'] not in LABELS or r['reviewer_b_label'] not in LABELS:raise ValueError('Missing or invalid independent labels')
        dt=datetime.datetime.fromisoformat(r['collected_at'].replace('Z','+00:00'))
        if dt.tzinfo is None:raise ValueError('Timestamp must have time zone')
        k=normalize(r['text'])
        if r['sample_id'] in ids or k in seen:raise ValueError('Duplicate evaluation sample')
        ids.add(r['sample_id']);seen.add(k)
    groups=audit_against_training(rows,a.root,a.archive);clean=[r for r in rows if r['group_id'] not in groups]
    if not clean:raise SystemExit('All rows excluded by cross-source similarity audit')
    eligible=collections.Counter(r['reviewer_a_label'] for r in clean if r['reviewer_a_label']==r['reviewer_b_label'])
    if eligible['normal']<10 or eligible['scam_pattern']<10:raise SystemExit('Need at least 10 agreed normal and 10 agreed scam-pattern rows after audit; larger prospective sample recommended')
    sem=None
    if a.phobert_run or a.phobert_assets:
        if not (a.phobert_run and a.phobert_assets):raise ValueError('Require both PhoBERT paths')
        from phobert_inference import PhoBERT
        sem=PhoBERT(a.phobert_assets,a.phobert_run)
    e=Engine(phobert=sem);result=evaluate(clean,e);result.update({'dataset_sha256':hashlib.sha256(raw).hexdigest(),'model_manifest_sha256':hashlib.sha256((BASE/'models/bundle_manifest.json').read_bytes()).hexdigest(),'near_duplicate_groups_excluded':len(groups),'excluded_rows':len(rows)-len(clean),'phobert_enabled':bool(sem),'training_performed':False});out=BASE/'local_evidence';out.mkdir(exist_ok=True);f=out/f'zalo-evaluation-{int(time.time())}.json';f.write_text(json.dumps(result,indent=2),encoding='utf8');print(json.dumps(result,indent=2));print('Aggregate only:',f)
if __name__=='__main__':main()
