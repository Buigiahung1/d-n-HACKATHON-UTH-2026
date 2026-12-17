import json
import unittest
from unittest.mock import patch

from api.campaign import Campaigns
from api.server import assess
from api import media


class FusionV11(unittest.TestCase):
    def text(self,text,history=()):
        return assess(text,history,prediction={"isSpam":False})

    def test_url_is_not_an_instruction(self):
        engine=Campaigns()
        engine.update("a","Tôi đổi số",self.text("Tôi đổi số"))
        for body in ("Thông tin https://example.invalid/ck", "ck.invalid", "https://example.invalid/gui-otp"):
            with self.subTest(body=body), patch("socket.getaddrinfo",side_effect=AssertionError):
                r=engine.update("a",body,self.text(body))
                self.assertEqual(r["risk"],"REVIEW")
                self.assertIn("LINK_UNVERIFIED",r["evidence"])
                self.assertFalse(set(r["evidence"]) & {"TRANSFER","OTP_REQUEST"})
                self.assertNotIn("invalid",json.dumps(r))
        body="https://example.invalid/ Kèm theo: gửi OTP cho tôi"
        self.assertEqual(self.text(body)["risk"],"HIGH_RISK")

    def test_date_and_negative_history(self):
        self.assertNotEqual(self.text("Chuyển khoản ngày mai")["risk"],"HIGH_RISK")
        self.assertEqual(self.text("Chuyển khoản ngay")["risk"],"HIGH_RISK")
        self.assertNotEqual(self.text("Chuyển khoản",["Tôi không đổi số"])["risk"],"HIGH_RISK")
        self.assertEqual(self.text("Chuyển khoản",["Tôi đổi số"])["risk"],"HIGH_RISK")

    def test_separate_channels(self):
        with patch("api.server.analyze_message",return_value={"isSpam":False}):
            r=media.combine_image("https://ck.invalid/path","Không chuyển khoản cho người lạ")
            self.assertEqual(r["risk"],"REVIEW")
            self.assertFalse("TRANSFER" in r["evidence"])
            self.assertTrue({"QR_CONTENT","OCR_TEXT","WARNING"}<=set(r["evidence"]))
            self.assertEqual(media.combine_image("","")["risk"],"INSUFFICIENT_DATA")
            self.assertEqual(media.combine_image("","Xin chào")["risk"],"INSUFFICIENT_DATA")
            self.assertEqual(media.combine_image("Không gửi OTP","Gửi OTP cho tôi")["risk"],"HIGH_RISK")
            self.assertNotIn("OTP_REQUEST",media.combine_image("Gửi mã O","T.P")["evidence"])

    def test_unrelated_and_spam_only(self):
        self.assertEqual(self.text("Hẹn gặp bạn ngày mai")["risk"],"LOW_RISK")
        self.assertEqual(self.text("Đã chuyển khoản thành công")["risk"],"LOW_RISK")
        self.assertEqual(self.text("Đừng cung cấp OTP")["risk"],"LOW_RISK")
        r=assess("Khuyến mãi",prediction={"isSpam":True})
        self.assertEqual(r["risk"],"REVIEW")
        self.assertIn("tin rác",r["action"])
        self.assertNotIn("Dừng giao dịch",r["action"])
        receipt=assess("Đã chuyển khoản thành công",prediction={"isSpam":True})
        self.assertIn("tin rác",receipt["action"])
        self.assertNotIn("TRANSFER",receipt["evidence"])
