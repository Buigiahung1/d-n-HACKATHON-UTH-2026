"""Retrain SMS and VNPhish separately. Original V1 SMS test stays closed."""
import argparse,collections,gzip,hashlib,json,platform,random,zipfile,io,copy
from pathlib import Path
import numpy as np, sklearn, torch
from sklearn.feature_extraction.text import CountVectorizer,TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.metrics import f1_score,average_precision_score,log_loss
from source_data import load,decontaminate,metrics,sha
from text_models import normalize,grams,grams5,LinearModel,CNNModel,cnn_class,encode

# Merge source groups connected by near-duplicate text before making inner split.
def merge_groups(a):
    groups={g:g for _,_,g in a}
    def root(x):
        while groups[x]!=x:groups[x]=groups[groups[x]];x=groups[x]
        return x
    texts=[r[0] for r in a];x=CountVectorizer(analyzer=grams5,binary=True,dtype=np.int32).fit_transform(texts);sizes=np.asarray(x.getnnz(axis=1));cross=(x@x.T).tocoo();pairs=0
    for i,j,n in zip(cross.row,cross.col,cross.data):
        if i>=j:continue
        if n/(sizes[i]+sizes[j]-n)>=.8:
            g,h=root(a[i][2]),root(a[j][2]);groups[max(g,h)]=min(g,h);pairs+=1
    rows=[];seen=set()
    for t,y,g in a:
        k=normalize(t)
        if k in seen:continue
        seen.add(k);rows.append((t,y,root(g)))
    return rows,{'exact_duplicate_rows_removed':len(a)-len(rows),'near_duplicate_pairs_in_train':pairs,'merged_groups':len({r[2] for r in rows})}

def linear(a,d,path,classes):
    xt,yt,_=zip(*a);xd,yd,_=zip(*d);vec=TfidfVectorizer(analyzer=grams,min_df=2,max_features=30000,sublinear_tf=True,dtype=np.float64);X=vec.fit_transform(xt);D=vec.transform(xd);candidates=[]
    for c in [.5,2,4]:
        m=LogisticRegression(C=c,class_weight='balanced',solver='lbfgs',max_iter=600,random_state=42).fit(X,yt);v=f1_score(yd,m.predict(D),average='macro');candidates.append((v,c,m))
    _,c,m=max(candidates,key=lambda t:(t[0],-t[1]));weights={t:[float(vec.idf_[i])]+[float(v) for v in m.coef_[:,i]] for t,i in vec.vocabulary_.items()}
    with gzip.open(path,'wt',encoding='utf-8') as f:json.dump({'classes':m.classes_.tolist(),'weights':weights,'intercept':m.intercept_.tolist()},f,ensure_ascii=False,separators=(',',':'))
    local=LinearModel(path);p=np.array([[local.predict(t)[c] for c in classes] for t in xd]);delta=float(np.max(np.abs(p-m.predict_proba(D))));assert delta<1e-8
    return {'C':c,'features':len(weights),'candidate_dev_macro_f1':{str(c):float(v) for v,c,_ in candidates},'fit':metrics(yt,m.predict(X),classes),'portable_max_abs_error':delta},local

def cnn(a,d,path,classes):
    seed=42;random.seed(seed);np.random.seed(seed);torch.manual_seed(seed);torch.set_num_threads(2);length=384;counts=collections.Counter(c for t,y,g in a for c in normalize(t));vocab={c:i+2 for i,c in enumerate(sorted(c for c,n in counts.items() if n>=2))};X=torch.tensor([encode(t,vocab,length) for t,y,g in a]);y=torch.tensor([classes.index(r[1]) for r in a]);D=torch.tensor([encode(t,vocab,length) for t,y,g in d]);dy=np.array([classes.index(r[1]) for r in d]);net=cnn_class()(len(vocab)+2,len(classes));opt=torch.optim.AdamW(net.parameters(),lr=.002,weight_decay=.01);lossfn=torch.nn.CrossEntropyLoss(weight=len(y)/(len(classes)*torch.bincount(y,minlength=len(classes)).float()));logs=[];best=-1;beststate=None;bestepoch=0
    for ep in range(1,13):
        net.train();total=0
        for idx in torch.randperm(len(y)).split(32):
            opt.zero_grad(set_to_none=True);loss=lossfn(net(X[idx]),y[idx]);loss.backward();torch.nn.utils.clip_grad_norm_(net.parameters(),2);opt.step();total+=float(loss.detach())*len(idx)
        net.eval()
        with torch.inference_mode():p=torch.cat([net(t).softmax(1) for t in D.split(64)]).numpy()
        score=float(f1_score(dy,p.argmax(1),average='macro'));logs.append({'epoch':ep,'train_weighted_loss':total/len(y),'dev_unweighted_log_loss':float(log_loss(dy,p,labels=list(range(len(classes))))),'dev_macro_f1':score});print(path.stem,logs[-1],flush=True)
        if score>best+1e-6:best=score;beststate=copy.deepcopy(net.state_dict());bestepoch=ep
        if ep-bestepoch>=3:break
    net.load_state_dict(beststate);net.eval();torch.save({'classes':classes,'vocab':vocab,'length':length,'state_dict':beststate},path);local=CNNModel(path)
    with torch.inference_mode():p=torch.cat([net(t).softmax(1) for t in D.split(64)]).numpy();pf=torch.cat([net(t).softmax(1) for t in X.split(64)]).argmax(1).numpy()
    q=np.array([[local.predict(t)[c] for c in classes] for t,y,g in d]);delta=float(np.max(np.abs(p-q)));assert np.array_equal(p.argmax(1),q.argmax(1))
    return {'seed':seed,'best_epoch':bestepoch,'parameters':sum(p.numel() for p in net.parameters()),'history':logs,'reload_max_abs_error':delta,'fit':metrics([r[1] for r in a],[classes[i] for i in pf],classes),'fit_truncated_rows':sum(len(normalize(r[0]))>length for r in a),'dev_truncated_rows':sum(len(normalize(r[0]))>length for r in d)},local

