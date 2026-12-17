import os
from queue import Queue
from types import SimpleNamespace
import unittest
from unittest.mock import patch

from research.vivo_session import demo_passwords, pairing_sender, pair_bot


class VivoSession(unittest.TestCase):
    def test_explicit_isolated_competition_only(self):
        with patch.dict(os.environ, {}, clear=True):
            credentials = demo_passwords(competition=True)
            self.assertEqual(credentials["judge"], credentials["owner"])
            self.assertEqual(credentials["owner"], b"12345")
            with self.assertRaises(ValueError):
                demo_passwords()

    def test_pairing_scopes_polling_and_cleans_up(self):
        server = SimpleNamespace(zalo_state="off")
        inbox = Queue()
        event = {"event_name": "message.text.received", "message": {
            "text": "UTH-demo", "date": 100000, "chat": {"chat_type": "PRIVATE"},
            "from": {"id": "one-user", "is_bot": False}}}
        observed = []

        def polling(enabled, ready):
            ready()
            observed.append((enabled, server.zalo_state, os.environ.get("ZALO_COMPETITION_IDS")))

        with patch.dict(os.environ, {}, clear=True), patch("research.vivo_session.time.time", return_value=100), \
                patch("research.vivo_session.call", side_effect=[{"id":"demo"}, {"url":""}, event]), \
                patch("research.vivo_session.probe", side_effect=polling):
            pair_bot(server, "test-only", "UTH-demo", inbox)
            self.assertEqual(observed, [(True, "polling", "one-user")])
            self.assertNotIn("ZALO_BOT_TOKEN", os.environ)
            self.assertNotIn("ZALO_COMPETITION_IDS", os.environ)
            self.assertEqual(server.zalo_state, "off")
            self.assertNotIn("test-only", repr(inbox.queue))

    def test_does_not_touch_existing_webhook_or_poll_it(self):
        server = SimpleNamespace(zalo_state="off")
        with patch.dict(os.environ, {}, clear=True), \
                patch("research.vivo_session.call", side_effect=[{"id":"demo"}, {"url":"existing"}]) as api, \
                patch("research.vivo_session.probe") as polling:
            pair_bot(server, "test-only", "UTH-demo", Queue())
            self.assertEqual(api.call_count, 2)
            polling.assert_not_called()
            self.assertEqual(server.zalo_state, "off")

    def test_demo_roles_are_distinct_and_not_inherited(self):
        with patch.dict(os.environ, UTH_USB_DEMO_PIN="58139"):
            roles = demo_passwords()
            self.assertEqual(roles["owner"], b"58139")
            self.assertNotEqual(roles["judge"], roles["owner"])
            self.assertNotIn("UTH_USB_DEMO_PIN", os.environ)
            with self.assertRaises(ValueError):
                demo_passwords()

    def test_only_intentional_private_pairing(self):
        msg = {"chat": {"chat_type": "PRIVATE"}, "from": {"id": "demo-only", "is_bot": False},
               "text": "UTH-abcdef", "date": 100000}
        self.assertEqual(pairing_sender({"message": msg}, "UTH-abcdef", 100000), "demo-only")
        for change in ({"chat":{"chat_type":"GROUP"}}, {"from":{"is_bot": True, "id":"x"}},
                       {"text":"wrong"}, {"date":1}, {"from":{"is_bot":False, "id":"a,b"}}):
            self.assertIsNone(pairing_sender({"message": dict(msg, **change)}, "UTH-abcdef", 100000))
