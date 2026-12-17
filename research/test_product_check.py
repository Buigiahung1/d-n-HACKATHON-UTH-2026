"""A live API must not hide a broken local installation during preflight."""
from contextlib import redirect_stdout
import io
import sys
import unittest
from unittest.mock import patch
from research import product_check


class Startup(unittest.TestCase):
    def test_check_when_soc_running(self):
        with patch.object(sys,"argv",["check","--check"]), \
             patch.object(product_check,"host_ready",return_value=True), \
             patch("api.video.session") as video, \
             patch.object(product_check.guard,"rules") as rules, \
             patch.object(product_check.webbrowser,"open") as browser, \
             redirect_stdout(io.StringIO()):
            self.assertEqual(product_check.main(),0)
            browser.assert_not_called()
            video.assert_called_once()
            rules.assert_called_once()

    def test_do_not_start_second_instance(self):
        with patch.object(sys,"argv",["check","--no-browser"]), \
             patch.object(product_check,"host_ready",return_value=True), \
             patch.object(product_check.webbrowser,"open") as browser, \
             redirect_stdout(io.StringIO()):
            self.assertEqual(product_check.main(),10)
            browser.assert_not_called()

    def test_optional_failure_does_not_leak_paths_or_break_sms(self):
        with patch.object(sys,"argv",["check"]), \
             patch.object(product_check,"host_ready",return_value=False), \
             patch("api.video.session",side_effect=RuntimeError("private-value")), \
             patch.object(product_check.guard,"rules",side_effect=ValueError("private-value")), \
             redirect_stdout(io.StringIO()) as output:
            self.assertEqual(product_check.main(),0)
            self.assertNotIn("private-value",output.getvalue())
            self.assertIn("unavailable",output.getvalue())
