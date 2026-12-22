"""Offline, experimental AI labels only. No reuse of STEP 4/5 for a separate test."""
import argparse,hashlib,csv,json
from pathlib import Path
from collections import Counter
import numpy as np
from fit import experiment,model
from train_eval import require,mask_key
HOME=Path(__file__).resolve().parent
def load(path):
    cards=HOME/'cards.json'
    require(hashlib.sha256(cards.read_bytes()).hexdigest()=='97f2221e6804fbf3bc5c39b28fd8bbc518a03359216874a0b47e18bbd33f7504','Unexpected card manifest')
    refs=json.loads(cards.read_text(encoding='utf8'))
    lab={}
    with path.open(encoding='utf-8-sig',newline='') as f:
        reader=csv.DictReader(f)
        require(reader.fieldnames==['id','turn','incoming','decision','note'],'Columns do not match')
        for r in reader:
            k=(r['id'],int(r['turn']))
            require(k not in lab and r['decision'] in {'U','L','R','H','X'} and r['note'].startswith('AI_ONLY | '),'Duplicate, invalid label or wrong origin')
            lab[k]=r
    allrows=Counter(r['decision'] for r in lab.values())
    out=[];seen={};normalized={};ids=set()
    for ref in refs:
        uid=ref['id']
        require(uid not in ids,'Duplicate ID')
        ids.add(uid)
        turns=[];prefix=[]
        for j,text in enumerate(ref['incoming'],1):
            row=lab.pop((uid,j),None)
            require(row and row['incoming']==text,'Missing row or modified input')
            d=row['decision'];prefix.append(text)
            k=tuple(prefix)
            require(seen.setdefault(k,d)==d,'Conflicting labels')
            require(normalized.setdefault(tuple(map(mask_key,k)),d)==d,'Conflicting normalized prefixes')
            turns.append(dict(text=text,action=d))
        if not any(t['action']=='X' for t in turns):
            out.append(dict(id=uid,origin='AI_SYNTHETIC_AI_REVIEWED',source=ref['source'],
                      family=ref['family'],seed=ref['seed'],dev_fold=ref['dev_fold'],turns=turns))
    require(not lab and len(refs)==90 and sum(allrows.values())==261 and len(seen)==len(normalized)==195,'Wrong data version')
    return out,dict(unique_prefix_labels=Counter(seen.values()),all_turn_labels=allrows)
def main():
    p=argparse.ArgumentParser()
    p.add_argument('--ai-review',type=Path,default=HOME/'review.csv')
    p.add_argument('--out',type=Path,required=True)
    a=p.parse_args()
    require(not a.out.exists(),'Use a new directory')
    x,stats=load(a.ai_review)
    report=experiment(x,False,None)
    report.update(stats, scope='AI_SYNTHETIC_AI_REVIEWED',human_confirmed=False,real_test=False,temporal=False,
                  input_sha256=hashlib.sha256(a.ai_review.read_bytes()).hexdigest(),auto_deploy=False)
    v,heads=model(x)
    a.out.mkdir(exist_ok=False,parents=True)
    out=a.out/'research_only.npz'
    np.savez_compressed(out,origin=np.array('AI_SYNTHETIC_AI_REVIEWED'),vocabulary=v.get_feature_names_out().astype(str),
                        idf=v.idf_,coef=np.stack([h.coef_[0] for h in heads]),intercept=np.array([h.intercept_[0] for h in heads]))
    with np.load(out,allow_pickle=False) as f:
        require(f['coef'].shape==(3,4*len(v.vocabulary_)) and f['origin'].item()==report['scope'],'Invalid weights')
    (a.out/'report.json').write_text(json.dumps(report,indent=2),encoding='utf8')
    print(report['scope'],report['chats'],'chats',report['turns'],'turns',report['groups'],'groups',len(report['folds']),'folds')
    print(report['unique_prefix_labels'])
    for head,data in report['pooled'].items():print(head,data)
if __name__=='__main__':main()
