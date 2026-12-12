"""Train the two distinct text tasks from an existing AntiScamUTH-Audit ZIP.
Never reads test, raw full corpus, or human-review text. Fixed exploratory protocol.
"""
import argparse, csv, gzip, hashlib, io, json, collections, platform, random, sys, zipfile, time
from pathlib import Path
import numpy as np
import sklearn, torch
from sklearn.feature_extraction.text import CountVectorizer,TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score, precision_recall_fscore_support, confusion_matrix
from text_models import normalize, grams, grams5, LinearModel, CNNModel, cnn_class, encode
HERE=Path(__file__).resolve().parent

def sha(b): return hashlib.sha256(b).hexdigest()

def load(z,base,kind):
    paths={i.filename.replace('\\','/'):i for i in z.infolist()}
    ext='csv' if kind=='sms' else 'jsonl'
    manifest_path='model/data/processed/split_manifest.json' if kind=='sms' else 'model/data/external/vnphish/source_split_manifest.json'
    manifest=json.loads(z.read(paths[manifest_path]).decode('utf-8-sig'))
    data=[]; hashes={}
    for split in ['train','validation']:
        name=f'{base}/{split}.{ext}'; raw=z.read(paths[name]); hashes[split]=sha(raw)
        expected=manifest['outputs'][split]['sha256'] if kind=='sms' else manifest['source_files'][f'data/{split}.jsonl']['sha256']
        if hashes[split]!=expected: raise ValueError(f'hash mismatch: {name}')
        if kind=='sms':
            rows=list(csv.DictReader(io.StringIO(raw.decode('utf-8-sig')))); group='group_id'
        else:
            rows=[json.loads(x) for x in raw.decode('utf-8-sig').splitlines() if x.strip()]; group='seed_id'
        data.append([(r['text'],str(r['label']),str(r[group])) for r in rows])
    return data[0],data[1],hashes

def decontaminate(a,b):
    # No target labels used for cross-split similarity screening.
    ga={r[2] for r in a}; gb={r[2] for r in b}
    if ga&gb: raise ValueError('source group overlap')
    texts=[r[0] for r in a+b]
    x=CountVectorizer(analyzer=grams5,binary=True,dtype=np.int32).fit_transform(texts)
    sizes=np.asarray(x.getnnz(axis=1)); cross=(x[:len(a)]@x[len(a):].T).tocoo()
    bad=set(); pairs=0
    for i,j,inter in zip(cross.row,cross.col,cross.data):
        union=sizes[i]+sizes[len(a)+j]-inter
        if union and inter/union>=.8: bad.add(a[i][2]); pairs+=1
    # Conflicting normalized labels in train only: drop full groups.
    seen=collections.defaultdict(set)
    for t,y,g in a: seen[normalize(t)].add(y)
    conflicts={t for t,y in seen.items() if len(y)>1}
    bad.update(g for t,y,g in a if normalize(t) in conflicts or not normalize(t))
    kept=[r for r in a if r[2] not in bad]
    return kept,{'train_original':len(a),'train_used':len(kept),'validation':len(b),'train_groups_used':len({r[2] for r in kept}),'validation_groups':len(gb),'near_pairs_ge_0.8':pairs,'excluded_train_groups':len(bad),'train_conflicting_normalized_texts':len(conflicts),'source_group_overlap':0,'method':'Jaccard on normalized character 5-grams; exclude whole train groups, validation intact; validation-aware decontamination, not untouched evaluation'}

def metrics(y,p,classes):
    pr,re,f1,sup=precision_recall_fscore_support(y,p,labels=classes,zero_division=0)
    return {'n':len(y),'accuracy':accuracy_score(y,p),'macro_f1':f1_score(y,p,labels=classes,average='macro',zero_division=0),'classes':classes,'per_class':{c:{'precision':float(pr[i]),'recall':float(re[i]),'f1':float(f1[i]),'support':int(sup[i])} for i,c in enumerate(classes)},'confusion_matrix':confusion_matrix(y,p,labels=classes).tolist()}

