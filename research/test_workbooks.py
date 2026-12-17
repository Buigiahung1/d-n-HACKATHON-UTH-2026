from collections import Counter
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from research.blind_workbooks import create, read, run, TEAM, FILES


class Cohort(unittest.TestCase):
    def test_lock_integrity(self):
        # Anonymous assignment metadata only; no conversations or model scores.
        with TemporaryDirectory() as tmp:
            folder=Path(tmp)/"blank"
            create(folder)
            excluded=folder/"excluded.txt"
            excluded.write_text("G999")
            rows=read(folder/"Dieu-phoi.xlsx")
            master=[row[:5]+("G001","Có","Có","","0") for row in rows]
            def metadata(path):
                return master if path.name=="Dieu-phoi.xlsx" else read(path)
            def exposed(path):
                rows=metadata(path)
                return [r+("extra",) for r in rows] if path.name=="Kim.xlsx" else rows
            with patch("research.blind_workbooks.read",side_effect=exposed):
                with self.assertRaisesRegex(ValueError,"Rater assignment"):
                    run(folder,True,excluded)
            self.assertFalse((folder/"predictions.sha256").exists())
            with patch("research.blind_workbooks.read",side_effect=metadata):
                run(folder,True,excluded)
                with self.assertRaises(FileExistsError):
                    run(folder,True,excluded)
                master[0]=master[0][:-1]+("1",)
                with self.assertRaisesRegex(ValueError,"changed"):
                    run(folder,False,excluded)
                excluded.write_text("G001")
                with self.assertRaisesRegex(ValueError,"partition"):
                    run(folder,False,excluded)

    def test_blinding(self):
        with TemporaryDirectory() as tmp:
            folder=Path(tmp)/"blank"
            create(folder)
            master=read(folder/"Dieu-phoi.xlsx")
            self.assertEqual(len(set(row[0] for row in master)),200)
            self.assertEqual(Counter(row[1] for row in master),{p:50 for p in TEAM})
            self.assertTrue(all(len(set(row[1:5]))==4 and not any(row[5:]) for row in master))
            for person,name in zip(TEAM,FILES):
                rows=read(folder/(name+".xlsx"))
                self.assertEqual(len(rows),100)
                self.assertTrue(all(not label and master[int(case[1:])-1][2 if role=="A" else 3]==person
                                    for case,role,label in rows))
            excluded=folder/"excluded.txt"
            excluded.write_text("G999")
            with self.assertRaisesRegex(ValueError,"Missing consent"):
                run(folder,True,excluded)
            with self.assertRaises(FileExistsError):
                create(folder)
