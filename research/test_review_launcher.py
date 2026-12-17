import os
import unittest
from unittest.mock import patch

from api import verification_review
from research import android_full


class ReviewLauncher(unittest.TestCase):
    def test_free_project_confirmation_before_reading_any_key(self):
        with patch.dict(os.environ, {"GEMINI_API_KEY": "not-a-dedicated-key"}, clear=True), \
                patch.object(android_full, "getpass") as read_key:
            with patch("builtins.input", return_value="no"):
                android_full.configure_free_review()
            read_key.assert_not_called()
            self.assertFalse(verification_review.enabled())
            with patch("builtins.input", return_value="FREE"):
                read_key.return_value = " "
                android_full.configure_free_review()
                self.assertFalse(verification_review.enabled())
                read_key.return_value = "test-only-not-a-real-key"
                android_full.configure_free_review()
                self.assertTrue(verification_review.enabled())
            with patch("builtins.input", return_value=""):
                android_full.configure_free_review()
                self.assertFalse(verification_review.enabled())
