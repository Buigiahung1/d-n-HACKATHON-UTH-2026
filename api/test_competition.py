import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from api.competition import enabled
from api.secure import create
import threading
import json
from http.client import HTTPConnection


class Competition(unittest.TestCase):
    def test_mode(self):
        with tempfile.TemporaryDirectory() as tmp,patch.dict(os.environ,{},clear=True):
            path=Path(tmp)/".env"
            self.assertFalse(enabled(path))
            path.write_text("COMPETITION_MODE=true")
            self.assertTrue(enabled(path))
            os.environ["COMPETITION_MODE"]="false"
            self.assertFalse(enabled(path))

    def test_privileges(self):
        owner,judge,viewer=[os.urandom(24).hex() for _ in range(3)]
        with tempfile.TemporaryDirectory() as tmp:
            key=os.urandom(32)
            for mode in ("false","true"):
                judge=os.urandom(24).hex()
                with patch.dict(os.environ,COMPETITION_MODE=mode),create(Path(tmp)/"cases",key,owner,viewer,judge=judge) as server:
                    threading.Thread(target=server.serve_forever,daemon=True).start()
                    def post(route,token,**obj):
                        conn=HTTPConnection(*server.server_address,timeout=5)
                        conn.request("POST","/api/v2/"+route,json.dumps(obj),{"Authorization":"Bearer "+token,"Content-Type":"application/json"})
                        response=conn.getresponse()
                        result=response.status,response.read()
                        conn.close()
                        return result
                    try:
                        self.assertEqual(post("sms",viewer,body="demo",competition_mode=True)[0],403)
                        self.assertEqual(post("sms",owner,body="meeting")[0],200)
                        status,raw=post("sms",judge,body="gui OTP",competition_mode=True)
                        self.assertEqual(status,200)
                        if status==200:
                            self.assertEqual(json.loads(raw)["risk"],"HIGH_RISK")
                            self.assertEqual({r["id"] for r in json.loads(post("events",judge)[1])}, {json.loads(raw)["id"]})
                            self.assertEqual(post("evidence",judge,id=json.loads(raw)["id"])[0],403)
                            self.assertEqual(post("resolve",judge,id=json.loads(raw)["id"])[0],403)
                            self.assertEqual(post("sms",judge,body="hello",retain=True)[0],403)
                            server.limits.limit=1
                            self.assertEqual(post("sms",judge,body="check")[0],429)
                    finally:
                        server.shutdown()
