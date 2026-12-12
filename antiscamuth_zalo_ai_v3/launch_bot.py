"""Start only this package's own local API and opt-in Zalo connector; no old process stopped."""
import argparse,importlib.util,os,sys,subprocess,socket,secrets,time,json,urllib.request
from pathlib import Path
BASE=Path(__file__).resolve().parent

def main():
    p=argparse.ArgumentParser();p.add_argument('--root',default='.');p.add_argument('--port',type=int,default=8004);p.add_argument('--phobert-run');p.add_argument('--phobert-assets');p.add_argument('--auto-test',action='store_true');p.add_argument('--reply-unverified',action='store_true');a=p.parse_args()
    if not 1024<=a.port<=65535:p.error('Use an unprivileged port')
    if a.reply_unverified and not a.auto_test:p.error('Requires --auto-test')
    if input('Separate consenting Zalo test account only. Type YES to continue: ')!='YES':return
    with socket.socket() as s:
        try:s.bind(('127.0.0.1',a.port))
        except OSError:raise SystemExit('Port in use. Choose another port; no processes stopped.')
    env={**os.environ,'ANTISCAM_LOCAL_TOKEN':secrets.token_hex(32),'ANTISCAM_PORT':str(a.port),'ANTISCAM_TEST_CONSENT':'YES','PYTHONUTF8':'1'}
    root=Path(a.root).resolve();sdk=root/'zalo-service'
    if (sdk/'node_modules/zca-js/package.json').is_file():env['ANTISCAM_ZALO_PACKAGE_ROOT']=str(sdk)
    elif not (BASE/'connector/node_modules/zca-js/package.json').is_file():raise SystemExit('zca-js missing: run setup-zalo first')
    cmd=[sys.executable,'-u',str(BASE/'service.py'),'--port',str(a.port)]
    if importlib.util.find_spec('torch') is None:
        print('PyTorch unavailable; using the included linear models for this session.',flush=True)
        cmd.append('--linear-only')
    if bool(a.phobert_run)!=bool(a.phobert_assets):raise SystemExit('Both PhoBERT arguments required')
    if a.phobert_run:cmd+=['--phobert-run',a.phobert_run,'--phobert-assets',a.phobert_assets]
    proc=subprocess.Popen(cmd,env=env,cwd=BASE)
    try:
        for _ in range(120):
            if proc.poll() is not None:raise RuntimeError('AI API exited')
            try:
                with urllib.request.urlopen(f'http://127.0.0.1:{a.port}/health',timeout=1) as r:d=json.load(r)
                if d.get('version')=='3.0-research' and d.get('url_v3_enabled') and bool(d.get('phobert_enabled'))==bool(a.phobert_run):break
            except Exception:pass
            time.sleep(1)
        else:raise RuntimeError('API not ready')
        print('AI API ready. Starting private Zalo login.',flush=True)
        args=['node',str(BASE/'connector/live.mjs')]+(['--auto-test'] if a.auto_test else [])+(['--reply-unverified'] if a.reply_unverified else [])
        subprocess.run(args,cwd=BASE,env=env,check=True)
    except KeyboardInterrupt:pass
    finally:
        if proc.poll() is None:
            proc.terminate()
            try:proc.wait(timeout=10)
            except subprocess.TimeoutExpired:proc.kill();proc.wait()
if __name__=='__main__':main()