def evaluate(rows,l,c,classes):
    y=[r[1] for r in rows];lp=np.array([[l.predict(r[0])[k] for k in classes] for r in rows]);cp=np.array([[c.predict(r[0])[k] for k in classes] for r in rows]);out={}
    for key,p in [('lr',lp),('cnn',cp),('mean', (lp+cp)/2)]:
        r=metrics(y,[classes[i] for i in p.argmax(1)],classes)
        if len(classes)==2:r['pr_auc']=float(average_precision_score(np.array(y)==classes[1],p[:,1]))
        else:r['macro_average_precision']=float(np.mean([average_precision_score(np.array(y)==k,p[:,i]) for i,k in enumerate(classes)]))
        out[key]=r
    return out

def main():
    ap=argparse.ArgumentParser();ap.add_argument('audit_zip');ap.add_argument('--output',required=True);a=ap.parse_args();out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
    if (out/'sms_lr.json.gz').exists():raise SystemExit('New output folder required')
    report={'scope':'Two distinct text tasks; source validation already used; SMS V1 locked test not read; VNPhish official synthetic test only after freeze. No real Zalo evaluation.','environment':{'python':platform.python_version(),'numpy':np.__version__,'sklearn':sklearn.__version__,'torch':torch.__version__,'device':'cpu'},'tasks':{}}
    with zipfile.ZipFile(a.audit_zip) as z:
        for kind,base in [('sms','model/data/processed'),('scenario','model/data/external/vnphish/raw/data')]:
            src,b,h=load(z,base,'sms' if kind=='sms' else 'scenario');clean,au=decontaminate(src,b);clean,merged=merge_groups(clean);y=np.array([r[1] for r in clean]);g=np.array([r[2] for r in clean]);classes=sorted(map(str,set(y)));tr,dv=next(StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42).split(np.zeros(len(y)),y,g));assert not set(g[tr])&set(g[dv]);assert set(y[tr])==set(y[dv])==set(classes);fit=[clean[i] for i in tr];dev=[clean[i] for i in dv];print(kind,'audit',au,merged,'fit/dev',len(fit),len(dev),flush=True)
            lr,l=linear(fit,dev,out/(kind+'_lr.json.gz'),classes);cn,c=cnn(fit,dev,out/(kind+'_cnn.pt'),classes);scores=evaluate(dev,l,c,classes);sel=max(scores,key=lambda k:scores[k]['macro_f1']);frozen={'selected_dev_macro_f1':sel,'fit_n':len(fit),'dev_n':len(dev),'fit_groups':len(set(g[tr])),'dev_groups':len(set(g[dv])),'group_overlap':0,'split_seed':42,'fit_groups_sha256':sha('\n'.join(sorted(set(g[tr]))).encode()),'dev_groups_sha256':sha('\n'.join(sorted(set(g[dv]))).encode()),'artifacts_sha256':{n:sha((out/n).read_bytes()) for n in [kind+'_lr.json.gz',kind+'_cnn.pt']}};(out/(kind+'_frozen.json')).write_text(json.dumps(frozen,indent=2),encoding='utf-8');r={'source_sha256':h,'data_audit':au,'within_train':merged,'frozen':frozen,'lr_training':lr,'cnn_training':cn,'development':scores,'known_validation':evaluate(b,l,c,classes)}
            if kind=='scenario':
                names={i.filename.replace('\\','/'):i for i in z.infolist()};m=json.loads(z.read(names['model/data/external/vnphish/source_split_manifest.json']).decode('utf-8-sig'));raw=z.read(names[base+'/test.jsonl']);assert sha(raw)==m['source_files']['data/test.jsonl']['sha256'];test=[(o['text'],str(o['label']),str(o['seed_id'])) for o in map(json.loads,raw.decode('utf-8-sig').splitlines())];r['official_test_sha256']=sha(raw);r['official_test']=evaluate(test,l,c,classes);_,ta=decontaminate(src,test);r['test_near_duplicate_audit']=ta;print(kind,'official test', {k:v['macro_f1'] for k,v in r['official_test'].items()},flush=True)
            report['tasks'][kind]=r;print(kind,'known validation',{k:v['macro_f1'] for k,v in r['known_validation'].items()},flush=True)
    report['artifacts_sha256']={n:sha((out/n).read_bytes()) for n in ['sms_lr.json.gz','sms_cnn.pt','scenario_lr.json.gz','scenario_cnn.pt']};(out/'training_report.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
if __name__=='__main__':main()
