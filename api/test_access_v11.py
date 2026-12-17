"""Access boundaries tested over actual HTTP with disposable passwords and stores."""
from contextlib import closing
from http.client import HTTPConnection
import json
import os
from pathlib import Path
import secrets
import tempfile
import threading
import unittest
from unittest.mock import patch

from api.secure import create


class Access(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.passwords = {role: secrets.token_hex(12) for role in ("owner", "judge")}
        self.server = create(Path(folder.name) / "cases", secrets.token_bytes(32),
                             secrets.token_hex(16), judge=secrets.token_hex(16), core_only=True)
        self.server.passwords = {k: v.encode() for k, v in self.passwords.items()}
        self.addCleanup(self.server.server_close)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.shutdown)

    def post(self, path, session="", expected=200, **body):
        with closing(HTTPConnection(*self.server.server_address, timeout=8)) as conn:
            conn.request("POST", "/api/v2/" + path, json.dumps(body),
                         {"Content-Type":"application/json", "Authorization":session})
            r = conn.getresponse()
            raw = r.read()
            self.assertEqual(r.status, expected, path)
            if path == "accounts/create":
                self.assertNotIn(str(body.get("password", "NOT_PROVIDED")).encode(), raw)
            return json.loads(raw) if raw else None

    def login(self, role):
        return self.post("login", account=role, password=self.passwords[role])["session"]

    def test_review_is_opt_in_and_session_only(self):
        payload = dict(consent=True, signals=["link_shortener", "money"])
        owner, judge = self.login("owner"), self.login("judge")
        personal = dict(username="local", password=secrets.token_hex(12))
        self.post("accounts/create", owner, 201, **personal)
        user = self.post("login", account="user", **personal)["session"]
        with patch("http.client.HTTPSConnection.request") as remote:
            for session in ("", "Bearer " + self.server.owner.decode(), user):
                self.post("review", session, 403, **payload)
            for mode in ("true", "false"):
                with patch.dict(os.environ, COMPETITION_MODE=mode, UTH_GEMINI_FREE_KEY=secrets.token_hex(24),
                                UTH_GEMINI_FREE_CONFIRMED="0"):
                    self.server.core_only = False
                    for session in (owner, judge):
                        self.assertEqual(self.post("review", session), {"enabled": False})
                        self.post("review", session, 503, **payload)
                    os.environ["UTH_GEMINI_FREE_CONFIRMED"] = "1"
                    self.assertEqual(self.post("review", judge), {"enabled": True})
                    self.post("review", judge, 400, signals=["otp"])
                    self.post("review", owner, 400, consent=1, signals=["money"])
                    self.post("review", judge, 400, consent=True, signals=["link_host", "private text"])
                    self.post("review", owner, 400, **payload, text="private text")
                    self.server.core_only = True
                    self.post("review", owner, 503, **payload)
            remote.assert_not_called()

    def test_review_rejects_untrusted_output_and_keeps_keys_private(self):
        owner, judge = self.login("owner"), self.login("judge")
        self.server.core_only = False
        key = secrets.token_hex(24)
        with patch.dict(os.environ, UTH_GEMINI_FREE_KEY=key, UTH_GEMINI_FREE_CONFIRMED="1"), \
                patch("http.client.HTTPSConnection.request") as send, \
                patch("http.client.HTTPSConnection.getresponse") as response:
            payload = dict(consent=True, signals=["link_userinfo", "otp"])
            result = response.return_value
            result.status = 200
            def answer(value):
                result.read.return_value = json.dumps({"candidates":[{"finishReason":"STOP",
                    "content":{"parts":[{"text":json.dumps(value)}]}}]}).encode()
            answer(["otp", "link_userinfo"])
            self.assertEqual(self.post("review", judge, **payload), {"priority":["otp", "link_userinfo"]})
            args = send.call_args
            self.assertNotIn(key, repr(args.args))
            self.assertNotIn(judge, repr(args))
            self.assertEqual(args.kwargs["headers"]["x-goog-api-key"], key)
            for invalid in (["money"], ["follow this URL"], [], ["otp","otp"]):
                answer(invalid)
                self.post("review", owner, 503, **payload)
            result.status = 302
            self.post("review", owner, 503, **payload)
            self.assertEqual(send.call_count, 6)
            self.post("review", owner, 429, **payload)
            self.assertEqual(send.call_count, 6)

    def test_phantom_is_a_name_not_a_shared_credential(self):
        for mode in ("true", "false"):
            with self.subTest(mode=mode), patch.dict(os.environ, COMPETITION_MODE=mode):
                for role, other in (("judge", "owner"), ("owner", "judge")):
                    reply = self.post("login", account=role, username="phantom",
                                      password=self.passwords[role])
                    self.assertEqual(reply["account"], role)
                    # Both roles may view metrics, but only owner can provision users.
                    self.post("metrics", reply["session"])
                    self.post("accounts/create", reply["session"], 201 if role == "owner" else 403,
                              username="personal_" + mode, password=secrets.token_hex(16))
                    self.post("login", expected=403, account=role, username="phantom",
                              password=self.passwords[other])
                self.post("login", expected=403, account="owner", username="wrong",
                          password=self.passwords["owner"])

    def test_phantom_does_not_bootstrap_a_personal_account(self):
        self.post("login", expected=403, account="user", username="phantom",
                  password=self.passwords["judge"])
        for role in ("judge", "owner"):
            self.post("login", expected=403, account=role, username="phantom", password="phantom")
            self.post("login", expected=403, account=role, username=None, password=self.passwords[role])
            self.assertTrue(self.login(role))  # Older clients send just role and password.

    def test_account_policy_and_isolation(self):
        for mode, alias in (("true", "alpha"), ("false", "bravo")):
            with self.subTest(mode=mode), patch.dict(os.environ, COMPETITION_MODE=mode):
                owner, judge = self.login("owner"), self.login("judge")
                account = dict(username=alias, password=secrets.token_hex(16))
                for ticket in ("", judge, "Bearer " + self.server.owner.decode()):
                    self.post("accounts/create", ticket, 403, **account)
                self.post("accounts/create", owner, 400, **account, role="owner")
                self.post("accounts/create", owner, 201, **account)
                self.post("accounts/create", owner, 409, **account)
                user = self.post("login", account="user", **account)["session"]
                self.post("accounts/create", user, 403, **account)
                self.post("sms", user, body="Chuyển tiền")
                self.post("metrics", user, 403)
                self.assertEqual(self.post("events", owner), [])
                self.assertEqual(self.post("metrics", owner), {})
                self.post("logout", owner, 204)
                self.post("accounts/create", owner, 403, **account)

    def test_invalid_accounts_and_rate(self):
        owner = self.login("owner")
        for name in ("judge", "admin", "owner", "viewer", "a b", "Name", "ab"):
            self.post("accounts/create", owner, 400, username=name, password=secrets.token_hex(8))
        for bad in ("weak", "x"*129, " "*15, False):
            self.post("accounts/create", owner, 400, username="invalid", password=bad)
        self.server.provision_limit.limit = 1
        self.post("accounts/create", owner, 201, username="first", password=secrets.token_hex(9))
        self.post("accounts/create", owner, 429, username="second", password=secrets.token_hex(9))

    def test_suspend_revokes_all_sessions_and_preserves_user_vault(self):
        owner,judge=self.login("owner"),self.login("judge")
        account=dict(username="private",password=secrets.token_hex(12))
        self.post("accounts/create",owner,201,**account)
        a,b=[self.post("login",account="user",**account)["session"] for _ in range(2)]
        case=self.post("sms",a,body="Đọc mã OTP")["id"]
        change=dict(username="private",enabled=False)
        for ticket in (judge,a,""):
            self.post("accounts/status",ticket,403,**change)
        self.post("accounts/status",owner,400,username="judge",enabled=False)
        self.post("accounts/status",owner,400,username="private",enabled=1)
        self.post("accounts/status",owner,404,username="absent",enabled=False)
        self.post("accounts/status",owner,204,**change)
        self.post("login",expected=403,account="user",**account)
        self.post("accounts/status",owner,204,username="private",enabled=True)
        for ticket in (a,b):
            self.post("events",ticket,403)
        fresh=self.post("login",account="user",**account)["session"]
        self.assertEqual(self.post("events",fresh)[0]["id"],case)

    def test_capabilities_core_not_full(self):
        with closing(HTTPConnection(*self.server.server_address,timeout=5)) as c:
            c.request("GET","/api/v2/capabilities")
            response=c.getresponse()
            self.assertEqual(response.status,200)
            data=json.loads(response.read())
            self.assertEqual(set(data),{"profile","modules","zalo"})
            self.assertEqual(data["profile"],"core")
            self.assertEqual(data["modules"]["sms"],"ready")
            for key in ("audio","video","asr","qr","ocr","clamav"):
                self.assertEqual(data["modules"][key],"disabled")

    def test_diagnostics_backend_only_no_send(self):
        owner=self.login("owner")
        judge=self.login("judge")
        self.post("botcheck",judge,403)
        self.post("botcheck",owner,400,role="owner")
        with patch("api.zalo_probe.call",side_effect=AssertionError("network prohibited")) as call:
            self.assertEqual(self.post("botcheck",owner)["diagnostic"],"disabled")
            self.server.core_only=False
            with patch.dict(os.environ,ZALO_BOT_TOKEN=""):
                self.assertEqual(self.post("botcheck",owner)["diagnostic"],"unconfigured")
            call.assert_not_called()
        with patch.dict(os.environ,ZALO_BOT_TOKEN=secrets.token_hex(16)), \
             patch("api.zalo_probe.call",side_effect=[{"id":"fixture"},{"url":"configured"}]) as call:
            data=self.post("botcheck",owner)
            self.assertEqual(data,{"diagnostic":"webhook","state":"off"})
            self.assertEqual([r.args[1] for r in call.call_args_list],["getMe","getWebhookInfo"])

    def test_core_scan_never_uses_full_engine(self):
        judge=self.login("judge")
        with patch("api.guard.clam",side_effect=AssertionError("Core must not call ClamAV")):
            result=self.post("file",judge,base64="aGFybWxlc3M=",filename=".txt")
        self.assertEqual(result["file"]["engines"]["ClamAV"],"unavailable")
        self.assertIn("SCAN_INCOMPLETE",result["evidence"])

    def test_demo_incident_workflow(self):
        for mode in ("true", "false"):
            with self.subTest(mode=mode), patch.dict(os.environ, COMPETITION_MODE=mode):
                owner, judge = self.login("owner"), self.login("judge")
                real = self.post("sms", owner, body="Giữ thông tin", retain=True)["id"]
                demo = self.post("sms", judge, body="Đọc mã OTP")["id"]
                self.post("demo/resolve", owner, 403, id=demo)
                self.post("demo/history", judge, 400, id=real)
                self.post("demo/resolve", judge, 400, id=real)
                self.post("resolve", judge, 403, id=demo)
                self.post("history", judge, 403, id=demo)
                self.post("evidence", judge, 403, id=real)
                self.post("demo/resolve", judge, 400, id=demo, role="owner")
                self.post("demo/resolve", judge, 204, id=demo, status="INVESTIGATING")
                self.post("demo/resolve", judge, 204, id=demo)
                self.assertTrue(self.post("demo/history", judge, id=demo))
                self.assertEqual(self.post("events", judge)[0]["status"], "RESOLVED")
                self.assertTrue(all(e["status"]=="OPEN" for e in self.post("events", owner)))
                self.post("logout", judge, 204)
                self.post("demo/history", judge, 403, id=demo)
