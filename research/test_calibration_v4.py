import unittest
import numpy as np
from research.calibration_v4 import reliability, calibrate
from research.calibration_balanced_v4 import folds


class CalibrationTest(unittest.TestCase):
    def test_four_spoof_speakers(self):
        labels=np.array([1,0]*4+[0,0])
        speakers=np.repeat(np.arange(5),2)
        seen=np.zeros(len(labels))
        for train,held in folds(labels,speakers):
            self.assertFalse(set(speakers[train]) & set(speakers[held]))
            self.assertEqual(sum(labels[held]),1)
            seen+=held
        np.testing.assert_array_equal(seen,np.ones(len(labels)))
        with self.assertRaises(ValueError):
            list(folds(labels[2:],speakers[2:]))

    def test_boundary_bins(self):
        self.assertEqual(reliability(np.array([0,1]),np.array([0.,1.]))["ece10"],0.)
        self.assertAlmostEqual(reliability(np.array([0,1]),np.array([.2,.8]))["ece10"],.2)
        with self.assertRaises(ValueError):
            reliability(np.array([0,1]),np.array([0.,np.nan]))

    def test_other_conditions_cannot_affect_clean(self):
        labels = np.tile([0,1],10)
        speakers = np.repeat(np.arange(10),2)
        raw = np.column_stack([.1+.8*labels,.3+.4*labels])
        p = calibrate(labels,speakers,raw)
        raw[:,1] = 0.
        np.testing.assert_allclose(calibrate(labels,speakers,raw)[:,0],p[:,0])
