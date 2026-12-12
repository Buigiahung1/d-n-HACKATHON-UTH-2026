"""Run real local HTTP API and Node event logic. Does not contact Zalo."""
import os,subprocess,threading,sys,secrets,json,platform
from pathlib import Path
from service import Engine,make_server,BASE

def main():
    token=secrets.token_hex(32);engine=Engine();server=make_server(engine,token,0);t=threading.Thread(target=server.serve_forever,daemon=True);t.start()
    try:
        result=subprocess.run(['node',str(BASE/'connector/http-integration.mjs')],env={**os.environ,'ANTISCAM_LOCAL_TOKEN':token,'ANTISCAM_PORT':str(server.server_port)},capture_output=True,text=True,encoding='utf8',timeout=60,check=True);d=json.loads(result.stdout.strip());d['platform']=platform.platform();print(json.dumps(d,indent=2));return d
    finally:server.shutdown();server.server_close();t.join()
if __name__=='__main__':main()
