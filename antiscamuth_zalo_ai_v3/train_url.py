"""Fixed PhishVN core protocol. Official test scored only after selection freeze."""
import argparse,collections,csv,gzip,hashlib,io,json,platform,zipfile
from pathlib import Path
import numpy as np,sklearn
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.metrics import average_precision_score,roc_auc_score,confusion_matrix,f1_score
from sklearn.utils.class_weight import compute_sample_weight
from url_model import parse_url,representation,features,grams,PSL,URLModel,BASE

def sha(x):return hashlib.sha256(x).hexdigest()
def dump(p,d):p.write_text(json.dumps(d,ensure_ascii=False,indent=2),encoding='utf-8')
def rows(b):return list(csv.DictReader(io.StringIO(b.decode('utf-8-sig'))))
def stats(y,p,t):
    pred=p>=t;tn,fp,fn,tp=map(int,confusion_matrix(y,pred,labels=[0,1]).ravel());return dict(n=len(y),tn=tn,fp=fp,fn=fn,tp=tp,accuracy=(tp+tn)/len(y),precision=tp/max(1,tp+fp),recall=tp/max(1,tp+fn),fpr=fp/max(1,fp+tn),f1=2*tp/max(1,2*tp+fp+fn),macro_f1=float(f1_score(y,pred,average='macro',zero_division=0)),pr_auc=float(average_precision_score(y,p)),roc_auc=float(roc_auc_score(y,p)))
def choose(y,p):
    cand=[]
    for t in np.r_[np.arange(.01,1,.01),1.0]:
        tn,fp,fn,tp=confusion_matrix(y,p>=t,labels=[0,1]).ravel();rec=tp/max(1,tp+fn);prec=tp/max(1,tp+fp);f1=2*tp/max(1,2*tp+fn+fp)
        if fp/max(1,fp+tn)<=.05:cand.append((rec>=.95,f1 if rec>=.95 else rec,prec,t))
    return float(max(cand)[-1])
def ci(y,p,t,g):
    u,idx=np.unique(g,return_inverse=True);rng=np.random.default_rng(42);a=np.zeros((len(u),4));vals=[]
    for i,(v,w) in enumerate(zip(y,p>=t)):a[idx[i],int(v)*2+int(w)]+=1
    for _ in range(500):
        tn,fp,fn,tp=a[rng.integers(len(u),size=len(u))].sum(0)
        if tp+fn and tn+fp:vals.append([tp/(tp+fn),tp/max(1,tp+fp),2*tp/max(1,2*tp+fp+fn)])
    return {k:np.quantile(np.array(vals)[:,i],[.025,.975]).tolist() for i,k in enumerate(['recall','precision','f1'])}
