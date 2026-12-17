import unittest
from unittest.mock import patch
from api.server import assess


class Context(unittest.TestCase):
    @patch("api.server.analyze_message", return_value={"isSpam":False,"riskScore":0.02})
    def test_weak(self, _):
        for text in ("Mã OTP của bạn là 123456, không chia sẻ với ai",
                     "Đã chuyển khoản thành công", "Không bao giờ cung cấp mã OTP"):
            self.assertEqual(assess(text)["risk"], "LOW_RISK")

    def test_mixed(self):
        self.assertEqual(assess("Không chia sẻ OTP, nhưng gửi mã OTP cho tôi")["risk"], "HIGH_RISK")
        self.assertNotEqual(assess("Đã chuyển tiền ngay hôm qua")["risk"], "HIGH_RISK")
