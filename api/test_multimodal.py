import unittest
from types import SimpleNamespace
from unittest.mock import patch

import cv2
import numpy as np

from api.campaign import Campaigns, apply_callback
from api.media import analyze_image
from api.server import assess
from api.voice import analyze_audio


def qr_image(text):
    qr = cv2.QRCodeEncoder_create().encode(text)
    qr = cv2.copyMakeBorder(qr,5,5,5,5,cv2.BORDER_CONSTANT,value=255)
    image = cv2.resize(qr,None,fx=8,fy=8,interpolation=cv2.INTER_NEAREST)
    return cv2.imencode(".png",image)[1].tobytes()


class Multimodal(unittest.TestCase):
    def test_qr_then_sms(self):
        engine = Campaigns()
        pending = engine.snapshot("case")
        image = analyze_image(qr_image("Anh doi so dien thoai"))
        engine.merge_media("case",pending,image)
        result = engine.update("case","chuyen khoan",assess("chuyen khoan"))
        self.assertEqual(result["risk"],"HIGH_RISK")
        self.assertIn("CONTACT_CHANGE",result["evidence"])
        self.assertNotIn("dien thoai",repr(engine.entries))

    def test_transcript_context_survives_voice_abstention(self):
        engine = Campaigns()
        pending = engine.snapshot("case")
        with patch("api.voice.decode",return_value=np.zeros(32000)), patch("api.voice.whisper") as asr:
            asr.return_value.transcribe.return_value=([SimpleNamespace(text="Anh hong mic")],None)
            voice = analyze_audio(b"fixture")
        self.assertEqual(voice["voiceAssessment"],"INSUFFICIENT_DATA")
        self.assertNotIn("hong mic",repr(voice))
        engine.merge_media("case",pending,voice)
        self.assertEqual(engine.update("case","chuyen tien",assess("chuyen tien"))["risk"],"HIGH_RISK")

    def test_warning_receipt_and_stale_results(self):
        for body in ("Đừng bao giờ chuyển khoản", "Vừa chuyển khoản thành công", "Không nên ck cho ai"):
            engine = Campaigns()
            engine.update("case","Anh đổi số",assess("Anh đổi số"))
            self.assertNotEqual(engine.update("case",body,assess(body))["risk"],"HIGH_RISK")
        pending = engine.snapshot("case")
        engine.clear("case")
        engine.merge_media("case",pending,{"evidence":["CONTACT_CHANGE"]})
        self.assertNotEqual(engine.update("case","chuyen tien",assess("chuyen tien"))["risk"],"HIGH_RISK")

    def test_mismatch_for_amount_request(self):
        body = "Em chuyển 5 triệu nhé"
        result = Campaigns().update("case",body,assess(body))
        apply_callback(result,"mismatch")
        self.assertEqual(result["risk"],"HIGH_RISK")
        self.assertIn("TRANSFER",result["evidence"])
