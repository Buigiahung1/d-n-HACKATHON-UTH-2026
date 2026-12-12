"""Supplementary URL experiment. Original train/dev split, no official test opened."""
import argparse,collections,io,json,gzip,zipfile,platform
from pathlib import Path
import numpy as np
from scipy.sparse import hstack,csr_matrix
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import StandardScaler
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedGroupKFold
from train_url import rows,sha,stats,ci,dump
from url_model import BASE,PSL,parse_url,representation,features,grams,URLModel
from url_v3 import URLSupplement,structural_grams

def read_train(archive):
    z=zipfile.ZipFile(archive);ns=[n for n in z.namelist() if n.endswith('PhishVN_v3.1.1_open.zip')];q=zipfile.ZipFile(io.BytesIO(z.read(ns[0]))) if ns else z
    man={l.split()[1]:l.split()[0] for l in q.read('MANIFEST.txt').decode().splitlines() if len(l.split())>=2 and len(l.split()[0])==64}
    def read(n):
        b=q.read(n)
        if sha(b)!=man[n]:raise ValueError('Source hash mismatch: '+n)
        return rows(b)
    dup={r['drop_id'] for r in read('data/url_duplicates.csv')};psl=PSL()
    def cleaned(split):
        if split not in ('train','val'):raise ValueError('Test locked')
        out=collections.defaultdict(list)
        for r in read(f'data/splits/url_{split}.csv'):
            if r['split']!=split or r['tier'] not in ('gold','silver') or r['channel']!='url' or r['id'] in dup:continue
            if r['label'] not in ('benign','phishing'):raise ValueError('Unknown label')
            try:_,h=parse_url(r['url']);g=psl.group(h);k=representation(r['url'])
            except (ValueError,UnicodeError):continue
            out[k].append((r,g,k))
        return [sorted(l,key=lambda t:t[0]['id'])[0] for l in out.values() if len({r[0]['label'] for r in l})==1]
    return cleaned,man

def threshold(y,p,cap):
    order=np.argsort(-p);a=y[order];v=p[order];tp=np.cumsum(a);fp=np.cumsum(1-a);ends=np.r_[np.where(v[1:]!=v[:-1])[0],len(v)-1];best=None
    for i in ends:
        if fp[i]/sum(y==0)>cap:continue
        key=(tp[i]/sum(y==1),tp[i]/(i+1),float(v[i]))
        if best is None or key>best:best=key
    return best[-1] if best else float(np.nextafter(1.,2.))

