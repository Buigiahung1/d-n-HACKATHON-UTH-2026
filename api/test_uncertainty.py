"""Fail closed for missing, corrupt, disagreeing or low-quality acoustic evidence."""
from types import SimpleNamespace
from unittest.mock import patch
import json
import unittest
import numpy as np
from api.voice import analyze_audio


class Gate(unittest.TestCase):
    def run_clip(self,primary=.1,secondary=.1,seconds=3):
        x=np.tile(np.linspace(-.1,.1,320,dtype="float32"),50*seconds)
        x.reshape(-1,320)[::2] *= .01
        with patch("api.voice.decode",return_value=x),patch("api.voice.score",return_value=primary), \
             patch("api.quality.tree_score",side_effect=secondary if isinstance(secondary,Exception) else None,
                   return_value=secondary),patch("api.voice.whisper") as whisper:
            whisper.return_value.transcribe.return_value=([SimpleNamespace(text="Đọc OTP cho tôi")],None)
            result=analyze_audio(b"sample")
        json.dumps(result,allow_nan=False)
        self.assertEqual(result["contentRisk"],"HIGH_RISK")
        self.assertEqual(result["risk"],"HIGH_RISK")
        return result

    def test_missing_or_invalid_auxiliary(self):
        for bad in (OSError(),float("nan"),1.1):
            r=self.run_clip(secondary=bad)
            self.assertEqual(r["voiceAssessment"],"INSUFFICIENT_DATA")
            self.assertIsNone(r["audio"]["matchedScore"])
            self.assertIn("AUX_UNAVAILABLE",r["audio"]["uncertainty"]["reasons"])

    def test_short_or_disagreement(self):
        for result,reason in [(self.run_clip(seconds=1),"SHORT_AUDIO"),
                              (self.run_clip(secondary=.99),"MODEL_DISAGREEMENT"),
                              (self.run_clip(primary=-.01),"LFCC_UNAVAILABLE")]:
            self.assertTrue(result["audio"]["uncertainty"]["abstained"])
            self.assertIn(reason,result["audio"]["uncertainty"]["reasons"])
            self.assertEqual(result["voiceAssessment"],"INSUFFICIENT_DATA")

    def test_no_identity_claim(self):
        result=self.run_clip()
        self.assertEqual(result["identity"],"UNVERIFIED")
        self.assertFalse(result["audio"]["uncertainty"]["abstained"])
        self.assertFalse(result["audio"]["uncertainty"]["calibrated"])
