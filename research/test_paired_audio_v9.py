import tempfile
import unittest
from pathlib import Path
import numpy as np
import soundfile as sf
from research.paired_audio_v9 import summarize, evaluate


class Metrics(unittest.TestCase):
    def test_rejections(self):
        r=summarize([(1,1),(1,None),(0,None)])
        self.assertAlmostEqual(r["coverage"],1/3)
        self.assertEqual(r["positive_capture"],.5)
        self.assertEqual(r["recall_decided"],1)
        self.assertIsNone(r["fpr_decided"])

    def test_real_pipeline_and_duplicates(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            rng=np.random.default_rng(45)
            for name in ("real","fake"):
                (root/name).mkdir()
                sf.write(root/name/"x.wav",rng.normal(0,.03,80000),16000)
            r=evaluate(root)
            self.assertEqual(r["v9_consensus"]["n"],2)
            (root/"fake/y.wav").write_bytes((root/"real/x.wav").read_bytes())
            with self.assertRaisesRegex(ValueError,"Duplicate"):
                evaluate(root)
