"""One-command reproduction, new output directory only. Not an iterative test tuner."""
import argparse,os,sys,subprocess
from pathlib import Path
from bundle_manifest import create
BASE=Path(__file__).resolve().parent

def main():
    p=argparse.ArgumentParser();p.add_argument('--text-archive',required=True);p.add_argument('--url-archive',required=True);p.add_argument('--output',required=True);a=p.parse_args();out=Path(a.output).resolve()
    if out.exists() and any(out.iterdir()):raise SystemExit('Choose a new empty output folder. No overwrite.')
    out.mkdir(parents=True,exist_ok=True);env=dict(os.environ,OMP_NUM_THREADS='2',OPENBLAS_NUM_THREADS='2',MKL_NUM_THREADS='2')
    for script,argv in [('train_url.py',[a.url_archive,'--output',str(out)]),('train_text.py',[a.text_archive,'--output',str(out)]),('audit_text_test.py',[a.text_archive,'--models',str(out)]),('train_robust.py',[a.text_archive,'--models',str(out)])]:
        print('RUN',script,flush=True);subprocess.run([sys.executable,str(BASE/script),*argv],env=env,check=True)
    create(out);subprocess.run([sys.executable,str(BASE/'robustness_check.py'),a.text_archive,'--models',str(out),'--output',str(out/'robustness.json')],env=env,check=True);create(out)
    print('DONE. Use service.py --models',out,flush=True)
if __name__=='__main__':main()
