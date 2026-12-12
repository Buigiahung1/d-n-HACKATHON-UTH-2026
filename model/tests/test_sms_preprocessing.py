import sys
import unittest
from pathlib import Path


sys.path.insert(0, str(Path(__file__).parents[1] / "scripts"))

from sms_preprocessing import preprocess_message  # noqa: E402
from prepare_dataset import split_groups  # noqa: E402


class SmsPreprocessingTests(unittest.TestCase):
    def assert_sensitive_value_masked(self, message: str, raw_value: str) -> None:
        result = preprocess_message(message)
        self.assertNotIn(raw_value, result)
        self.assertTrue(result)

    def test_masks_vietnamese_verification_code_without_dropping_context(self):
        result = preprocess_message("Mã xác nhận của bạn là 123456")
        self.assertNotIn("123456", result)
        self.assertIn("Mã xác nhận của bạn là", result)

    def test_masks_english_verification_code(self):
        self.assert_sensitive_value_masked(
            "Your verification code is 123456", "123456"
        )

    def test_masks_otp_and_preserves_negation(self):
        result = preprocess_message("Không gửi OTP 123456 cho bất kỳ ai")
        self.assertNotIn("123456", result)
        self.assertIn("Không gửi OTP", result)
        self.assertIn("không", result.lower())

    def test_masks_phone_account_email_and_sensitive_url_query(self):
        result = preprocess_message(
            "Gọi 0912345678, chuyển vào STK 123456789012, email a@example.com "
            "https://example.com/verify?token=secret123&phone=0912345678"
        )
        for raw_value in ("0912345678", "123456789012", "a@example.com", "secret123"):
            self.assertNotIn(raw_value, result)
        self.assertIn("[PHONE]", result)
        self.assertIn("[BANK_ACC]", result)
        self.assertIn("[EMAIL]", result)
        self.assertIn("[URL_PARAM]", result)

    def test_masks_standalone_long_numeric_identifier(self):
        result = preprocess_message("0381000477878 Ngân hàng vietcombank")
        self.assertNotIn("0381000477878", result)
        self.assertIn("[NUMBER]", result)

    def test_stratified_group_split_distributes_groups_per_label(self):
        rows = []
        groups = {}
        for label in (0, 1):
            for group_number, size in enumerate((8, 7, 6, 5, 4, 3)):
                group_id = f"g-{label}-{group_number}"
                members = []
                for _ in range(size):
                    members.append(len(rows))
                    rows.append({"label": label})
                groups[group_id] = members

        assignment, diagnostics = split_groups(rows, groups, seed=42)

        self.assertEqual(assignment, split_groups(rows, groups, seed=42)[0])
        self.assertEqual(diagnostics["method"], "randomized_greedy_stratified_group")
        for label in (0, 1):
            label_groups = [
                group_id
                for group_id in groups
                if group_id.startswith(f"g-{label}-")
            ]
            self.assertEqual(
                {assignment[group_id] for group_id in label_groups},
                {"train", "validation", "test"},
            )


if __name__ == "__main__":
    unittest.main()
