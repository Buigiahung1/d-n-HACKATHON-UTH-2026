import io
import json
import unittest
from unittest.mock import patch

import numpy as np
import soundfile as sf

from api import video, voice


class SafetyV11(unittest.TestCase):
    def test_passive_check_never_confirms_liveness(self):
        frame = np.zeros((224,224,3), dtype=np.uint8)
        self.assertEqual(video.temporal_check([frame]*2), "INSUFFICIENT")
        self.assertEqual(video.temporal_check([frame]*4), "STATIC")
        self.assertEqual(video.temporal_check([frame, frame+1, frame]), "UNVERIFIED")
        self.assertEqual(self.video_case([np.full((3,1),.8,np.float32)])["video"]["liveness"], "STATIC")

    def video_case(self, output=None, error=None):
        faces=[np.zeros((224,224,3),dtype=np.uint8)]*3
        with patch.object(video,"sample",return_value=(3,faces)), patch.object(video,"session") as engine:
            engine.return_value.run.return_value=output
            engine.return_value.run.side_effect=error
            result=video.analyze(b"fixture")
        json.dumps(result,allow_nan=False)
        return result

    def test_bad_output_contract(self):
        for result in ([],[None],[np.zeros((1,3))],[np.zeros((3,1),dtype=int)],
                       [np.full((3,1),np.nan)],[np.full((3,1),1.1)]):
            with self.subTest(shape=str(type(result))):
                r=self.video_case(result)
                self.assertEqual(r["evidence"],["VIDEO_INVALID_OUTPUT"])
                self.assertNotIn("medianSpoof",r["video"])

    def test_inference_failure_does_not_leak(self):
        r=self.video_case(error=RuntimeError("private-path"))
        self.assertEqual(r["risk"],"INSUFFICIENT_DATA")
        self.assertEqual(r["evidence"],["VIDEO_UNAVAILABLE"])
        self.assertNotIn("private-path",json.dumps(r))

    def test_signal_and_conflict(self):
        r=self.video_case([np.full((3,1),.2,np.float32)])
        self.assertEqual(r["risk"],"REVIEW")
        r=self.video_case([np.array([[.1],[.5],[.9]],np.float32)])
        self.assertEqual(r["evidence"],["VIDEO_DISAGREEMENT"])

    def test_stereo_before_downmix(self):
        x=np.linspace(-.1,.1,16000,dtype=np.float32)
        for level in (0.,3.):
            buf=io.BytesIO()
            sf.write(buf,np.stack([x+level,x-level],axis=1),16000,format="WAV",subtype="FLOAT")
            if level:
                with self.assertRaises(ValueError):
                    voice.decode(buf.getvalue())
            else:
                np.testing.assert_allclose(voice.decode(buf.getvalue()),x)

    def test_acoustic_shape_and_finite(self):
        for x in (np.zeros((16000,2)),np.full(16000,np.nan)):
            with self.assertRaises(ValueError):
                voice.acoustic(x)
