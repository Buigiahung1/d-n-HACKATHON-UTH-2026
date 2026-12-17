"""Small, anonymous unit fixtures. No labelled study or generated 200 cases."""
from pathlib import Path
from tempfile import TemporaryDirectory
import json
import unittest
from research.blind_workbooks import assignments, arbitration


class Arbitration(unittest.TestCase):
    def setUp(self):
        self.rows=[row+("G100","Có","Có","","1") for row in list(assignments())[:2]]
        self.ratings={("C001","A"):"0",("C001","B"):"1",("C002","A"):"0",("C002","B"):"0"}

    def test_conflict_is_blinded_and_lock_is_immutable(self):
        with TemporaryDirectory() as folder:
            marker=Path(folder)/"ratings.sha256"
            result=arbitration(self.rows,self.ratings,"cohort",marker,True)
            self.assertEqual(result,{"Kim":["C001"]})
            self.assertNotIn("G100",json.dumps(result))
            with self.assertRaises(FileExistsError):
                arbitration(self.rows,self.ratings,"cohort",marker,True)
            self.rows[0]=self.rows[0][:8]+("0","1")
            arbitration(self.rows,self.ratings,"cohort",marker,False)
            self.ratings["C001","B"]="0"
            with self.assertRaisesRegex(ValueError,"changed"):
                arbitration(self.rows,self.ratings,"cohort",marker,False)

    def test_reject_partial_or_early_arbitration(self):
        with TemporaryDirectory() as folder:
            marker=Path(folder)/"ratings.sha256"
            for bad in ("","=1","2"):
                with self.assertRaises(ValueError):
                    arbitration(self.rows,{**self.ratings,("C002","A"):bad},"cohort",marker,True)
            self.rows[0]=self.rows[0][:8]+("1","1")
            with self.assertRaises(ValueError):
                arbitration(self.rows,self.ratings,"cohort",marker,True)
            self.assertFalse(marker.exists())
