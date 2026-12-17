"""Arithmetic and scope tests only. No network and no biometric content."""
import unittest
from research.swan_eval import decision_summary, targets


class SwanStudy(unittest.TestCase):
    def test_disagreement_is_not_a_negative(self):
        r=decision_summary([False,False,True,True],[.1,None,.9,.3],[True,False,False,True])
        self.assertEqual(r["scored"],3)
        self.assertEqual(r["auc_scored"],1.)
        self.assertEqual(r["decided"],2)
        self.assertEqual(r["coverage"],.5)
        self.assertEqual(r["fn"],1)
        self.assertEqual(r["positive_capture"],0)
        self.assertEqual(r["selective_error"],.5)

    def test_all_rejected(self):
        r=decision_summary([False,True],[None,None],[False,False])
        self.assertIsNone(r["auc_scored"])
        self.assertIsNone(r["selective_error"])
        self.assertIsNone(r["fpr"])
        with self.assertRaises(ValueError):
            decision_summary([False],[None],[True])

    def test_allowlisted_paths(self):
        with self.assertRaises(ValueError):
            targets(b'<video src="https://other.invalid/no.mp4">')
