"""python -m model.urlguard.pipeline all --data-dir ../phishvn-training-data

Only pinned official dataset/PSL endpoints are downloaded. Dataset URLs are never fetched.
Scikit-learn docs: https://scikit-learn.org/stable/modules/generated/sklearn.linear_model.LogisticRegression.html
"""
import argparse
import csv
import hashlib
import io
import json
import platform
import subprocess
import sys
import re
import time
import tracemalloc
import urllib.request
import zipfile
from collections import Counter, defaultdict
from datetime import datetime, timezone
from pathlib import Path

from .features import NAMES, VERSION, extract, psl_rules

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = 'PhishVN_v3.1.1_open.zip'
SHA = '4c610431fd275d8348695653eeacdece861dc7dc65ab09a2068d519247988968'
PSL_SHA = 'a57fd8eefb000e8c6f3e4ad2df22ea9f6a6a2491f25c26ceae38a5f5b31adc2c'
PSL_REV = 'a4b91ffd4d06a87fe8044e33c551c58ebec5613f'
SOURCE_REV = 'e7129cf6b91ef149a47b15d37eff089a5ba99181'


def digest(data):
    return hashlib.sha256(data).hexdigest()


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2)+'\n', encoding='utf8')


def fetch(url, dest, limit):
    with urllib.request.urlopen(url, timeout=60) as response:
        body = response.read(limit+1)
    if len(body) > limit:
        raise ValueError('download_size_limit')
    dest.write_bytes(body)


def download(data):
    data.mkdir(parents=True, exist_ok=True)
    if not (data / ARCHIVE).exists():
        outer = data / 'mendeley-v5-all.zip'
        if not outer.exists():
            fetch('https://data.mendeley.com/public-api/zip/b97hxbxtpd/download/5', outer, 32_000_000)
        with zipfile.ZipFile(outer) as z:
            entries = [e for e in z.infolist() if Path(e.filename).name == ARCHIVE]
            assert len(entries) == 1 and entries[0].file_size < 10_000_000
            (data / ARCHIVE).write_bytes(z.read(entries[0]))
    if not (data/'public_suffix_list.dat').exists():
        fetch(f'https://raw.githubusercontent.com/publicsuffix/list/{PSL_REV}/public_suffix_list.dat', data/'public_suffix_list.dat', 1_000_000)


def audit(data, out):
    raw = (data/ARCHIVE).read_bytes()
    assert digest(raw) == SHA, 'archive SHA-256 mismatch'
    psl = (data/'public_suffix_list.dat').read_bytes()
    assert digest(psl) == PSL_SHA, 'PSL SHA-256 mismatch'
    rules = set(psl_rules(psl.decode('utf8')))
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        assert sum(e.file_size for e in z.infolist()) < 80_000_000, 'archive size limit'
        manifest = z.read('MANIFEST.txt').decode('utf8')
        checked = {}
        for sha, name in re.findall(r'([a-f0-9]{64})\s+(\S+)', manifest):
            assert digest(z.read(name)) == sha, 'inner manifest mismatch: '+name
            checked[name] = sha
        license_text = z.read('LICENSE').decode('utf8')
        assert 'CC BY 4.0' in license_text
        for name in ['LICENSE', 'CITATION.cff', 'MANIFEST.txt', 'docs/schema.md', 'docs/datasheet.md', 'docs/data_sources.md']:
            target = out/'provenance'/name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(z.read(name))
        rows = list(csv.DictReader(io.StringIO(z.read('data/dataset_url.csv').decode('utf8'))))
        duplicates = list(csv.DictReader(io.StringIO(z.read('data/url_duplicates.csv').decode('utf8'))))
        index = {r['id']: r for r in rows}
        assert len(index) == len(rows) == 53116
        official = {}
        for split in ['train', 'val', 'test']:
            split_rows = csv.DictReader(io.StringIO(z.read('data/splits/url_'+split+'.csv').decode('utf8')))
            for r in split_rows:
                assert r['id'] not in official
                official[r['id']] = split
        assert all(official.get(r['id']) == r['split'] for r in rows), 'official split mismatch'
    drop = {d['drop_id'] for d in duplicates}
    assert len(drop) == 16855
    def key(url):
        return re.sub(r'^www\.', '', re.sub(r'^https?://', '', url.strip().lower()))
    for d in duplicates:
        a,b = index[d['keep_id']], index[d['drop_id']]
        assert a['label'] == b['label'] and a['split'] == b['split']
        assert key(a['url']) == key(b['url'])
    clean = [r for r in rows if r['id'] not in drop]
    assert len(clean) == 36261
    assert len({key(r['url']) for r in clean}) == len(clean)
    rejected, accepted = [], []
    for row in clean:
        assert row['label'] in {'phishing','benign'} and row['split'] in {'train','val','test'}
        try:
            vector, meta = extract(row['url'], rules)
        except (ValueError, UnicodeError) as e:
            rejected.append({'id':row['id'], 'reason':str(e)[:80]})
            continue
        accepted.append((row, vector, meta))
    domains = defaultdict(set)
    for row, _, meta in accepted:
        domains[meta['domain']].add(row['split'])
    conflicts = {k for k,v in domains.items() if len(v)>1}
    # Updated PSL may join formerly separate groups: quarantine entire groups, never move test into train.
    accepted = [x for x in accepted if x[2]['domain'] not in conflicts]
    write_json(data/'quarantine.json', {'invalid':rejected,'cross_split_domains':sorted(conflicts)})
    with (data/'clean.csv').open('w', encoding='utf8', newline='') as f:
        writer=csv.DictWriter(f, fieldnames=list(rows[0]))
        writer.writeheader(); writer.writerows(x[0] for x in accepted)
    report={'dataset':'PhishVN', 'doi':'10.17632/b97hxbxtpd.5','version':5,'release':'3.1.1',
            'archive_sha256':SHA,'archive_bytes':len(raw),'inner_hashes':checked,'license':'CC BY 4.0',
            'code_revision':SOURCE_REV,'psl_revision':PSL_REV,'psl_sha256':PSL_SHA,
            'initial_rows':len(rows),'duplicate_rows_removed':len(drop),'deduplicated_rows':len(clean),
            'invalid_rows':len(rejected),'cross_split_domain_groups_quarantined':len(conflicts),
            'accepted_rows':len(accepted),'split_counts':dict(Counter(x[0]['split'] for x in accepted)),
            'tiers':dict(Counter(x[0]['tier'] for x in accepted)), 'feature_names':NAMES,
            'excluded_features':['is_https','source','tier','label','split','scenario','rank','collected_at','scraped_at'],
            'network_url_visits':0,'clean_csv_sha256':digest((data/'clean.csv').read_bytes())}
    write_json(out/'dataset_manifest.json',report)
    return accepted, rules


