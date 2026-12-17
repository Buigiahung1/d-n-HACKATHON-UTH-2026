import unittest

from research.paired_audio_v9 import summarize


class PairedV11(unittest.TestCase):
    def test_selective_denominators(self):
        r=summarize([(1,1),(1,None),(0,1),(0,0),(0,None)])
        self.assertEqual(r["selective_error"],1/3)
        self.assertEqual(r["coverage_real"],2/3)
        self.assertEqual(r["coverage_fake"],.5)
        self.assertIsNone(summarize([(1,None)])["selective_error"])
