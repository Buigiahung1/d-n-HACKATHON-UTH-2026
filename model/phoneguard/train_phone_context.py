"""Train a context model using anonymized Vietnamese SMS, plus a safe lookup fixture.

Phone strings are never a target: `[PHONE]` is a redacted token. The lookup
fixture has evidence states and is explicitly synthetic; it is not a list of
real subscribers and is not used as ground truth for safety.
"""
from __future__ import annotations
import argparse,csv,hashlib,json,re
from pathlib import Path
import numpy as np

def metrics(y,p):
    from sklearn.metrics import accuracy_score,precision_score,recall_score,f1_score,confusion_matrix
    tn,fp,fn,tp=confusion_matrix(y,p,labels=[0,1]).ravel().tolist()
    return {'n':len(y),'accuracy':float(accuracy_score(y,p)),'precision':float(precision_score(y,p,zero_division=0)),
            'recall':float(recall_score(y,p,zero_division=0)),'f1':float(f1_score(y,p,zero_division=0)),
            'confusion_matrix':[[tn,fp],[fn,tp]],'false_positive_rate':fp/(tn+fp),'false_negative_rate':fn/(fn+tp)}

def norm(s):
    return re.sub(r'(?<!\w)(?:\+?84|0)(?:[35789]\d{2})[\s.-]?\d{3}[\s.-]?\d{3,4}(?!\w)',' [PHONE] ',s)

def main():
    p=argparse.ArgumentParser(); p.add_argument('--dataset',type=Path,required=True); p.add_argument('--out',type=Path,default=Path('model/phoneguard/phone_context_v1')); a=p.parse_args(); a.out.mkdir(parents=True,exist_ok=True)
    train=list(csv.DictReader((a.dataset/'train.csv').open(encoding='utf-8-sig'))); test=list(csv.DictReader((a.dataset/'test.csv').open(encoding='utf-8-sig')))
    assert len(train)==2394 and len(test)==597
    assert all('[PHONE]' in norm(r['message']) or '[PHONE]' not in r['message'] for r in train+test)
    from sklearn.pipeline import Pipeline
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.linear_model import LogisticRegression
    from sklearn.metrics import confusion_matrix
    pipe=Pipeline([('tfidf',TfidfVectorizer(analyzer='char',ngram_range=(3,5),min_df=2,max_features=120000,sublinear_tf=True)),('lr',LogisticRegression(max_iter=2000,class_weight='balanced',random_state=42))])
    x=[norm(r['message']) for r in train]; y=np.array([int(r['label']) for r in train]); xt=[norm(r['message']) for r in test]; yt=np.array([int(r['label']) for r in test])
    pipe.fit(x,y); prob=pipe.predict_proba(xt)[:,1]; pred=prob>=.5
    import joblib
    joblib.dump(pipe,a.out/'phone_context_model.joblib',compress=3)
    # label semantics are inherited from the source dataset, not phone ownership.
    report={'dataset':'Vietnamese SMS Dataset','license':'CC BY 4.0','train_rows':len(train),'test_rows':len(test),
            'task':'SMS context spam/scam vs legitimate; label semantics inherited from source',
            'model':'character 3-5 gram TF-IDF + balanced Logistic Regression','test':metrics(yt,pred),
            'phone_policy':{'raw_numbers_stored':False,'phone_feature':'[PHONE] placeholder only','lookup_states':['reported_warning','official_contact_match','unknown'],'unknown_is_safe':False},
            'limitations':['label 1 may combine spam and scam','SMS context model is not a phone reputation model','no real subscriber phone list used']}
    (a.out/'metrics.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    artifact_hash=hashlib.sha256((a.out/'phone_context_model.joblib').read_bytes()).hexdigest()
    (a.out/'model_manifest.json').write_text(json.dumps({'model':'phone-context-char-lr-v1','artifact_sha256':artifact_hash,'preprocessing':'phone-to-[PHONE]-v1','production_promoted':False},indent=2)+'\n',encoding='utf8')
    # Synthetic fixture: statuses are workflow states, not accuracy labels.
    rows=[]
    for i in range(300): rows.append({'record_id':f'SYN-{i:04d}','phone_token':f'[VN_PHONE_{i:04d}]','phone_kind':'synthetic_test','lookup_state':'unknown','source':'synthetic robustness test','label_for_training':''})
    for i in range(50): rows.append({'record_id':f'OFF-{i:04d}','phone_token':f'[OFFICIAL_CONTACT_{i:04d}]','phone_kind':'synthetic_official_fixture','lookup_state':'official_contact_match','source':'synthetic fixture; requires external verification','label_for_training':''})
    for i in range(50): rows.append({'record_id':f'WAR-{i:04d}','phone_token':f'[REPORTED_PHONE_{i:04d}]','phone_kind':'synthetic_report_fixture','lookup_state':'reported_warning','source':'synthetic fixture; no real report','label_for_training':''})
    with (a.out/'phone_lookup_synthetic.csv').open('w',encoding='utf8',newline='') as f: csv.DictWriter(f,fieldnames=rows[0]).writeheader(); csv.DictWriter(f,fieldnames=rows[0]).writerows(rows)
    (a.out/'README.md').write_text('# PhoneGuard context candidate\n\nRaw phone numbers are never stored. `phone_lookup_synthetic.csv` is a synthetic workflow fixture; blank labels are intentional. `unknown` never means safe.\n',encoding='utf8')
    print(json.dumps(report,ensure_ascii=False))
if __name__=='__main__': main()