def train(rows, rules, out):
    import numpy as np
    import sklearn
    from sklearn.linear_model import LogisticRegression
    from sklearn.pipeline import make_pipeline
    from sklearn.preprocessing import StandardScaler
    from sklearn.metrics import precision_score, recall_score, f1_score, confusion_matrix
    def metrics(y,p):
        tn,fp,fn,tp=confusion_matrix(y,p,labels=[0,1]).ravel().tolist()
        return {'n':len(y),'precision':float(precision_score(y,p,zero_division=0)),
                'recall':float(recall_score(y,p,zero_division=0)),'f1':float(f1_score(y,p,zero_division=0)),
                'confusion_matrix':[[tn,fp],[fn,tp]],'false_positive_rate':fp/(tn+fp) if tn+fp else None}
    subsets={s:[x for x in rows if x[0]['split']==s] for s in ['train','val','test']}
    matrices={s:np.array([x[1] for x in r],dtype=float) for s,r in subsets.items()}
    labels={s:np.array([int(x[0]['label']=='phishing') for x in r]) for s,r in subsets.items()}
    start=time.perf_counter(); tracemalloc.start()
    candidates=[]
    for c in [0.1,1.0,10.0]:
        pipe=make_pipeline(StandardScaler(),LogisticRegression(C=c,max_iter=2000,random_state=42))
        pipe.fit(matrices['train'],labels['train'])
        prob=pipe.predict_proba(matrices['val'])[:,1]
        for threshold in np.arange(0.1,0.951,0.01):
            m=metrics(labels['val'],prob>=threshold)
            candidates.append((m['f1'], c, float(threshold),pipe,m))
    # Validation-only selection; report the constraint failure explicitly rather than hiding it.
    eligible=[x for x in candidates if x[4]['false_positive_rate'] is not None and x[4]['false_positive_rate']<=0.05]
    selected=max(eligible or candidates,key=lambda x:x[0])
    _,c,threshold,pipe,val_metrics=selected
    scaler,lr=pipe.steps[0][1],pipe.steps[1][1]
    weights=lr.coef_[0]/scaler.scale_
    intercept=float(lr.intercept_[0]-np.dot(weights,scaler.mean_))
    artifact={'model_version':'phishvn-lr-candidate-v1','extractor_version':VERSION,
              'features':NAMES,'weights':weights.tolist(),'intercept':intercept,'threshold':threshold,
              'psl_rules':sorted(rules),'psl_sha256':PSL_SHA,'dataset_sha256':SHA,
              'threat_type':'phishing_url','policy_version':'evidence-v1',
              'limitations':['URL string only; no page or redirect inspection','dataset label noise, especially bronze','not a malware-file scanner']}
    all_x=np.concatenate(list(matrices.values()))
    exported=1/(1+np.exp(-np.clip(all_x@weights+intercept,-700,700)))
    error=float(np.max(np.abs(exported-pipe.predict_proba(all_x)[:,1])))
    assert error<1e-10, 'export probability parity'
    model_metrics={}
    for split in ['val','test']:
        pred=pipe.predict_proba(matrices[split])[:,1]>=threshold
        model_metrics[split]={'overall':metrics(labels[split],pred),'by_tier':{}}
        for tier in sorted({r[0]['tier'] for r in subsets[split]}):
            mask=np.array([r[0]['tier']==tier for r in subsets[split]])
            model_metrics[split]['by_tier'][tier]=metrics(labels[split][mask],pred[mask])
    elapsed=time.perf_counter()-start; _,peak=tracemalloc.get_traced_memory();tracemalloc.stop()
    sample=[r[0]['url'] for r in subsets['test'][:1000]]
    times=[]
    for url in sample:
        begin=time.perf_counter(); vector,_=extract(url,rules)
        _=1/(1+np.exp(-np.clip(np.dot(vector,weights)+intercept,-700,700)))
        times.append((time.perf_counter()-begin)*1000)
    report={'task':'phishing_url','model_only':model_metrics,'rule_only':None,'hybrid':None,
            'rule_hybrid_note':'No labelled evaluation claimed for cross-task evidence aggregation',
            'selected_C':c,'threshold':threshold,'selection':'validation F1 with FPR<=5% when achievable',
            'validation_fpr_constraint_met':bool(eligible),'training_seconds':elapsed,'python_peak_allocated_bytes':peak,
            'latency_ms_p50':float(np.percentile(times,50)),'latency_ms_p95':float(np.percentile(times,95)),
            'latency_scope':'Python URL extraction + scalar LR, 1000 held-out URLs, no network',
            'export_max_probability_error':error,'sklearn':sklearn.__version__,'python':platform.python_version(),
            'platform':platform.platform(),'evaluated_at_utc':datetime.now(timezone.utc).isoformat(),
            'feed_used_in_benchmark':False,'production_promoted':False}
    write_json(out/'url_model.json',artifact)
    report['artifact_bytes']=(out/'url_model.json').stat().st_size
    report['artifact_sha256']=digest((out/'url_model.json').read_bytes())
    write_json(out/'metrics.json',report)
    write_json(out/'model_manifest.json',{'artifact_sha256':report['artifact_sha256'],'config':{'C':c,'threshold':threshold},
        'extractor_version':VERSION,'extractor_sha256':digest(Path(__file__).with_name('features.py').read_bytes()),
        'dataset_sha256':SHA,'psl_sha256':PSL_SHA,'status':'candidate; not production',
        'rollback':'Remove candidate adapter/config; existing SMS artifacts were not overwritten.'})
    print(json.dumps({'rows':len(rows),'test':model_metrics['test'],'training_seconds':elapsed,'out':str(out)},ensure_ascii=True))


