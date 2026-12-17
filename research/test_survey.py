"""Synthetic local tests, never use the study database."""
import http.client
import json
import random
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import patch

from research.survey import CASES, Study, create_server, summarize


class SurveyTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name) / "test.db"
        self.study = Study(self.path, "test-only-secret", initialize=True)

    def test_design(self):
        self.assertEqual(len({text for text, _ in CASES}), 20)
        self.assertEqual(sum(label for _, label in CASES), 10)
        self.assertEqual(len(self.study.hints), 20)
        with self.assertRaises(ValueError):
            Study(self.path, "wrong-password")
        with self.assertRaises(FileExistsError):
            Study(self.path, "test-only-secret", initialize=True)

    def test_100_students(self):
        rng = random.Random(91)
        for _ in range(100):
            session, card = self.study.begin()
            seen = set()
            for i in range(20):
                seen.add(card["text"])
                self.assertEqual(card["number"], i + 1)
                self.assertNotIn("label", card)
                self.assertNotIn("group", card)
                self.assertEqual(bool(card["hint"]), self.study.arm == "B")
                card = self.study.answer(session, i + 1, bool(rng.getrandbits(1)))
            self.assertEqual(len(seen), 20)
            self.assertTrue(card["confirm"])
            self.study.finish(session)
        report = summarize(self.study.records())
        self.assertEqual([report[k]["participants"] for k in "AB"], [50,50])
        self.assertEqual(report["completed"], 100)
        self.assertEqual(report["answers"], 2000)
        with self.assertRaises(ValueError):
            self.study.begin()
        self.assertFalse(any(text.encode() in self.path.read_bytes() for text,_ in CASES))

    def test_withdraw_and_duplicate(self):
        sid, _ = self.study.begin()
        with self.assertRaises(ValueError):
            self.study.finish(sid)
        with self.assertRaises(ValueError):
            self.study.answer("wrong", 1, True)
        self.study.answer(sid, 1, False)
        with self.assertRaises(ValueError):
            self.study.answer(sid, 1, False)
        self.study.withdraw(sid)
        self.assertEqual(self.study.records(), [])
        with self.assertRaises(ValueError):
            self.study.answer(sid, 2, True)
        self.assertEqual(summarize([])["completed"], 0)

    def test_timing_and_estimates(self):
        with patch("research.survey.time.monotonic",return_value=0) as clock:
            sid,_=self.study.begin()
            for j,i in enumerate(self.study.order,1):
                clock.return_value=j*1.5
                self.study.answer(sid,j,CASES[i][1])
            self.study.finish(sid)
            self.assertEqual(self.study.records()[0][1:],(0,0,30000))
            sid,_=self.study.begin()
            clock.return_value+=600
            self.study.expire()
            self.assertIsNone(self.study.sid)
        rows=[("A",10,8,30000)]*2+[("B",5,3,50000)]*2
        delta=summarize(rows)["B_minus_A"]
        self.assertEqual(delta["error_rate"]["bootstrap95"],[-.25,-.25])
        self.assertEqual(delta["seconds_per_case"]["difference"],1)
        self.assertEqual(delta["false_alarm_rate"]["difference"],0)

    def test_http(self):
        server = create_server(self.study, 0)
        self.addCleanup(server.server_close)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        self.addCleanup(server.shutdown)
        origin = "http://127.0.0.1:" + str(server.server_port)
        conn=http.client.HTTPConnection(*server.server_address,timeout=5)
        conn.request("GET","/")
        page=conn.getresponse()
        self.assertEqual(page.status,200)
        self.assertEqual(page.getheader('Cache-Control'),'no-store')
        self.assertNotIn(CASES[0][0],page.read().decode())
        conn.close()
        def send(path, data, cookie="", host=origin):
            conn = http.client.HTTPConnection(*server.server_address,timeout=5)
            try:
                conn.request("POST",path,json.dumps(data),{"Origin":host,"Content-Type":"application/json","Cookie":cookie})
                response=conn.getresponse()
                return response.status,response.getheader("Set-Cookie","").split(";")[0],json.loads(response.read())
            finally:
                conn.close()
        self.assertEqual(send("/begin",{"consent":False})[0],400)
        self.assertEqual(send("/begin",{"consent":True,"name":"fixture"})[0],400)
        self.assertEqual(send("/begin",{"consent":True},host="null")[0],403)
        status, cookie, data = send("/begin",{"consent":True})
        self.assertEqual(status,200)
        self.assertNotIn("label",data)
        self.assertTrue(cookie.startswith("survey="))
        self.assertEqual(send("/answer",{"number":1,"choice":True})[0],403)
        self.assertEqual(send("/results",{},cookie)[0],404)
        self.assertEqual(send("/answer",{"number":1,"choice":True},cookie)[2]["number"],2)
        self.assertEqual(send("/withdraw",{},cookie)[0],200)
        self.assertEqual(self.study.records(),[])
        _,cookie,_=send("/begin",{"consent":True})
        for i in range(1,21):
            status,_,result=send("/answer",{"number":i,"choice":False},cookie)
            self.assertEqual(status,200)
        self.assertTrue(result["confirm"])
        self.assertEqual(send("/resume",{},cookie)[2],result)
        self.assertEqual(send("/finish",{},cookie)[0],200)
        self.assertEqual(send("/finish",{},cookie)[0],403)
        self.assertEqual(self.study.records()[0][1:3],(10,10))
