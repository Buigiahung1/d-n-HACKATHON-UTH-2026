import json
import threading
import unittest
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from api.combined_server import CombinedHandler


class LocalHTTP(unittest.TestCase):
    def test_local(self):
        with ThreadingHTTPServer(("127.0.0.1", 0), CombinedHandler) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            try:
                conn = HTTPConnection(*server.server_address, timeout=4)
                for path in ["/api/server.py", "/model/data/processed/train.csv", "/.env"]:
                    conn.request("GET", path)
                    self.assertEqual(conn.getresponse().status, 404)
                for payload, status in [({"body":"gui otp"},200), ({"body":"x","history":[1]},422)]:
                    conn.request("POST", "/api/v2/analyze", json.dumps(payload))
                    res = conn.getresponse()
                    self.assertEqual(res.status, status)
                    if status == 200:
                        self.assertEqual(json.load(res)["data"]["risk"], "HIGH_RISK")
                conn.close()
            finally:
                server.shutdown()