def parity_fixtures(data, out):
    from .runtime import analyze_url
    artifact=json.loads((out/'url_model.json').read_text(encoding='utf8'))
    rules=set(artifact['psl_rules'])
    with (data/'clean.csv').open(encoding='utf8') as f:
        urls=[r['url'] for r in csv.DictReader(f) if r['split']=='test'][:1000]
    result=[]
    for url in urls:
        vector,meta=extract(url,rules)
        result.append({'url':url,'features':vector,'domain':meta['domain'],'score':analyze_url(url,artifact)['checks'][0]['score']})
    # Dataset-derived raw strings stay outside the repository.
    write_json(data/'parity-fixtures.json',result)


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('stage',choices=['download','audit','train','evaluate','package','all'])
    parser.add_argument('--data-dir',type=Path,default=ROOT.parent/'phishvn-training-data')
    parser.add_argument('--out',type=Path,default=ROOT/'model/url_candidate_v1')
    args=parser.parse_args();args.out.mkdir(parents=True,exist_ok=True)
    if args.stage in ['download','all']: download(args.data_dir)
    if args.stage in ['audit','train','all']:
        rows,rules=audit(args.data_dir,args.out)
        if args.stage in ['train','all']: train(rows,rules,args.out)
    if args.stage in ['evaluate','package','all']:
        if args.out.resolve() != (ROOT/'model/url_candidate_v1').resolve():
            raise ValueError('Packaging/parity currently require default candidate directory')
        # Only candidate assets; never replaces production SMS weights.
        from .package import main as package
        package()
        parity_fixtures(args.data_dir,args.out)
        subprocess.run([sys.executable,'-m','pytest','model/tests/test_sms_preprocessing.py',
            'model/urlguard/test_runtime.py','-q','--junitxml='+str(args.out/'test-results.xml')],cwd=ROOT,check=True)
        write_json(args.out/'validation.json',{'host_tests':'passed','native_device_tests':'not_run',
            'production_promoted':False,'dataset_download':'official archives only','malware_payload_downloaded':False})


if __name__=='__main__': main()
