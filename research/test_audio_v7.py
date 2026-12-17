"""Fast signal and cluster tests with generated arrays, never speech data."""
import unittest
import numpy as np
from api.voice import lfcc
from research.features_v7 import extract
from research.routed_v7 import rate_ci


class AudioV7(unittest.TestCase):
    def test_fixed_width_and_lfcc(self):
        rng = np.random.default_rng(501)
        for n in (8000,64000,70000):
            x = rng.normal(size=n).astype("float32")
            result = extract(x)
            self.assertEqual(result.shape,(164,))
            np.testing.assert_allclose(result[:60],lfcc(x))
            np.testing.assert_array_equal(result,extract(x[:64000]))
            self.assertTrue(np.isfinite(result).all())

    def test_quiet_windows(self):
        self.assertTrue(np.isfinite(extract(np.zeros(8000))).all())

    def test_recall_and_fpr_direction(self):
        y = np.array([False,True,False,True])
        groups = np.array([0,0,1,1])
        result = rate_ci(groups,y,(~y).astype(float),y.astype(float))
        self.assertEqual(result["recall"]["ci95"],[1.,1.])
        self.assertEqual(result["fpr"]["ci95"],[-1.,-1.])
