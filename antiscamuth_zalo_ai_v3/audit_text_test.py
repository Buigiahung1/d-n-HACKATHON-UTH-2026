"""Post-freeze contamination audit; never changes weights, thresholds or model selection."""
import argparse,zipfile,json,hashlib
from pathlib import Path
import numpy as np
from sklearn.feature_extraction.text import CountVectorizer
from sklearn.model_selection import StratifiedGroupKFold
from source_data import load,decontaminate,sha
from train_text import merge_groups,evaluate
from text_models import grams5,LinearModel,CNNModel

def main():
    p=argparse.ArgumentParser();p.add_argument('audit_zip');p.add_argument('--models',required=True);a=p.parse_args();out=Path(a.models)
    report=json.loads((out/'training_report.json').read_text(encoding='utf-8'));task=report['tasks']['scenario'];f=task['frozen'];
    for n,h in f['artifacts_sha256'].items():assert sha((out/n).read_bytes())==h
    with zipfile.ZipFile(a.audit_zip) as z:
        base='model/data/external/vnphish/raw/data';src,val,_=load(z,base,'scenario');clean,_=decontaminate(src,val);clean,_=merge_groups(clean);y=np.array([r[1] for r in clean]);g=np.array([r[2] for r in clean]);tr,dv=next(StratifiedGroupKFold(n_splits=5,shuffle=True,random_state=42).split(np.zeros(len(y)),y,g));assert sha('\n'.join(sorted(set(g[tr]))).encode())==f['fit_groups_sha256'];assert sha('\n'.join(sorted(set(g[dv]))).encode())==f['dev_groups_sha256'];names={i.filename.replace('\\','/'):i for i in z.infolist()};raw=z.read(names[base+'/test.jsonl']);assert sha(raw)==task['official_test_sha256'];test=[(o['text'],str(o['label']),str(o['seed_id'])) for o in map(json.loads,raw.decode('utf-8-sig').splitlines())]
    def related(a,b):
        x=CountVectorizer(analyzer=grams5,binary=True,dtype=np.int32).fit_transform([r[0] for r in a+b]);sz=np.asarray(x.getnnz(axis=1));pairs=(x[:len(a)]@x[len(a):].T).tocoo();bad=set();n=0
        for i,j,v in zip(pairs.row,pairs.col,pairs.data):
            if v/(sz[i]+sz[len(a)+j]-v)>=.8:bad.add(b[j][2]);n+=1
        return bad,n
    bad_fit,nf=related([clean[i] for i in tr],test);bad_dev,nd=related([clean[i] for i in dv],test);bad_val,nv=related(val,test);bad=bad_fit|bad_dev|bad_val;keep=[r for r in test if r[2] not in bad];lr=LinearModel(out/'scenario_lr.json.gz');cnn=CNNModel(out/'scenario_cnn.pt');d={'scope':'Post-freeze audit; full official test unchanged; secondary sensitivity analysis excludes whole test groups related to fit, development, or known validation. Same model and policy; no tuning. Synthetic dataset only.','fit_test_pairs':nf,'development_test_pairs':nd,'known_validation_test_pairs':nv,'test_groups_excluded':len(bad),'rows_excluded':len(test)-len(keep),'retained':len(keep),'secondary_metrics':evaluate(keep,lr,cnn,lr.classes)};(out/'scenario_test_contamination_audit.json').write_text(json.dumps(d,indent=2),encoding='utf-8');print(json.dumps({k:v for k,v in d.items() if k!='secondary_metrics'},ensure_ascii=False));print('filtered scores',{k:v['macro_f1'] for k,v in d['secondary_metrics'].items()})
if __name__=='__main__':main()
