import json
import os
import tempfile
import threading
import unittest
from http.client import HTTPConnection
from pathlib import Path
from unittest.mock import patch

from api.campaign import Campaigns
from api.secure import create
from api.server import assess


class V3(unittest.TestCase):
    def test_demo_polling(self):
        from api.zalo_probe import probe
        from unittest.mock import Mock
        ready,record=Mock(),Mock()
        with patch.dict(os.environ,{"ZALO_BOT_TOKEN":"fixture","ZALO_COMPETITION_IDS":"demo"}), \
             patch("api.zalo_probe.call") as call, patch("api.zalo_probe.Bot") as bot, \
             patch("api.zalo_probe.time.sleep"):
            call.side_effect=[{"id":1},{"url":"configured"}]
            self.assertEqual(probe(True,ready,record)[1],2)
            bot.assert_not_called()
            call.side_effect=[{"id":1},{"url":""},{"message":{}},TimeoutError,TimeoutError,TimeoutError]
            self.assertEqual(probe(True,ready,record)[1],2)
            ready.assert_called_once()
            self.assertIs(bot.call_args.kwargs["record"],record)
            self.assertEqual(bot.call_args.kwargs["allowed"],{"demo"})
            bot.return_value.accept.assert_called_once()

    def test_campaign(self):
        now = [0]
        engine = Campaigns(lambda: now[0])
        def submit(key, text):
            return engine.update(key, text, assess(text))
        for body in ("Anh mới đổi số điện thoại.", "Điện thoại anh đang hư mic.",
                     "Anh cần chuyển gấp 5 triệu.", "Em chuyển vào tài khoản bạn anh nhé."):
            result = submit("a", body)
        self.assertEqual(result["risk"], "HIGH_RISK")
        self.assertTrue({"CONTACT_CHANGE","AVOID_VERIFY","NEW_PAYEE","TRANSFER","URGENCY"} <= set(result["evidence"]))
        self.assertNotIn("triệu", repr(engine.entries))
        self.assertNotEqual(submit("b","ck ngay")["risk"], "HIGH_RISK")
        engine.clear("a")
        self.assertNotEqual(submit("a","ck ngay")["risk"], "HIGH_RISK")
        submit("a","doi so")
        now[0] = 301
        self.assertNotEqual(submit("a","ck ngay")["risk"], "HIGH_RISK")

    def test_session(self):
        passwords = {role:os.urandom(18).hex() for role in ("owner","judge")}
        env = {"UTH_"+role.upper()+"_PASSWORD":secret for role,secret in passwords.items()}
        with tempfile.TemporaryDirectory() as tmp, patch.dict(os.environ,env), create(
                Path(tmp)/"db",os.urandom(32),os.urandom(24).hex(),judge=os.urandom(24).hex()) as server:
            threading.Thread(target=server.serve_forever,daemon=True).start()
            def post(path,session="",**payload):
                conn=HTTPConnection(*server.server_address,timeout=10)
                try:
                    conn.request("POST","/api/v2/"+path,json.dumps(payload),
                                 {"Content-Type":"application/json","Authorization":session})
                    response=conn.getresponse()
                    return response.status,json.loads(response.read() or b"null")
                finally:
                    conn.close()
            try:
                conn=HTTPConnection(*server.server_address,timeout=5)
                conn.request("GET","/api/v2/health")
                response=conn.getresponse()
                self.assertEqual(response.status,200)
                self.assertEqual(json.loads(response.read()),{"api":"ready","zalo":"off"})
                conn.close()
                self.assertEqual(post("login",account="owner",password=passwords["judge"])[0],403)
                sessions={role:post("login",account=role,password=secret)[1]["session"]
                          for role,secret in passwords.items()}
                owner,judge=sessions["owner"],sessions["judge"]
                self.assertEqual(post("sms",owner,body="mat khau demo",retain=True)[0],422)
                key=post("sms",owner,body="hello")[1]["id"]
                self.assertEqual(post("events",judge)[1],[])
                self.assertEqual(post("resolve",judge,id=key,role="owner")[0],403)
                for status in ("INVESTIGATING","DISMISSED"):
                    self.assertEqual(post("resolve",owner,id=key,status=status)[0],204)
                    self.assertEqual(post("events",owner)[1][0]["status"],status)
                self.assertEqual(post("resolve",owner,id=key)[0],400)
                self.assertEqual(post("history",judge,id=key)[0],403)
                status,history=post("history",owner,id=key)
                self.assertEqual(status,200)
                self.assertEqual([e["operation"] for e in history],["create","investigating","dismissed"])
                self.assertTrue(all(set(e)=={"operation","time"} for e in history))
                self.assertEqual(post("metrics",judge)[1],{})
                self.assertEqual(post("sms",judge,body="hello",callback="verified")[0],400)
                conflict=post("sms",judge,body="chuyen khoan",callback="mismatch")[1]
                self.assertEqual(conflict["risk"],"HIGH_RISK")
                self.assertIn("CALLBACK_MISMATCH",conflict["evidence"])
                self.assertEqual(post("sms",judge,body="chuyen khoan ngay",callback="match")[1]["risk"],"HIGH_RISK")
                self.assertNotEqual(post("sms",judge,body="hello",callback="unreachable")[1]["risk"],"LOW_RISK")
                metrics=post("metrics",owner)[1]["sms"]
                self.assertEqual((metrics["n"],metrics["errors"]),(2,1))
                self.assertGreaterEqual(metrics["p95Ms"],metrics["p50Ms"])
                self.assertGreater(metrics["p95Ms"],0)
                self.assertEqual(post("sms",judge,body="doi so",conversationId="a")[0],200)
                self.assertEqual(post("sms",judge,body="ck ngay",conversationId="a")[1]["risk"],"HIGH_RISK")
                self.assertEqual(post("clear",judge,conversationId="a")[0],204)
                self.assertNotEqual(post("sms",judge,body="ck ngay",conversationId="a")[1]["risk"],"HIGH_RISK")
                self.assertEqual(post("logout",judge)[0],204)
                self.assertEqual(post("events",judge)[0],403)
                self.assertEqual(post("events",owner)[0],200)
            finally:
                server.shutdown()
