"""Exploratory Vietnamese orthography augmentation, after baseline test evaluation.
Only fit rows are augmented. No official test read. Compare against original LR on dev.
"""
import argparse,zipfile,json,gzip,unicodedata
from pathlib import Path
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import f1_score,accuracy_score
from sklearn.model_selection import StratifiedGroupKFold
from source_data import load,decontaminate,sha
from train_text import merge_groups
from text_models import grams,LinearModel

def noaccent(s):return ''.join(c for c in unicodedata.normalize('NFD',s) if unicodedata.category(c)!='Mn').replace('đ','d').replace('Đ','D')
def evaluate(m,rows):
    c=m.classes; y=[r[1] for r in rows];out={}
    for name,f in [('clean',lambda s:s),('no_accent',noaccent)]:
        p=[max(m.predict(f(r[0])),key=m.predict(f(r[0])).get) for r in rows];out[name]={'n':len(y),'macro_f1':float(f1_score(y,p,average='macro',zero_division=0)),'accuracy':float(accuracy_score(y,p))}
    return out

def main():
    ap=argparse.ArgumentParser();ap.add_argument('audit_zip');ap.add_argument('--models',required=True);a=ap.parse_args();out=Path(a.models);old=json.loads((out/'training_report.json').read_text(encoding='utf-8'));rep={'scope':'Post-baseline exploratory augmentation. Official tests were previously evaluated for the baseline and are not read here. No independent test for these weights. Fixed train-only accent augmentation, choose deployment as supplementary score only if internal dev worst-condition F1 improves without clean F1 drop >2 percentage points. Known validation descriptive only.','tasks':{}}
    with zipfile.ZipFile(a.audit_zip) as z:
        for kind,base in [('sms','model/data/processed'),('scenario','model/data/external/vnphish/raw/data')]:
            src,val,_=load(z,base,'sms' if kind=='sms' else 'scenario');clean,_=decontaminate(src,val);clean,_=merge_groups(clean);y=np.array([r[1] for r in clean]);g=np.array([r[2] for r in clean]);tr,dv=next(StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42).split(np.zeros(len(y)),y,g));frozen=old['tasks'][kind]['frozen'];assert sha('\n'.join(sorted(set(g[tr]))).encode())==frozen['fit_groups_sha256'];assert sha('\n'.join(sorted(set(g[dv]))).encode())==frozen['dev_groups_sha256'];fit=[clean[i] for i in tr];dev=[clean[i] for i in dv];x=[r[0] for r in fit];yy=[r[1] for r in fit];n=len(x)
            for t,l,_ in fit:
                v=noaccent(t)
                if v!=t:x.append(v);yy.append(l)
            vec=TfidfVectorizer(analyzer=grams,min_df=2,max_features=40000,sublinear_tf=True);X=vec.fit_transform(x);m=LogisticRegression(C=old['tasks'][kind]['lr_training']['C'],class_weight='balanced',max_iter=600,random_state=42).fit(X,yy);path=out/(kind+'_robust_lr.json.gz')
            if path.exists():raise SystemExit('Refuse overwrite '+path.name)
            with gzip.open(path,'wt',encoding='utf-8') as f:json.dump({'classes':m.classes_.tolist(),'weights':{t:[float(vec.idf_[i])]+[float(w) for w in m.coef_[:,i]] for t,i in vec.vocabulary_.items()},'intercept':m.intercept_.tolist()},f,ensure_ascii=False,separators=(',',':'))
            robust=LinearModel(path);baseline=LinearModel(out/(kind+'_lr.json.gz'));b=evaluate(baseline,dev);r=evaluate(robust,dev);accepted=min(x['macro_f1'] for x in r.values())>min(x['macro_f1'] for x in b.values()) and r['clean']['macro_f1']>=b['clean']['macro_f1']-.02
            q=np.array([[robust.predict(t)[k] for k in robust.classes] for t,_,_ in dev]);delta=float(np.max(np.abs(q-m.predict_proba(vec.transform([t for t,_,_ in dev])))));assert delta<1e-8
            r0={'fit_original':n,'fit_augmented':len(x)-n,'development_baseline':b,'development_robust':r,'accepted_supplementary_signal':bool(accepted),'artifact_sha256':sha(path.read_bytes()),'portable_max_abs_error':delta};rep['tasks'][kind]=r0
            print(kind,'dev clean/no-accent',b,r,'accepted',accepted,flush=True)
            # Descriptive external validation only, never selection on its scores.
            r0['known_validation_baseline']=evaluate(baseline,val);r0['known_validation_robust']=evaluate(robust,val)
    (out/'robust_training_report.json').write_text(json.dumps(rep,indent=2),encoding='utf-8')
if __name__=='__main__':main()