def main():
    ap=argparse.ArgumentParser();ap.add_argument('archive');ap.add_argument('--output',required=True);a=ap.parse_args();out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
    if (out/'url_models.json.gz').exists():raise SystemExit('Choose new output folder')
    raw=Path(a.archive).read_bytes();z=zipfile.ZipFile(io.BytesIO(raw));names=[n for n in z.namelist() if n.endswith('PhishVN_v3.1.1_open.zip')];q=zipfile.ZipFile(io.BytesIO(z.read(names[0]))) if names else z
    manifest={l.split()[1]:l.split()[0] for l in q.read('MANIFEST.txt').decode().splitlines() if len(l.split())>=2 and len(l.split()[0])==64}
    def verify(n):
        b=q.read(n)
        if sha(b)!=manifest[n]:raise ValueError('hash mismatch '+n)
        return b
    dup={r['drop_id'] for r in rows(verify('data/url_duplicates.csv'))};psl=PSL();splits={};audit={};groups=collections.defaultdict(set);keys=collections.defaultdict(set)
    for s in ['train','val','test']:
        c=collections.Counter();clean=[]
        for r in rows(verify(f'data/splits/url_{s}.csv')):
            c['input']+=1
            if r['split']!=s:raise ValueError('split mismatch')
            if r['tier'] not in ('gold','silver'):c['excluded_bronze']+=1;continue
            if r['channel']!='url':c['excluded_non_url']+=1;continue
            if r['id'] in dup:c['author_duplicates']+=1;continue
            if r['label'] not in ('phishing','benign'):raise ValueError('unknown label')
            try:p,h=parse_url(r['url']);g=psl.group(h);k=representation(r['url'])
            except (ValueError,UnicodeError):c['invalid']+=1;continue
            clean.append((r,g,k));groups[g].add(s);keys[k].add(s)
        splits[s]=clean;audit[s]=dict(c)
    overlap={g for g,v in groups.items() if len(v)>1};overkey={k for k,v in keys.items() if len(v)>1}
    for s,rr in splits.items():
        seen=collections.defaultdict(list)
        for r,g,k in rr:
            if g not in overlap and k not in overkey:seen[k].append((r,g,k))
        clean=[];conf=0
        for k,l in seen.items():
            if len({r[0]['label'] for r in l})!=1:conf+=len(l);continue
            clean.append(sorted(l,key=lambda t:t[0]['id'])[0])
        audit[s].update(crossing_rows_removed=len(rr)-sum(map(len,seen.values())),conflicting_rows_removed=conf,extra_duplicate_rows_removed=sum(map(len,seen.values()))-conf-len(clean),retained=len(clean),groups=len({x[1] for x in clean}));splits[s]=clean
    assert all(not ({r[1] for r in splits[s]}&{r[1] for r in splits[t]}) for s,t in [('train','val'),('train','test'),('val','test')])
    train=splits['train'];y=np.array([int(r[0]['label']=='phishing') for r in train]);g=np.array([r[1] for r in train]);urls=[r[0]['url'] for r in train];tr,dv=next(StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42).split(np.zeros(len(y)),y,g));assert not set(g[tr])&set(g[dv])
    print('URL audit',audit,'crossing groups',len(overlap),'fit/dev',len(tr),len(dv),flush=True)
    X=np.array([features(u) for u in urls]);sc=StandardScaler().fit(X[tr]);lr=LogisticRegression(C=1,class_weight='balanced',max_iter=500,random_state=42).fit(sc.transform(X[tr]),y[tr]);gb=HistGradientBoostingClassifier(max_iter=120,max_leaf_nodes=15,min_samples_leaf=25,l2_regularization=2,learning_rate=.075,early_stopping=False,random_state=42).fit(X[tr],y[tr],sample_weight=compute_sample_weight('balanced',y[tr]));vec=TfidfVectorizer(analyzer=grams,min_df=3,max_features=45000,sublinear_tf=True);cl=LogisticRegression(C=2,class_weight='balanced',max_iter=400,random_state=42).fit(vec.fit_transform([urls[i] for i in tr]),y[tr])
    def predict(ix):
        a=lr.predict_proba(sc.transform(X[ix]))[:,1];b=gb.predict_proba(X[ix])[:,1];c=cl.predict_proba(vec.transform([urls[i] for i in ix]))[:,1];return {'lexical_lr':a,'hist_gb':b,'char_lr':c,'mean_ensemble':(a+b+c)/3}
    pp=predict(dv);ths={k:choose(y[dv],v) for k,v in pp.items()};scores={k:stats(y[dv],v,ths[k]) for k,v in pp.items()};best=max(scores,key=lambda k:(scores[k]['recall']>=.95,scores[k]['f1'] if scores[k]['recall']>=.95 else scores[k]['recall'],scores[k]['precision']));high=ths[best];low=max([float(t) for t in np.arange(.01,high+.00001,.01) if (pp[best][y[dv]==1]>=t).mean()>=.95] or [.01]);low=min(low,high)
    d={'feature_version':'lexical-v2','selected':best,'high_threshold':high,'review_threshold':low,'lr':{'mean':sc.mean_.tolist(),'scale':sc.scale_.tolist(),'coef':lr.coef_[0].tolist(),'intercept':float(lr.intercept_[0])},'gb':{'baseline':float(gb._baseline_prediction.ravel()[0]),'trees':[[[int(n['is_leaf']),int(n['feature_idx']),float(n['num_threshold']),int(n['left']),int(n['right']),float(n['value'])] for n in it[0].nodes] for it in gb._predictors]},'char':{'intercept':float(cl.intercept_[0]),'weights':{t:[float(vec.idf_[i]),float(cl.coef_[0,i])] for t,i in vec.vocabulary_.items()}}};path=out/'url_models.json.gz'
    with gzip.open(path,'wt',encoding='utf-8') as f:json.dump(d,f,separators=(',',':'))
    frozen={'model_sha256':sha(path.read_bytes()),'selected':best,'threshold':high,'review_threshold':low,'fit_ids_sha256':sha('\n'.join(train[i][0]['id'] for i in tr).encode()),'dev_ids_sha256':sha('\n'.join(train[i][0]['id'] for i in dv).encode()),'development_candidates':scores,'fit_rows':len(tr),'dev_rows':len(dv),'fit_groups':len(set(g[tr])),'dev_groups':len(set(g[dv])),'fit_metrics':{k:stats(y[tr],v,ths[k]) for k,v in predict(tr).items()},'protocol':'Fixed candidates; threshold dev FPR <=5%; maximize recall when recall>=95% infeasible, otherwise F1; select on internal dev only.'};dump(out/'url_frozen_policy.json',frozen);print('URL FROZEN',best,high,low,scores[best],flush=True)
    local=URLModel(path);sample=[local.scores(urls[i]) for i in dv];delta={k:float(np.max(np.abs(np.array([v[k] for v in sample])-pp[k]))) for k in pp};assert max(delta.values())<1e-8,delta
    result={}
    for s in ['val','test']:
        rr=splits[s];yy=np.array([int(r[0]['label']=='phishing') for r in rr]);gg=np.array([r[1] for r in rr]);pr=np.array([local.score(r[0]['url']) for r in rr]);result[s]={'high_signal':stats(yy,pr,high),'review_or_high':stats(yy,pr,low),'group_bootstrap_95_ci':ci(yy,pr,high,gg),'sources':dict(collections.Counter(r[0]['source'] for r in rr)),'negative_date_missing':sum(r[0]['label']=='benign' and not r[0]['collected_at'] for r in rr)};print(s,result[s]['high_signal'],flush=True)
    dump(out/'url_training_report.json',{'scope':'Filtered PhishVN official splits; not live URLs, malware, or fully temporal negatives. Test scored after freeze. Structural audit used official splits before fitting. No test-based selection.','source_sha256':sha(raw),'source_manifest':manifest,'psl_sha256':sha((BASE/'public_suffix_list.dat').read_bytes()),'audit':audit,'cross_split_groups_removed':len(overlap),'cross_split_keys_removed':len(overkey),'frozen_policy':frozen,'parity_max_abs_error':delta,'official_evaluation':result,'environment':{'python':platform.python_version(),'numpy':np.__version__,'sklearn':sklearn.__version__},'model_sha256':frozen['model_sha256']})
if __name__=='__main__':main()
