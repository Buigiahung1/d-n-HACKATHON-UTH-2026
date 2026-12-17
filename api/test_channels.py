import unittest
from api.zalo_v2 import Bot


class TestBot(unittest.TestCase):
    def test_polling_real_pipeline_with_local_transport(self):
        from api.zalo_probe import probe
        from unittest.mock import patch
        import io
        import json
        import os
        import queue
        import time
        replies = queue.Queue()
        calls = []
        records = []
        updates = []
        for mid,body in enumerate(("doi so","chuyen khoan")):
            message={"message_id":str(mid),"date":int(time.time()*1000),
                     "from":{"is_bot":False,"id":"local"},
                     "chat":{"id":"local","chat_type":"PRIVATE"},"text":"/check "+body}
            updates.append({"event_name":"message.text.received","message":message})
        updates.insert(1,updates[0])
        updates.insert(0,None)
        def local_transport(request,timeout):
            method=request.full_url.rsplit("/",1)[-1]
            calls.append(method)
            if method=="getMe":
                result={"id":"fixture"}
            elif method=="getWebhookInfo":
                result={"url":""}
            elif method=="getUpdates":
                if not updates:
                    raise TimeoutError
                result=updates.pop(0)
            elif method=="sendMessage":
                replies.put(json.loads(request.data)["text"])
                result={}
            else:
                raise AssertionError("Unexpected method")
            return io.BytesIO(json.dumps({"ok":True,"result":result}).encode())
        with patch.dict(os.environ,ZALO_BOT_TOKEN="fixture",ZALO_COMPETITION_IDS="local"), \
             patch("api.zalo_probe.build_opener") as inbound, \
             patch("api.zalo_v2.build_opener") as outbound, patch("api.zalo_probe.time.sleep"):
            inbound.return_value.open.side_effect=local_transport
            outbound.return_value.open.side_effect=local_transport
            message,status=probe(True,record=lambda _,r: records.append(r["risk"]))
            self.assertEqual(status,2)  # simulated final network outage
            self.assertIn("polling unavailable",message)
            self.assertFalse(replies.get(timeout=3).startswith("HIGH_RISK"))
            self.assertTrue(replies.get(timeout=3).startswith("HIGH_RISK"))
        self.assertEqual(calls[:2],["getMe","getWebhookInfo"])
        self.assertEqual(calls.count("sendMessage"),2)
        self.assertEqual(len(records),2)
        self.assertEqual(records[-1],"HIGH_RISK")

    def test_clear_revokes_pending_consent(self):
        records=[]
        bot=Bot("fixture-only",None,lambda:1000,record=lambda *args:records.append(args))
        def submit(mid,text,kind="text"):
            return bot.accept(bot.secret,dict(event_name="message."+kind+".received",message={
                "date":1000000,"message_id":mid,"from":{"id":"a","is_bot":False},
                "chat":{"id":"a","chat_type":"PRIVATE"},"text":text,"voice_url":"offline"}))
        self.assertEqual(submit("1","/check media"),200)
        self.assertEqual(submit("2","/check  /clear "),200)
        self.assertEqual(submit("3","","voice"),204)
        self.assertEqual(records,[])

    def test_media_context(self):
        from api.campaign import Campaigns
        from api.server import assess
        engine=Campaigns(lambda:1000)
        engine.update("a","doi so",assess("doi so"))
        def transfer():
            return dict(assess("ck ngay"),identity="UNVERIFIED",voiceAssessment="INSUFFICIENT_DATA")
        result=engine.merge_media("a",engine.snapshot("a"),transfer())
        self.assertEqual(result["risk"],"HIGH_RISK")
        self.assertEqual(result["voiceAssessment"],"INSUFFICIENT_DATA")
        self.assertEqual(result["identity"],"UNVERIFIED")
        pending=engine.snapshot("a")
        engine.clear("a")
        self.assertNotEqual(engine.merge_media("a",pending,transfer())["risk"],"HIGH_RISK")
        self.assertNotEqual(engine.merge_media("b",engine.snapshot("b"),transfer())["risk"],"HIGH_RISK")

    def test_send_local_only(self):
        import json
        from unittest.mock import patch, MagicMock
        from urllib.error import HTTPError
        from api.zalo_v2 import send
        with patch("api.zalo_v2.build_opener") as opener, patch("api.zalo_v2.time.sleep") as sleep:
            transport = opener.return_value.open
            response = MagicMock()
            response.__enter__.return_value.read.return_value = b'{"ok":true}'
            transport.side_effect = [HTTPError("",429,"busy",{},None),response]
            self.assertTrue(send("fixture","demo","review"))
            sleep.assert_called_once_with(1)
            request = transport.call_args.args[0]
            self.assertTrue(request.full_url.endswith("/sendMessage"))
            self.assertEqual(json.loads(request.data),{"chat_id":"demo","text":"review"})
            transport.side_effect = [HTTPError("",403,"denied",{},None)]
            self.assertFalse(send("fixture","demo","review"))

    def test_polling_never_replaces_webhook(self):
        from unittest.mock import patch
        from api.zalo_probe import probe
        import os
        with patch.dict(os.environ,ZALO_BOT_TOKEN="fixture"), patch("api.zalo_probe.call") as call:
            call.side_effect=[{"id":"fixture"},{"url":"https://example.invalid"}]
            self.assertEqual(probe(True)[1],2)
            self.assertEqual([c.args[1] for c in call.call_args_list],["getMe","getWebhookInfo"])

    def test_replay_and_limit(self):
        bot = Bot("fixture-only",None,lambda:1000)
        def submit(mid,date):
            return bot.accept("fixture-only",dict(event_name="message.text.received",message={
                "date":date,"message_id":str(mid),"from":{"id":"a","is_bot":False},
                "chat":{"id":"a","chat_type":"PRIVATE"},"text":"/check hello"}))
        self.assertEqual(submit(0,1),403)
        for i in range(10):
            self.assertEqual(submit(i,1000000),200)
        self.assertEqual(submit(10,1000000),429)

    def test_attachment_permission(self):
        from api.zalo_v2 import media_result
        with self.assertRaises(ValueError):
            media_result("voice","https://example.invalid/file",{"example.invalid"})
        bot = Bot("fixture-only",None,lambda:1000)
        def event(kind,mid):
            return bot.accept("fixture-only",dict(event_name="message."+kind+".received",message={
                "date":1000000,"message_id":mid,"from":{"id":"a","is_bot":False},
                "chat":{"id":"a","chat_type":"PRIVATE"},"text":"/check media",
                "photo_url":"https://example.invalid/file"}))
        self.assertEqual(event("image","1"),204)
        self.assertEqual(event("text","2"),200)
        self.assertEqual(event("image","3"),200)
        self.assertEqual(event("image","4"),204)
        self.assertEqual(bot.jobs.qsize(),2)

    def test_contract(self):
        now = [1000]
        bot = Bot("fixture-only",None,lambda:now[0])
        def submit(user,mid,body,secret="fixture-only"):
            return bot.accept(secret,dict(event_name="message.text.received",message={
                "date":now[0]*1000,"message_id":mid,"from":{"id":user,"is_bot":False},
                "chat":{"id":user,"chat_type":"PRIVATE"},"text":body}))
        self.assertEqual(submit("a","1","/check test","bad"),403)
        self.assertEqual(submit("a","1","private"),204)
        self.assertEqual(submit("a","1","/check me doi so 456789"),200)
        self.assertEqual(submit("a","1","/check again"),204)
        self.assertNotIn("456789",repr(bot.jobs.get()))
        for user,mid,high in [("b","2",False),("a","3",True),("a","4",False)]:
            if mid=="4":
                now[0]+=301
            self.assertEqual(submit(user,mid,"/check ck ngay"),200)
            self.assertEqual(bot.jobs.get()[1].startswith("HIGH_RISK"),high)
