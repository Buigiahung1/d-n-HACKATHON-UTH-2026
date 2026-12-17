"""Loopback integration, synthetic credentials only."""
from http.client import HTTPConnection
from pathlib import Path
import json
import os
import secrets
import tempfile
import threading
import unittest
from unittest.mock import patch
from api.secure import create
from api.mobile_users import provision


class MobileAccounts(unittest.TestCase):
    def setUp(self):
        tmp=tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.password=secrets.token_hex(12)
        self.path=Path(tmp.name)/"vault"
        self.judge=secrets.token_hex(16)
        self.owner=secrets.token_hex(16)
        with patch.dict(os.environ,UTH_OWNER_PASSWORD=self.owner,UTH_JUDGE_PASSWORD=self.judge):
            self.server=create(self.path,secrets.token_bytes(32),secrets.token_hex(16),judge=secrets.token_hex(16))
        self.addCleanup(self.server.server_close)
        threading.Thread(target=self.server.serve_forever,daemon=True).start()
        self.addCleanup(self.server.shutdown)
        provision(self.server.accounts.db,"alice",self.password)

    def call(self,path,key="",status=200,**body):
        c=HTTPConnection(*self.server.server_address,timeout=10)
        try:
            c.request("POST","/api/v2/"+path,json.dumps(body),{"Authorization":key,"Content-Type":"application/json"})
            r=c.getresponse()
            raw=r.read()
            self.assertEqual(r.status,status,path)
            return json.loads(raw) if raw else None
        finally:
            c.close()

    def login(self,user="alice"):
        return self.call("login",account="user",username=user,password=self.password)["session"]

    def test_isolation(self):
        provision(self.server.accounts.db,"bravo",self.password)
        a,b=self.login(),self.login("bravo")
        case=self.call("sms",a,body="Đọc OTP cho tôi",conversationId="sample")
        self.assertEqual(case["risk"],"HIGH_RISK")
        self.assertEqual(self.call("events",b),[])
        self.assertEqual(self.call("graph",b)["incidents"],0)
        self.call("forget",b,400,id=case["id"])
        self.assertEqual(self.call("events",self.login())[0]["id"],case["id"])
        self.assertEqual(self.server.vault.feed(),[])
        self.assertEqual(self.server.judge_vault.feed(),[])
        self.call("forget",a,204,id=case["id"])
        self.assertEqual(self.call("events",a),[])

    def test_user_permissions(self):
        self.call("login",status=403,account="user",username="alice",password="wrong")
        key=self.login()
        for path in ("history","evidence","resolve","metrics"):
            self.call(path,key,403,id="test",role="owner")
        self.call("sms",key,403,body="test",retain=True)
        self.call("clear",key,204,conversationId="same")
        self.call("logout",key,204)
        self.call("events",key,403)

    def test_operator_flow(self):
        owner=self.call("login",account="owner",password=self.owner)["session"]
        judge=self.call("login",account="judge",password=self.judge)["session"]
        case=self.call("sms",owner,body="training sample",retain=True)
        self.call("evidence",judge,403,id=case["id"])
        self.assertEqual(len(self.call("evidence",owner,id=case["id"])["sha256"]),64)
        self.call("resolve",owner,204,id=case["id"])
        self.assertEqual(self.call("events",owner)[0]["status"],"RESOLVED")
        self.assertEqual(self.call("events",judge),[])
        self.assertTrue(self.call("history",owner,id=case["id"]))

    def test_user_media_and_context(self):
        from api.test_local_flow import payment_qr
        from api.test_guards import clip
        from unittest.mock import patch
        import base64
        import io
        import numpy as np
        import soundfile as sf
        key=self.login()
        conversation={"conversationId":"a"}
        self.call("sms",key,body="Anh đổi số",**conversation)
        qr=self.call("image",key,base64=base64.b64encode(payment_qr()).decode(),**conversation)
        self.assertEqual(qr["risk"],"HIGH_RISK")
        self.assertIn("QR_CONTENT",qr["evidence"])
        buf=io.BytesIO()
        sf.write(buf,np.random.default_rng(12).normal(0,.03,128000),16000,format="WAV")
        with patch("api.voice.whisper",side_effect=ImportError()):
            audio=self.call("audio",key,base64=base64.b64encode(buf.getvalue()).decode(),**conversation)
        self.assertEqual(len(audio["audio"]["windows"]),2)
        self.assertEqual(audio["identity"],"UNVERIFIED")
        video=self.call("video",key,base64=base64.b64encode(clip()).decode(),filename=".mp4")
        self.assertEqual(video["risk"],"INSUFFICIENT_DATA")
        self.assertEqual(video["video"]["rejected"],{"NO_FACE":12})
        self.call("file",key,base64=base64.b64encode(b"sample").decode(),filename=".txt")
        rows=self.call("events",key)
        self.assertEqual({r["source"] for r in rows},{"sms","image","audio","video","file"})
        self.assertFalse(any(r["saved"] for r in rows))
        self.assertNotIn("sample",json.dumps(rows))
