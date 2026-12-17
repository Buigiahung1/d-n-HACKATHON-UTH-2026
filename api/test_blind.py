import unittest
from research.blind_v3 import evaluate

class Blind(unittest.TestCase):
    def test_protocol(self):
        rows = [[f"C{i:03}",f"G{i:03}",str(i%2),str(i%2),"",str(i%2)] for i in range(200)]
        self.assertEqual(evaluate(rows)["kappa"],1)
        with self.assertRaises(ValueError):
            evaluate(rows, {"G001"})
        rows[0][3]="1"
        with self.assertRaises(ValueError):
            evaluate(rows)
        rows[0][4]="0"
        self.assertLess(evaluate(rows)["kappa"],1)
        rows[0][0]=rows[1][0]
        with self.assertRaises(ValueError):
            evaluate(rows)
