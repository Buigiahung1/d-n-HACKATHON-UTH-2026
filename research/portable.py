"""Local core demo: temporary, separate vaults, no external services or API-key prompt."""
from contextlib import closing
from getpass import getpass
from http.client import HTTPConnection
import json
from pathlib import Path
import secrets
import sys
import tempfile
import threading

from api.secure import create

ROOT=Path(__file__).resolve().parents[1]


def create_demo(folder,owner,judge,port=0):
    if min(len(owner),len(judge))<12 or owner==judge:
        raise ValueError("Use distinct passwords of at least 12 characters")
    server=create(folder/"demo.sqlite",secrets.token_bytes(32),secrets.token_hex(32),
                  port=port,judge=secrets.token_hex(32),core_only=True)
    server.passwords={"owner":owner.encode(),"judge":judge.encode()}
    return server


def check():
    from api.guard import rules
    from research.blind_workbooks import assignments
    from research.survey import CASES
    if len(list(assignments()))!=200 or len(CASES)!=20:
        raise RuntimeError("Missing study material")
    rules()
    keys={role:secrets.token_hex(20) for role in ("owner","judge")}
    with tempfile.TemporaryDirectory(dir=ROOT/"research") as temp:
        with create_demo(Path(temp),**keys) as server:
            threading.Thread(target=server.serve_forever,daemon=True).start()
            def post(route,data,session="",expected=200):
                with closing(HTTPConnection(*server.server_address,timeout=10)) as conn:
                    conn.request("POST","/api/v2/"+route,json.dumps(data),
                        {"Content-Type":"application/json","Authorization":session})
                    response=conn.getresponse()
                    raw=response.read()
                    if response.status!=expected:
                        raise RuntimeError("Unexpected status at "+route)
                    return json.loads(raw) if raw else None
            try:
                sessions={k:post("login",dict(account=k,password=v))["session"] for k,v in keys.items()}
                judge=sessions["judge"]
                for text in ("Anh đổi số","Chuyển tiền cho anh","Chuyển tiền cho anh"):
                    result=post("sms",dict(body=text,conversationId="fixture"),judge)
                if result["risk"]!="HIGH_RISK" or "MODEL_ERROR" in result["evidence"]:
                    raise RuntimeError("Unexpected local SMS result")
                if not post("graph",{},judge)["links"] or post("events",{},sessions["owner"]):
                    raise RuntimeError("Graph or vault isolation failed")
                post("history",{},judge,403)
                post("logout",{},judge,204)
                post("events",{},judge,403)
            finally:
                server.shutdown()


def main():
    if sys.argv[1:]==["--check"]:
        check()
        print("PASS core demo: local SMS, accounts, SQLite, graph, YARA, survey and blind tools")
        return
    if sys.argv[1:]:
        raise SystemExit("Usage: python -m research.portable [--check]")
    owner=getpass("Admin password for this demo (12+ characters): ")
    judge=getpass("Different Judge password (12+ characters): ")
    with tempfile.TemporaryDirectory(dir=ROOT/"research") as temp:
        with create_demo(Path(temp),owner,judge,8091) as server:
            print("Temporary demo: http://127.0.0.1:8091/  Ctrl+C to stop")
            try:
                server.serve_forever()
            except KeyboardInterrupt:
                pass


if __name__=="__main__":
    main()
