import unittest
from unittest.mock import patch
from api.server import assess, analyze_message


class TestRisk(unittest.TestCase):
    def test_contract(self):
        self.assertEqual(set(analyze_message("A","hello")), set("sender riskScore isSpam threshold model".split()))

    def test_rules(self):
        for msg in ["Gửi mã O.T.P ngay", "gui o\u200btp", "Chuyển tiền gấp"]:
            self.assertEqual(assess(msg)["risk"], "HIGH_RISK")
        self.assertNotEqual(assess("Không cung cấp OTP cho ai")["risk"], "HIGH_RISK")
        self.assertEqual(assess("https://example.invalid")["risk"], "REVIEW")
        self.assertEqual(assess("...")["risk"], "INSUFFICIENT_DATA")

    def test_context(self):
        self.assertEqual(assess("ck ngay", ["Mẹ đổi số"])["risk"], "HIGH_RISK")
        self.assertNotEqual(assess("ck ngay")["risk"], "HIGH_RISK")

    @patch("api.server.analyze_message", side_effect=RuntimeError)
    def test_outage(self, _):
        self.assertEqual(assess("Hẹn gặp ngày mai")["risk"], "INSUFFICIENT_DATA")
