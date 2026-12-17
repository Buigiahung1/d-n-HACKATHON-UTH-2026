"""Local-only probes. No real people, identifiers, files, URLs or messages."""
from http.client import HTTPConnection
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import threading
import unittest
from unittest.mock import patch

from api.campaign import Campaigns
from api.server import assess
from api.secure import create


class Social(unittest.TestCase):
    def step(self,engine,text,key="a"):
        return engine.update(key,text,assess(text,prediction={"isSpam":False}))

    def test_pressure_then_request(self):
        engine=Campaigns()
        self.step(engine,"Tôi là cán bộ công an.")
        second=self.step(engine,"Anh đang bị điều tra. Không được báo cho gia đình.")
        self.assertEqual(second["risk"],"REVIEW")
        self.assertIn("AUTHORITY_CLAIM",second["evidence"])
        last=self.step(engine,"Hãy cài ứng dụng điều khiển từ xa.")
        self.assertEqual(last["risk"],"HIGH_RISK")
        self.assertIn("REMOTE_ACCESS",last["evidence"])
        self.assertNotIn("gia đình",repr(engine.entries))
        self.assertNotEqual(self.step(engine,"Chia sẻ màn hình","other")["risk"],"HIGH_RISK")

    def test_pretext_then_fee_and_reset(self):
        engine=Campaigns()
        self.step(engine,"Bạn đã trúng thưởng")
        result=self.step(engine,"Nộp phí nhận quà ngay")
        self.assertEqual(result["risk"],"HIGH_RISK")
        engine.clear("a")
        self.assertNotEqual(self.step(engine,"Nộp phí nhận quà")["risk"],"HIGH_RISK")

    def test_negation_and_expiry(self):
        for text in ["Cảnh báo: giả danh công an, đừng cài ứng dụng điều khiển từ xa",
                     "Không chia sẻ màn hình", "Không cung cấp mã xác thực", "Đã nộp phí nhận quà"]:
            e=Campaigns()
            self.step(e,"Tôi là cán bộ công an")
            r=self.step(e,text)
            self.assertNotIn("REMOTE_ACCESS",r["evidence"])
            self.assertNotEqual(r["risk"],"HIGH_RISK")
        e=Campaigns()
        self.step(e,"Tôi là cán bộ công an")
        for _ in range(6):
            self.step(e,"Xin chào")
        self.assertNotEqual(self.step(e,"Hãy chia sẻ màn hình")["risk"],"HIGH_RISK")

    def test_meeting_is_not_pressure_and_no_stale_escalation(self):
        engine=Campaigns()
        self.assertNotIn("URGENCY",self.step(engine,"Hẹn gặp bạn ở trường")["evidence"])
        self.step(engine,"Tôi đổi số")
        self.assertEqual(self.step(engine,"Chuyển tiền")["risk"],"HIGH_RISK")
        self.assertNotEqual(self.step(engine,"Tôi đang cần gấp")["risk"],"HIGH_RISK")


class Graph(unittest.TestCase):
    def test_only_allowlisted_patterns(self):
        from api.intelligence import summarize
        rows=[dict(id=str(i),codes="SECRET,TRANSFER,TRANSFER,SECRECY,SPAM_SIGNAL",status="OPEN") for i in range(2)]
        self.assertEqual(summarize(rows[:1])["links"],[])
        snap=summarize(rows+[rows[0],dict(id="x",codes="TRANSFER,SECRECY",status="DISMISSED")])
        self.assertEqual(snap["links"],[dict(left="SECRECY",right="TRANSFER",support=2)])
        self.assertNotIn("SECRET",repr(snap))
        self.assertNotIn("SPAM_SIGNAL",repr(snap))

    def test_graph_scope_and_integrity(self):
        for mode in ("true","false"):
            with patch.dict(os.environ,COMPETITION_MODE=mode),TemporaryDirectory() as d:
                with create(Path(d)/"db",os.urandom(32),"a"*32,"v"*32,0,"j"*32) as server:
                    threading.Thread(target=server.serve_forever,daemon=True).start()
                    def request(role,body=None):
                        from contextlib import closing
                        with closing(HTTPConnection(*server.server_address,timeout=6)) as conn:
                            conn.request("POST","/api/v2/graph",json.dumps(body or {}),
                                         {"Content-Type":"application/json","Authorization":"Bearer "+role*32})
                            response=conn.getresponse()
                            data=response.read()
                            return response.status,json.loads(data) if data else {}
                    try:
                        for _ in range(2):
                            server.vault.add("sms",{"risk":"REVIEW","evidence":["TRANSFER","SECRECY"]})
                        self.assertEqual(request("v")[0],403)
                        self.assertEqual(request("z")[0],403)
                        self.assertEqual(request("j",{"role":"owner"})[0],400)
                        self.assertEqual(request("j")[1]["links"],[])
                        status,data=request("a")
                        self.assertEqual(status,200)
                        self.assertEqual(data["links"][0]["support"],2)
                        self.assertNotIn("id",data["links"][0])
                        server.vault.resolve(server.vault.feed()[0]["id"],"DISMISSED")
                        self.assertEqual(request("a")[1]["links"],[])
                    finally:
                        server.shutdown()
