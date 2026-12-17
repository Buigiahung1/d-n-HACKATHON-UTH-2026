import base64
import json
import os
import sqlite3
import tempfile
import threading
import unittest
from http.client import HTTPConnection
from pathlib import Path
from api.secure import create
from api.vault import Vault


class Security(unittest.TestCase):
    def test_http(self):
        owner,viewer = os.urandom(24).hex(),os.urandom(24).hex()
        with tempfile.TemporaryDirectory() as tmp, create(Path(tmp)/"db",os.urandom(32),owner,viewer) as s:
            threading.Thread(target=s.serve_forever,daemon=True).start()
            def call(path,data,token=owner):
                conn = HTTPConnection(*s.server_address,timeout=45)
                conn.request("POST","/api/v2/"+path,json.dumps(data),{"Authorization":"Bearer "+token,"Content-Type":"application/json"})
                r = conn.getresponse()
                result = r.status,r.read()
                conn.close()
                return result
            try:
                self.assertEqual(call("events",{},"")[0],403)
                self.assertEqual(call("sms",dict(body="O.T.P 123456",retain=True))[0],422)
                text = "fixture transfer request"
                code,raw = call("sms",dict(body=text,retain=True))
                self.assertEqual(code,200)
                param = {"id":json.loads(raw)["id"]}
                self.assertNotIn(text.encode(),call("events",{},viewer)[1])
                self.assertEqual(call("evidence",param,viewer)[0],403)
                self.assertEqual(call("resolve",param,viewer)[0],403)
                self.assertEqual(base64.b64decode(json.loads(call("evidence",param)[1])["base64"]),text.encode())
                self.assertEqual(call("resolve",param)[0],204)
                self.assertEqual(call("events",{})[1].count(b"RESOLVED"),1)
                self.assertNotIn(text.encode(),(Path(tmp)/"db").read_bytes())
                self.assertEqual(call("zalo",{})[0],403)
                self.assertEqual(call("image",{"base64":"!!!"})[0],400)
                from api.voice import ROOT
                if (ROOT/"VoiceSpoof-VN.zip").exists():
                    import zipfile
                    manifest = json.loads((ROOT/"voice-study.json").read_text())["manifest"]
                    utterance = next(r[0] for r in manifest if r[4]=="dev" and r[3]=="bonafide")
                    with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as archive:
                        sample = archive.read("LA/ASVspoof2019_LA_train/flac/"+utterance+".flac")
                    status,payload = call("audio",{"base64":base64.b64encode(sample).decode()})
                    self.assertEqual(status,200)
                    self.assertNotIn("LFCC_UNAVAILABLE",json.loads(payload)["evidence"])
                    self.assertNotIn("NO_TRANSCRIPT",json.loads(payload)["evidence"])
                    self.assertNotIn("transcript",json.loads(payload))
                    self.assertFalse(json.loads(call("events",{})[1])[0]["saved"])
            finally:
                s.shutdown()

    def test_ttl_and_tamper(self):
        now = [0]
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/"db"
            v = Vault(path,os.urandom(32),lambda:now[0])
            key = v.add("sms",dict(risk="REVIEW",evidence=[]),b"private")
            db = sqlite3.connect(path)
            db.execute("UPDATE cases SET status='RESOLVED'")
            db.commit()
            with self.assertRaises(ValueError):
                v.feed()
            db.execute("UPDATE cases SET status='OPEN'")
            db.commit()
            db.close()
            now[0]+=86401
            self.assertEqual(v.feed(),[])
            with self.assertRaises(KeyError):
                v.read(key)
            db = sqlite3.connect(path)
            db.execute("UPDATE audit SET entry='changed'")
            db.commit()
            db.close()
            with self.assertRaises(ValueError):
                v.feed()

    def test_qr(self):
        import cv2
        from api.media import analyze_image
        qr = cv2.QRCodeEncoder_create().encode("https://example.invalid")
        png = cv2.imencode(".png",cv2.resize(qr,None,fx=10,fy=10,interpolation=cv2.INTER_NEAREST))[1]
        self.assertIn("QR_CONTENT",analyze_image(png.tobytes())["evidence"])

    def test_vietnamese_ocr(self):
        from api.media import analyze_image
        from PIL import Image,ImageDraw,ImageFont
        import io
        font = Path("C:/Windows/Fonts/arial.ttf")
        if not font.exists():
            self.skipTest("Windows font unavailable")
        image = Image.new("RGB",(960,140),"white")
        ImageDraw.Draw(image).text((30,20),"Gửi mã OTP ngay",font=ImageFont.truetype(str(font),64),fill="black")
        buf = io.BytesIO()
        image.save(buf,format="PNG")
        result = analyze_image(buf.getvalue())
        self.assertIn("OCR_TEXT",result["evidence"])
        self.assertEqual(result["risk"],"HIGH_RISK")