def main():
    p=argparse.ArgumentParser();p.add_argument('archive');p.add_argument('--output',required=True);a=p.parse_args();out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
    if (out/'url_v3.json.gz').exists():raise SystemExit('Choose a new output folder')
    clean,man=read_train(a.archive);tr=clean('train');u=[r[0]['url'] for r in tr];y=np.array([int(r[0]['label']=='phishing') for r in tr]);g=np.array([r[1] for r in tr]);fit,dev=next(StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42).split(np.zeros(len(y)),y,g))
    ref=json.loads((BASE/'models/url_frozen_policy.json').read_text());split_hash=lambda ix:sha('\n'.join(tr[i][0]['id'] for i in ix).encode())
    if split_hash(fit)!=ref['fit_ids_sha256'] or split_hash(dev)!=ref['dev_ids_sha256']:raise ValueError('Original split hash mismatch; comparison blocked')
    assert not set(g[fit])&set(g[dev]);old=URLModel(BASE/'models/url_models.json.gz');oldp=np.array([old.score(u[i]) for i in dev]);print('URL V3 fit/dev',len(fit),len(dev),flush=True)
    A=np.array([features(t) for t in u]);sc=StandardScaler().fit(A[fit]);S=np.clip(sc.transform(A),-8,8)
    vs=[TfidfVectorizer(analyzer=grams,min_df=3,max_features=45000,sublinear_tf=True),TfidfVectorizer(analyzer=structural_grams,min_df=3,max_features=22000,sublinear_tf=True)];xs=[]
    for v in vs:v.fit([u[i] for i in fit]);xs.append(v.transform(u))
    candidates=[];combined=hstack([xs[0],xs[1],csr_matrix(S*.15)],format='csr')
    for mode,c in [('char',2),('char',8),('combined',.5),('combined',2),('combined',8)]:
        X=xs[0] if mode=='char' else combined;m=LogisticRegression(C=c,class_weight='balanced',max_iter=500,random_state=42).fit(X[fit],y[fit]);pd=m.predict_proba(X[dev])[:,1];t=threshold(y[dev],pd,.05);r=threshold(y[dev],pd,.10);met=stats(y[dev],pd,t);mr=stats(y[dev],pd,r);print(mode,c,'high',met['recall'],met['fpr'],'review',mr['recall'],mr['fpr'],flush=True);candidates.append((mode,c,m,X,pd,t,r,met,mr))
    mode,c,m,X,pd,high,low,md,mr=max(candidates,key=lambda a:(a[7]['recall'],a[8]['recall'],a[7]['precision'],-a[1]));weights=[];offset=0
    for v in (vs if mode=='combined' else vs[:1]):
        weights.append({k:[float(v.idf_[i]),float(m.coef_[0,offset+i])] for k,i in v.vocabulary_.items()});offset+=len(v.vocabulary_)
    d={'version':'url-supplement-v3','mode':mode,'C':c,'intercept':float(m.intercept_[0]),'weights':weights,'lex':{'mean':sc.mean_.tolist(),'scale':sc.scale_.tolist(),'weights':m.coef_[0,offset:].tolist(),'multiplier':.15},'high_threshold':high,'review_threshold':low};path=out/'url_v3.json.gz'
    with gzip.open(path,'wt',encoding='utf8') as f:json.dump(d,f,separators=(',',':'))
    portable=URLSupplement(path);p2=np.array([portable.score(u[i]) for i in dev]);delta=float(np.max(np.abs(pd-p2)));assert delta<1e-8,delta
    report={'scope':'Previously used development and validation; exploratory only. Official test not opened or scored.','source_train_sha256':man['data/splits/url_train.csv'],'fit_ids_sha256':split_hash(fit),'dev_ids_sha256':split_hash(dev),'fit_n':len(fit),'dev_n':len(dev),'group_overlap':0,'selected':{'mode':mode,'C':c,'high_threshold':high,'review_threshold':low},'candidate_dev':[{'mode':a[0],'C':a[1],'high':a[7],'review':a[8]} for a in candidates],'baseline_dev':{'high':stats(y[dev],oldp,old.d['high_threshold']),'review':stats(y[dev],oldp,old.d['review_threshold']),'matched_cap_10pct_review':stats(y[dev],oldp,threshold(y[dev],oldp,.10))},'new_dev':{'high':md,'review':mr,'high_ci':ci(y[dev],pd,high,g[dev])},'new_fit':stats(y[fit],m.predict_proba(X[fit])[:,1],high),'parity_max_abs_error':delta,'model_sha256':sha(path.read_bytes()),'official_test_opened':False,'runtime':{'python':platform.python_version(),'numpy':np.__version__}}
    dump(out/'url_v3_frozen.json',report)
    val=clean('val');assert not set(g)&{r[1] for r in val};vv=[r[0]['url'] for r in val];yy=np.array([int(r[0]['label']=='phishing') for r in val]);gg=np.array([r[1] for r in val]);pp=np.array([portable.score(t) for t in vv]);op=np.array([old.score(t) for t in vv]);report['known_validation']={'baseline_high':stats(yy,op,old.d['high_threshold']),'baseline_review':stats(yy,op,old.d['review_threshold']),'new_high':stats(yy,pp,high),'new_review':stats(yy,pp,low),'new_high_ci':ci(yy,pp,high,gg)};dump(out/'url_v3_report.json',report);print('URL V3 frozen and evaluated',json.dumps(report['known_validation']),flush=True)
if __name__=='__main__':main()
