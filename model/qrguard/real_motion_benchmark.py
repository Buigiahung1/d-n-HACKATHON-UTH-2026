"""Register and score the official real motion-blurred QR benchmark.

The upstream qr-deblur pipeline owns image inference. This adapter owns only
provenance, SQLite registration, and exact-payload metrics; it never treats a
rejected image as safe and never accepts a payload without ground-truth match.
"""
from __future__ import annotations
import argparse, csv, hashlib, json, sqlite3, subprocess, sys
from collections import Counter, defaultdict
from pathlib import Path

UPSTREAM = 'https://github.com/zengzhi2015/qr-deblur'
DATASET = 'https://drive.google.com/drive/folders/1tKBJlFb34EyO09QVZq4hT7_R2pXC0vUD'

def sha256(path):
    h=hashlib.sha256()
    with open(path,'rb') as f:
        for block in iter(lambda:f.read(1024*1024),b''): h.update(block)
    return h.hexdigest()

def rows(root):
    with (Path(root)/'capture_metadata.csv').open(encoding='utf-8-sig',newline='') as f:
        return list(csv.DictReader(f))

def register(root, db_path):
    root=Path(root); selected=[r for r in rows(root) if r.get('role')=='observation' and r.get('included_in_eval','').lower()=='true']
    assert len(selected)==955, f'expected 955 evaluation photos, got {len(selected)}'
    db=sqlite3.connect(db_path); db.executescript('''
      CREATE TABLE IF NOT EXISTS dataset_manifest (key TEXT PRIMARY KEY,value TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS qr_photo (pair_id TEXT PRIMARY KEY, session TEXT NOT NULL, category TEXT NOT NULL,
        relative_path TEXT NOT NULL, payload_sha256 TEXT NOT NULL, role TEXT NOT NULL, included_in_eval INTEGER NOT NULL);
    ''')
    manifest={'dataset':'Real Motion-Blurred QR Photographs','source_url':DATASET,'upstream_code':UPSTREAM,
              'license':'CC BY 4.0','evaluation_rows':str(len(selected)),'metadata_sha256':sha256(root/'capture_metadata.csv')}
    db.executemany('INSERT OR REPLACE INTO dataset_manifest VALUES (?,?)',manifest.items())
    db.executemany('INSERT OR REPLACE INTO qr_photo VALUES (?,?,?,?,?,?,?)',[(r['pair_id'],r['session'],r['category'],r['relative_path'],hashlib.sha256(r['payload'].encode()).hexdigest(),r['role'],1) for r in selected])
    db.commit(); db.close(); return Counter(r['category'] for r in selected)

def score(summary_csv, db_path, report):
    with open(summary_csv,encoding='utf8',newline='') as f: data=list(csv.DictReader(f))
    total=len(data); exact=sum(r['payload_correct'].lower()=='true' for r in data)
    decoded=sum(r['status'].startswith('decoded') for r in data)
    wrong=decoded-exact; rejected=total-decoded
    db=sqlite3.connect(db_path); category={r[0]:r[1] for r in db.execute('SELECT pair_id,category FROM qr_photo')}; db.close()
    out={'dataset':'Real Motion-Blurred QR Photographs','n':total,'exact_payload_matches':exact,'decoded':decoded,'wrong_strings':wrong,'rejected':rejected,
         'exact_match_rate':exact/total if total else None,'decode_rate':decoded/total if total else None,'wrong_string_rate':wrong/total if total else None,'reject_rate':rejected/total if total else None,
         'by_category':{}}
    for cat in sorted(set(category.values())):
        subset=[r for r in data if category.get(r['pair_id'])==cat]
        ok=sum(r['payload_correct'].lower()=='true' for r in subset); dec=sum(r['status'].startswith('decoded') for r in subset)
        out['by_category'][cat]={'n':len(subset),'exact_payload_matches':ok,'decoded':dec,'wrong_strings':dec-ok,'rejected':len(subset)-dec,'exact_match_rate':ok/len(subset),'reject_rate':(len(subset)-dec)/len(subset)}
    if report:
        Path(report).write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    return out

def main():
    p=argparse.ArgumentParser(); p.add_argument('--dataset',type=Path,required=True); p.add_argument('--db',type=Path,required=True); p.add_argument('--summary',type=Path); p.add_argument('--report',type=Path,default=Path('model/qrguard/real_motion_metrics.json')); p.add_argument('--run-upstream',action='store_true'); p.add_argument('--upstream',type=Path)
    a=p.parse_args(); counts=register(a.dataset,a.db); print(json.dumps({'registered':sum(counts.values()),'categories':counts},ensure_ascii=False))
    if a.summary:
        result=score(a.summary,a.db,a.report); print(json.dumps(result,ensure_ascii=False))
        return
    if a.run_upstream:
        if not a.upstream: p.error('--upstream required with --run-upstream')
        out=a.report.parent/'real_motion_inference'; out.mkdir(parents=True,exist_ok=True)
        subprocess.run([sys.executable,'-m','qrpipe','--database',str(a.dataset),'--out',str(out)],cwd=a.upstream,check=True)
        result=score(out/'database_summary.csv',a.db,a.report); print(json.dumps(result,ensure_ascii=False))
if __name__=='__main__': main()
