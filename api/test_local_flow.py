"""Loopback channel integration. Only transport is substituted, never model scores."""
import base64
from http.client import HTTPConnection
import io
import json
import os
from pathlib import Path
import queue
import tempfile
import threading
import time
import unittest
from unittest.mock import patch

from api.secure import create
from api.zalo_v2 import Bot


def payment_qr():
    import cv2
    # Non-urgent so the QR alone is not already HIGH_RISK.
    qr = cv2.QRCodeEncoder_create().encode("chuyen khoan")
    padded = cv2.copyMakeBorder(qr,5,5,5,5,cv2.BORDER_CONSTANT,value=255)
    ok, buf = cv2.imencode(".png",cv2.resize(padded,None,fx=10,fy=10,interpolation=cv2.INTER_NEAREST))
    if not ok:
        raise ValueError("QR generation failed")
    return buf.tobytes()


class LocalFlow(unittest.TestCase):
    def test_zalo_voice_local_models(self):
        import zipfile
        from api.voice import ROOT
        # Previously seen VN dev clip, not a test corpus. No transcript is logged.
        manifest=json.loads((ROOT/"voice-study.json").read_text())["manifest"]
        key=next(row[0] for row in manifest if row[4]=="dev")
        with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as source:
            clip=source.read(f"LA/ASVspoof2019_LA_train/flac/{key}.flac")
        records=[]
        replies=queue.Queue()
        bot=Bot("fixture-only",lambda _,reply:replies.put(reply) or True,
                hosts={"fixture.zadn.vn"},record=lambda _,r:records.append(r))
        worker=threading.Thread(target=bot.run,daemon=True)
        worker.start()
        try:
            with patch("api.zalo_v2.build_opener") as opener:
                opener.return_value.open.return_value=io.BytesIO(clip)
                for kind in ("text","voice"):
                    msg={"from":{"id":"demo","is_bot":False},"message_id":kind,
                         "chat":{"id":"demo","chat_type":"PRIVATE"},"date":int(time.time()*1000),
                         "text":"/check media","voice_url":"https://fixture.zadn.vn/placeholder"}
                    self.assertEqual(bot.accept(bot.secret,dict(event_name="message."+kind+".received",message=msg)),200)
                    reply=replies.get(timeout=45)
            self.assertEqual(len(records),1)
            self.assertIsNotNone(records[0]["audio"]["spoofScore"])
            self.assertIsNotNone(records[0]["audio"]["matchedScore"])
            self.assertNotIn("transcript",records[0])
            self.assertIn("Giọng:",reply)
            self.assertIn("Nội dung:",reply)
            self.assertIn("Chưa xác minh danh tính",reply)
        finally:
            bot.stop()
            worker.join(timeout=3)

    def test_consent_qr_vault_and_judge_isolation(self):
        owner, judge = (os.urandom(24).hex() for _ in range(2))
        replies = queue.Queue()
        with tempfile.TemporaryDirectory() as tmp, create(
                Path(tmp)/"db",os.urandom(32),owner,judge=judge) as server:
            secret = os.urandom(24).hex()
            server.bot = Bot(secret,lambda _,reply: replies.put(reply) or True,
                             hosts={"fixture.zadn.vn"},allowed={"fixture"},
                             record=lambda kind,r: server.vault.add("zalo:"+kind,r))
            worker = threading.Thread(target=server.bot.run,daemon=True)
            worker.start()
            threading.Thread(target=server.serve_forever,daemon=True).start()

            def post(path, account, **body):
                headers = {"Content-Type":"application/json"}
                if path=="zalo":
                    headers["X-Bot-Api-Secret-Token"]=secret
                else:
                    headers["Authorization"]="Bearer "+account
                conn = HTTPConnection(*server.server_address,timeout=20)
                try:
                    conn.request("POST","/api/v2/"+path,json.dumps(body),headers)
                    response = conn.getresponse()
                    return response.status,json.loads(response.read() or b"null")
                finally:
                    conn.close()

            def submit(mid,text=None):
                kind = "text" if text else "image"
                message = {"from":{"id":"fixture","is_bot":False},
                           "chat":{"chat_type":"PRIVATE","id":"fixture"},
                           "message_id":mid,"date":int(time.time()*1000)}
                if text:
                    message["text"]="/check "+text
                else:
                    message["photo_url"]="https://fixture.zadn.vn/placeholder"
                return post("zalo",None,event_name="message."+kind+".received",message=message)[0]

            try:
                raw = payment_qr()
                with patch("api.zalo_v2.build_opener") as opener:
                    opener.return_value.open.return_value = io.BytesIO(raw)
                    self.assertEqual(submit("1"),204)
                    opener.assert_not_called()
                    for mid,text in (("2","doi so"),("3","media"),("4",None)):
                        self.assertEqual(submit(mid,text),200)
                        reply = replies.get(timeout=20)
                    self.assertTrue(reply.startswith("HIGH_RISK"))
                    self.assertEqual(submit("4"),204)
                    opener.return_value.open.assert_called_once()
                rows = post("events",owner)[1]
                self.assertEqual(len(rows),2)
                self.assertEqual(rows[0]["source"],"zalo:image")
                self.assertTrue({"CONTACT_CHANGE","QR_CONTENT","TRANSFER"} <= set(rows[0]["codes"].split(",")))
                self.assertFalse(any(r["saved"] for r in rows))
                self.assertEqual(post("events",judge)[1],[])
                encoded = base64.b64encode(raw).decode()
                def scan(key):
                    return post("image",judge,base64=encoded,conversationId=key)[1]["risk"]
                self.assertEqual(post("sms",judge,body="doi so",conversationId="a")[0],200)
                self.assertNotEqual(scan("other"),"HIGH_RISK")
                self.assertEqual(scan("a"),"HIGH_RISK")
                self.assertEqual(post("clear",judge,conversationId="a")[0],204)
                self.assertNotEqual(scan("a"),"HIGH_RISK")
            finally:
                server.shutdown()
                server.bot.stop()
                worker.join(timeout=3)
                self.assertFalse(worker.is_alive())
