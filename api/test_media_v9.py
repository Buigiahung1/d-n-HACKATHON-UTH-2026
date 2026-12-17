"""Regression tests. Synthetic inputs here are not accuracy measurements."""
import io
import json
import unittest
from unittest.mock import patch, Mock
from types import SimpleNamespace
import numpy as np
import soundfile as sf

from api import video, voice
from api.zalo_v2 import media_reply
from api.test_guards import clip


class AudioWindows(unittest.TestCase):
    def test_coverage(self):
        for n in (8000,64000,64001,128000,128001,480000):
            x = np.zeros(n, dtype=np.float32)
            seen = np.zeros(n,dtype=bool)
            slices = list(voice.windows(x))
            self.assertLessEqual(len(slices),8)
            for start, segment in slices:
                self.assertEqual(len(segment),min(n,64000))
                seen[start:start+len(segment)] = True
            self.assertTrue(seen.all())

    def run_pair(self, transcript="", tail=True):
        with patch.object(voice,"decode",return_value=np.zeros(128000)), \
             patch.object(voice,"_window",side_effect=[([],False,.1,.1),([],tail,.9,.9)]), \
             patch.object(voice,"whisper") as asr:
            asr.return_value.transcribe.return_value=([SimpleNamespace(text=transcript)],None)
            return voice.analyze_audio(b"fixture")

    def test_tail_conflict(self):
        r=self.run_pair()
        self.assertEqual(r["voiceAssessment"],"INSUFFICIENT_DATA")
        self.assertEqual(r["risk"],"REVIEW")
        self.assertIn("AUDIO_TEMPORAL_CONFLICT",r["evidence"])
        self.assertIn("có đoạn nghi",media_reply(r))
        self.assertEqual(r["audio"]["spoofScore"],.1)
        self.assertEqual(r["audio"]["windows"][1]["startMs"],4000)

    def test_otp_remains_high(self):
        r=self.run_pair("Đọc OTP cho tôi")
        self.assertEqual(r["risk"],"HIGH_RISK")
        self.assertEqual(r["identity"],"UNVERIFIED")
        self.assertNotIn("Đọc OTP",json.dumps(r,ensure_ascii=False))

    def test_real_lfcc_silent_tail(self):
        buf=io.BytesIO()
        x=np.random.default_rng(42).normal(0,.03,128000)
        x[64000:]=0
        sf.write(buf,x,16000,format="WAV")
        with patch.object(voice,"whisper",side_effect=ImportError()):
            r=voice.analyze_audio(buf.getvalue())
        json.dumps(r,allow_nan=False)
        self.assertIsNotNone(r["audio"]["matchedScore"])
        self.assertIsNotNone(r["audio"]["spoofScore"])
        self.assertIn("QUIET_AUDIO",r["audio"]["windows"][1]["reasons"])
        self.assertEqual(r["voiceAssessment"],"INSUFFICIENT_DATA")
        self.assertNotEqual(r["risk"],"LOW_RISK")


class VideoDiagnostics(unittest.TestCase):
    def test_real_decoder(self):
        r=video.analyze(clip())
        self.assertEqual(r["risk"],"INSUFFICIENT_DATA")
        self.assertEqual(r["video"]["rejected"],{"NO_FACE":12})

    def test_reasons(self):
        detector=Mock()
        counts={}
        for brightness, number in [(0,1),(128,1),(128,2)]:
            detector.detectMultiScale.return_value=[(0,0,80,80)]*number
            self.assertIsNone(video.crop(np.full((80,80,3),brightness,np.uint8),detector,counts))
        self.assertEqual(counts,dict(LIGHT=1,BLUR=1,MULTIPLE=1))

    def test_missing_model(self):
        with patch.object(video,"sample",return_value=(3,[None]*3)), \
             patch.object(video,"session",side_effect=FileNotFoundError()):
            result=video.analyze(b"fixture")
        self.assertEqual(result["evidence"],["VIDEO_UNAVAILABLE"])
        self.assertEqual(result["risk"],"INSUFFICIENT_DATA")

    def test_invalid_output(self):
        with patch.object(video,"sample",return_value=(3,[np.zeros(1)]*3)), \
             patch.object(video,"session") as engine:
            engine.return_value.run.return_value=[np.array([np.nan,.5,.7])]
            result=video.analyze(b"fixture")
        self.assertEqual(result["evidence"],["VIDEO_INVALID_OUTPUT"])
        self.assertNotIn("medianSpoof",result["video"])
