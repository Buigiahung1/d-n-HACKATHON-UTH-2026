from contextlib import closing
import json
from http.client import HTTPConnection
from pathlib import Path
import secrets
import tempfile
import threading
import unittest

from research.portable import create_demo, check


class Portable(unittest.TestCase):
    def test_minimum_without_remote_or_workspace(self):
        check()

    def test_no_unsupported_actions(self):
        password=secrets.token_hex(16)
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaises(ValueError):
                create_demo(Path(folder),password,password)
            with create_demo(Path(folder),password,secrets.token_hex(16)) as server:
                threading.Thread(target=server.serve_forever,daemon=True).start()
                def request(path,method="GET",auth=None,data=None):
                    with closing(HTTPConnection(*server.server_address,timeout=5)) as c:
                        headers={"Content-Type":"application/json"}
                        if auth:
                            headers["Authorization"]=auth
                        c.request(method,path,json.dumps(data or {}) if method=="POST" else None,headers)
                        r=c.getresponse()
                        return r.status,r.read()
                try:
                    self.assertIn(b'data-profile="core"',request("/")[1])
                    token=json.loads(request("/api/v2/login","POST",data={"account":"owner","password":password})[1])["session"]
                    for channel in ("audio","image","video"):
                        self.assertEqual(request("/api/v2/"+channel,"POST",token)[0],503)
                        self.assertEqual(request("/api/v2/"+channel,"POST")[0],403)
                    self.assertEqual(server.vault.feed(),[])
                finally:
                    server.shutdown()
