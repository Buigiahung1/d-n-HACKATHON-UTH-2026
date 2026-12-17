import base64
import io
import json
import os
import tempfile
import threading
import unittest
from http.client import HTTPConnection
from pathlib import Path
from unittest.mock import patch

import av
import cv2
import numpy as np

from api.secure import create
from api import guard, video


def clip():
    buffer = io.BytesIO()
    with av.open(buffer, "w", format="mp4") as writer:
        stream = writer.add_stream("mpeg4", rate=8)
        stream.width = stream.height = 128
        stream.pix_fmt = "yuv420p"
        for i in range(16):
            frame = av.VideoFrame.from_ndarray(np.full((128,128,3), i*12, np.uint8), format="rgb24")
            for packet in stream.encode(frame):
                writer.mux(packet)
        for packet in stream.encode():
            writer.mux(packet)
    return buffer.getvalue()


class Guards(unittest.TestCase):
    def test_cartoon_mp4_without_detector_mock(self):
        # Geometric fixture for decoder -> Haar -> ONNX; not an accuracy sample.
        frame = np.full((256,256,3),240,np.uint8)
        dark = (5,5,5)
        cv2.ellipse(frame,(128,128),(82,100),0,0,360,(210,210,210),-1)
        cv2.ellipse(frame,(128,128),(82,100),0,0,360,dark,3)
        for x in (96,160):
            cv2.ellipse(frame,(x,106),(9,10),0,0,360,dark,-1)
            cv2.circle(frame,(x-3,104),3,(245,245,245),-1)
            cv2.ellipse(frame,(x,88),(17,5),0,180,360,(50,50,50),4)
        cv2.line(frame,(128,114),(119,146),(55,55,55),3)
        cv2.line(frame,(119,146),(138,146),(55,55,55),3)
        cv2.ellipse(frame,(128,165),(25,15),0,0,180,dark,5)
        buffer = io.BytesIO()
        with av.open(buffer,"w",format="mp4") as writer:
            stream = writer.add_stream("mpeg4",rate=8)
            stream.width = stream.height = 256
            stream.pix_fmt = "yuv420p"
            for index in range(16):
                shifted = np.roll(frame,index%4,axis=1)
                for packet in stream.encode(av.VideoFrame.from_ndarray(shifted,format="bgr24")):
                    writer.mux(packet)
            for packet in stream.encode():
                writer.mux(packet)
        result = video.analyze(buffer.getvalue())["video"]
        self.assertEqual(result["framesSampled"],12)
        self.assertGreaterEqual(result["framesAnalyzed"],6)
        self.assertTrue(0 <= result["medianSpoof"] <= 1)
        self.assertTrue(0 <= result["meanAdjacentChange"] <= 1)

    def test_video(self):
        raw = clip()
        result = video.analyze(raw)
        self.assertEqual(result["risk"], "INSUFFICIENT_DATA")
        self.assertEqual(result["video"]["framesSampled"], 12)
        with patch.object(video, "crop", return_value=np.full((224,224,3), 128, np.uint8)):
            result = video.analyze(raw)
        self.assertEqual(result["video"]["framesAnalyzed"], 12)
        self.assertTrue(0 <= result["video"]["medianSpoof"] <= 1)
        with self.assertRaises(ValueError):
            video.analyze(b"not a movie")

    def test_local_engines(self):
        self.addCleanup(guard.scanner.close)
        eicar = (b"X5O!P%@AP[4\\PZX54(P^)7CC)7}$" + b"EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
        report = guard.scan(eicar, ".com")
        self.assertEqual(report["file"]["engines"], {"YARA":"match", "ClamAV":"match"})
        self.assertEqual(report["risk"], "HIGH_RISK")
        pid = guard.scanner.pid
        self.assertIsNotNone(pid)
        from research.android_install import APK as apk
        report = guard.scan(apk.read_bytes(), ".apk")
        self.assertIn("android.permission.INTERNET", report["file"]["permissions"])
        self.assertEqual(report["file"]["engines"]["ClamAV"], "no_match")
        self.assertEqual(guard.scanner.pid, pid)

    def test_missing_signatures_do_not_return_clean(self):
        with tempfile.TemporaryDirectory() as folder, patch.object(guard,"DB",Path(folder)):
            self.assertEqual(guard.clam(b"sample"), "unavailable")

    def test_partial(self):
        with patch.object(guard, "clam", return_value="unavailable"):
            result = guard.scan(b"sample", ".txt")
            self.assertEqual(result["risk"], "INSUFFICIENT_DATA")
            self.assertIn("TYPE_MISMATCH", guard.scan(b"sample", ".apk")["evidence"])

    def test_routes(self):
        for mode in ("true", "false"):
            with patch.dict(os.environ, COMPETITION_MODE=mode), tempfile.TemporaryDirectory() as folder:
                with create(Path(folder)/"db", os.urandom(32), "a"*32, "v"*32, 0, "j"*32) as server:
                    threading.Thread(target=server.serve_forever,daemon=True).start()
                    def post(role, path, raw, **extra):
                        conn = HTTPConnection(*server.server_address,timeout=50)
                        data = dict(base64=base64.b64encode(raw).decode(), **extra)
                        conn.request("POST", "/api/v2/"+path, json.dumps(data),
                                     {"Content-Type":"application/json","Authorization":"Bearer "+role*32})
                        response = conn.getresponse()
                        response.read()
                        conn.close()
                        return response.status
                    try:
                        self.assertEqual(post("v","file",b"ok",roleHint="owner"),403)
                        self.assertEqual(post("a","file",b"ok",retain=True),422)
                        self.assertEqual(post("j","video",clip(),filename=".mp4"),200)
                        self.assertEqual(post("a","file",b"ok",filename=".txt"),200)
                        self.assertEqual(post("j","file",b"ok",filename="private.txt"),400)
                        self.assertEqual(server.vault.feed()[0]["source"],"file")
                        self.assertEqual(server.judge_vault.feed()[0]["source"],"video")
                    finally:
                        server.shutdown()
