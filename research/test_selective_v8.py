import unittest
import numpy as np
from research.selective_v8 import summarize, reliability


class Selective(unittest.TestCase):
    def test_abstain(self):
        y=np.array([False,True,False,True])
        p=np.array([.1,.9,.51,.49])
        result=summarize(y,p,np.array([False,False,True,True]))
        self.assertEqual(result["all"]["error"],.5)
        self.assertEqual(result["quality"]["coverage"],.5)
        self.assertEqual(result["quality"]["error"],0.)
        self.assertEqual(result["quality"]["positive_capture"],.5)
        self.assertIsNone(summarize(y,p,np.ones(4,bool))["quality"]["error"])

    def test_calibration(self):
        y=np.array([False,True])
        self.assertEqual(reliability(y,y.astype(float))["ece10"],0.)
        self.assertEqual(reliability(y,1-y.astype(float))["brier"],1.)
        self.assertIsNone(summarize(y[:1],np.array([.2]),np.array([False]))["all"]["recall"])
