"""Produce local-platform technical evidence; never mark Windows or live Zalo as PASS on Linux."""
import json,platform,subprocess,sys,time,hashlib
from pathlib import Path
BASE=Path(__file__).resolve().parent

def main():
    import torch,numpy as np
    commands=[[sys.executable,'-u',str(BASE/'test_local.py')],[sys.executable,'-u',str(BASE/'test_defense.py')],['node','--test',str(BASE/'connector/policy.test.mjs')],[sys.executable,'-u',str(BASE/'check_integration.py')]];results=[]
    for cmd in commands:
        print('Running',Path(cmd[-1]).name,flush=True);p=subprocess.run(cmd,cwd=BASE,timeout=120);results.append({'step':Path(cmd[-1]).name,'exit_code':p.returncode})
    gpu=False
    if torch.cuda.is_available():
        x=torch.randn(32,32,device='cuda',requires_grad=True);(x@x.T).mean().backward();torch.cuda.synchronize();gpu=bool(torch.isfinite(x.grad).all())
    d={'status':'PASS' if all(x['exit_code']==0 for x in results) else 'FAIL','platform':platform.platform(),'windows_verified':platform.system()=='Windows' and all(x['exit_code']==0 for x in results),'python':platform.python_version(),'torch':torch.__version__,'numpy':np.__version__,'cuda_available':torch.cuda.is_available(),'gpu_smoke_pass':gpu,'steps':results,'model_manifest_sha256':hashlib.sha256((BASE/'models/bundle_manifest.json').read_bytes()).hexdigest(),'live_zalo_verified':False,'phobert_training_verified':False};out=BASE/'local_evidence';out.mkdir(exist_ok=True);(out/f'local-check-{int(time.time())}.json').write_text(json.dumps(d,indent=2),encoding='utf8');print(json.dumps(d,indent=2));sys.exit(0 if d['status']=='PASS' else 1)
if __name__=='__main__':main()
