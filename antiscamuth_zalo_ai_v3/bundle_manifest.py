from pathlib import Path
import argparse,json,hashlib

def create(folder):
    folder=Path(folder);files=sorted(p for p in folder.iterdir() if p.is_file() and p.name!='bundle_manifest.json');required={'sms_lr.json.gz','sms_cnn.pt','scenario_lr.json.gz','scenario_cnn.pt','url_models.json.gz','training_report.json','url_training_report.json'}
    if not required.issubset({p.name for p in files}):raise ValueError('incomplete model bundle')
    report={'version':'3.0-research','artifacts_sha256':{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in files}};(folder/'bundle_manifest.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('folder');create(p.parse_args().folder)
