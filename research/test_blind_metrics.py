"""Arithmetic checks, not a cohort or research measurements."""
import unittest
from research.blind_v3 import CELL, incident_summary, agreement


class BlindMetrics(unittest.TestCase):
    def test_confusion_and_degenerate_intervals(self):
        self.assertEqual(CELL["0","1"],1)
        self.assertEqual(CELL["1","0"],2)
        # Each block: TP, FP, FN, TN.
        report=incident_summary([(3,1,2,4),(3,1,2,4)])
        self.assertEqual(report["precision"]["value"],.75)
        self.assertEqual(report["recall"]["value"],.6)
        self.assertAlmostEqual(report["f1"]["value"],2/3)
        self.assertEqual(report["fpr"]["ci95"],[.2,.2])
        self.assertEqual(report["fnr"]["value"],.4)
        self.assertEqual(report["accuracy"]["value"],.7)

    def test_undefined_is_not_zero(self):
        report=incident_summary([(0,0,0,2),(0,0,0,4)])
        self.assertIsNone(report["recall"]["value"])
        self.assertIsNone(report["precision"]["ci95"])
        self.assertEqual(report["f1"]["valid"],0)
        self.assertIsNone(agreement([("0","0","G001")])["kappa"])
        mixed=incident_summary([(0,0,0,2),(1,0,0,0)])
        self.assertTrue(0 < mixed["recall"]["valid"] < 2000)

    def test_kappa_before_adjudication_and_cluster_count(self):
        ratings=[("0","1","G001"),("1","0","G002")]
        self.assertEqual(agreement(ratings)["kappa"],-1.)
        self.assertIsNone(agreement([("0","0","G001"),("1","1","G001")])["ci95"])
        self.assertEqual(agreement(ratings),agreement(ratings[::-1]))
