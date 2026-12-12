"""Standalone SMS Guard API.

Run from the repository root with: python -m api.server
"""
from __future__ import annotations

import gzip
import json
import math
import re
import sys
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit
from model.urlguard.runtime import analyze_message as analyze_evidence, analyze_qr, analyze_url

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "model"
sys.path.insert(0, str(MODEL / "scripts"))
from sms_preprocessing import preprocess_message  # noqa: E402

try:
    with gzip.open(MODEL / "group_cv_v1" / "android_weights.json.gz", "rt", encoding="utf-8") as file:
        WEIGHTS = json.load(file)
    if WEIGHTS.get('preprocessing') != '1.1.0':
        raise ValueError('SMS schema mismatch')
except (OSError, ValueError, KeyError):
    WEIGHTS = None

HOST = "0.0.0.0"
PORT = 8780
MAX_BODY_BYTES = 200_000


def analyze_message(sender: str, body: str) -> dict:
    """Return the stable public analysis contract for one SMS."""
    if WEIGHTS is None:
        raise RuntimeError('SMS model unavailable')
    text = re.sub(r"\s{2,}", " ", preprocess_message(body).lower())
    counts = Counter(
        text[index:index + size]
        for size in range(WEIGHTS["min_n"], WEIGHTS["max_n"] + 1)
        for index in range(len(text) - size + 1)
    )
    norm = dot = 0.0
    for gram, count in counts.items():
        pair = WEIGHTS["features"].get(gram)
        if pair:
            value = (1 + math.log(count)) * pair[0]
            norm += value * value
            dot += value * pair[1]
    risk = 1 / (1 + math.exp(-WEIGHTS["intercept"] - (dot / math.sqrt(norm) if norm else 0)))
    threshold = WEIGHTS["threshold"]
    return {
        "sender": sender,
        "riskScore": round(risk, 6),
        "isSpam": risk >= threshold,
        "threshold": threshold,
        "model": "group_cv_v1",
    }


def response_error(code: str, message: str, details=None) -> dict:
    error = {"code": code, "message": message}
    if details is not None:
        error["details"] = details
    return {"error": error}


class ApiHandler(BaseHTTPRequestHandler):
    def log_message(self, *_args):
        pass

    def send_json(self, payload: dict, status: int = 200) -> None:
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_OPTIONS(self):
        self.send_json({}, 204)

    def do_GET(self):
        path = urlsplit(self.path).path
        if path == "/api/v1/health":
            return self.send_json({"status": "ok" if WEIGHTS else "degraded", "model": "group_cv_v1" if WEIGHTS else "sms-unavailable"})
        return self.send_json(response_error("NOT_FOUND", "Endpoint không tồn tại."), 404)

    def do_POST(self):
        path = urlsplit(self.path).path
        if path not in ("/api/v1/analyze", "/api/v1/analyze/batch", "/api/v1/analyze/url", "/api/v1/analyze/qr"):
            return self.send_json(response_error("NOT_FOUND", "Endpoint không tồn tại."), 404)
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX_BODY_BYTES:
                raise ValueError("Request body phải có kích thước từ 1 đến 200000 bytes.")
            payload = json.loads(self.rfile.read(size).decode("utf-8"))
            if path.endswith('/url') or path.endswith('/qr'):
                value = payload.get('payload') if isinstance(payload, dict) else None
                if not isinstance(value, str) or not 0 < len(value) <= 4096:
                    raise ValueError('payload phải có từ 1 đến 4096 ký tự.')
                result = analyze_url(value) if path.endswith('/url') else analyze_qr(value, analyze_message)
                return self.send_json({'data': result})
            if path.endswith("/batch"):
                messages = payload.get("messages") if isinstance(payload, dict) else None
                if not isinstance(messages, list) or not messages or len(messages) > 100:
                    raise ValueError("messages phải là mảng gồm 1 đến 100 SMS.")
                result = [self.validate_and_analyze(item) for item in messages]
                return self.send_json({"data": result})
            return self.send_json({"data": self.validate_and_analyze(payload)})
        except json.JSONDecodeError:
            return self.send_json(response_error("INVALID_JSON", "Request body phải là JSON hợp lệ."), 400)
        except (RuntimeError, KeyError, TypeError, OverflowError):
            return self.send_json(response_error("MODEL_UNAVAILABLE", "Model SMS lỗi/chưa khả dụng; chưa kiểm tra đầy đủ."), 503)
        except ValueError as error:
            return self.send_json(response_error("VALIDATION_ERROR", str(error)), 422)

    @staticmethod
    def validate_and_analyze(payload):
        if not isinstance(payload, dict):
            raise ValueError("Body phải là một object JSON.")
        sender = payload.get("sender")
        body = payload.get("body")
        if not isinstance(sender, str) or not sender.strip() or len(sender) > 120:
            raise ValueError("sender là bắt buộc và tối đa 120 ký tự.")
        if not isinstance(body, str) or not body.strip() or len(body) > 16000:
            raise ValueError("body là bắt buộc và tối đa 16000 ký tự.")
        result = analyze_message(sender.strip(), body.strip())
        result['analysis'] = analyze_evidence(body.strip(), analyze_message)
        return result


def main() -> None:
    server = ThreadingHTTPServer((HOST, PORT), ApiHandler)
    print(f"SMS Guard API listening on http://{HOST}:{PORT}")
    server.serve_forever()


if __name__ == "__main__":
    main()
