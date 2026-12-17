"""Standalone SMS Guard API.

Run from the repository root with: python -m api.server
"""
from __future__ import annotations

import gzip
import json
import math
import re
import sys
import unicodedata
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "model"
sys.path.insert(0, str(MODEL / "scripts"))
from sms_preprocessing import preprocess_message  # noqa: E402

with gzip.open(MODEL / "group_cv_v1" / "android_weights.json.gz", "rt", encoding="utf-8") as file:
    WEIGHTS = json.load(file)

HOST = "0.0.0.0"
PORT = 8780
MAX_BODY_BYTES = 200_000


def analyze_message(sender: str, body: str) -> dict:
    """Return the stable public analysis contract for one SMS."""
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


def normalize(value):
    value = unicodedata.normalize("NFKD", value.casefold()).replace("đ", "d")
    value = "".join(c for c in value if unicodedata.category(c) not in ("Mn", "Cf"))
    return re.sub(r"\bo[\W_]*t[\W_]*p\b", "otp", value)


def legacy(body, history=(), prediction=None):
    msg = normalize(body)
    prior = " ".join(map(normalize, history))
    evidence = []
    if re.search(r"https?://|www\.|\b[a-z0-9-]+\.[a-z]{2,}\b", msg):
        evidence.append("LINK_UNVERIFIED")
    urgent = re.search(r"\b(gap|ngay|khan cap)\b", msg)
    identity = re.search(r"\b(doi so|so moi|mat dien thoai)\b", prior)
    high = False
    for clause in re.split(r"[,;.!?\n]|\b(?:nhung|thay vao do)\b", msg):
        if re.search(r"\b(?:khong|dung|ko|khong bao gio)\s+(?:nen\s+)?(?:gui|doc|cung cap|chia se|chuyen|ck)\b", clause):
            evidence.append("WARNING")
            continue
        if re.search(r"\b(gui|doc|cung cap|chia se)\b.{0,32}\botp\b", clause):
            evidence.append("OTP_REQUEST")
            high = True
        if re.search(r"\b(chuyen tien|chuyen khoan|ck)\b", clause):
            evidence.append("TRANSFER")
            if identity:
                evidence.append("CONTACT_CHANGE")
            if urgent:
                evidence.append("URGENCY")
            high |= bool(identity or urgent and not re.search(r"\bck\b", clause))
    try:
        spam = (prediction or analyze_message("", body))["isSpam"]
    except Exception:
        spam = None
        evidence.append("MODEL_ERROR")
    if spam:
        evidence.append("SPAM_SIGNAL")
    if high:
        risk = "HIGH_RISK"
    elif spam is None or not re.search(r"\w", msg):
        risk = "INSUFFICIENT_DATA"
    elif set(evidence) - {"WARNING"} or re.search(r"\botp\b", msg) or not re.search(r"[a-z]{2}", msg):
        risk = "REVIEW"
    else:
        risk = "LOW_RISK"
    action = "Không chia sẻ OTP hoặc mở liên kết lạ."
    if "TRANSFER" in evidence or high:
        action += " Dừng giao dịch. Gọi người thân qua số đã lưu từ trước; nếu đã chuyển, gọi ngân hàng ngay."
    return {"risk": risk, "evidence": sorted(set(evidence)), "action": action, "isSpam": spam}


_LINK_TOKEN = re.compile(r"(?:https?://|www\.)[^\s,;]*|\b[a-z0-9-]+\.[a-z]{2,}\b(?:[./?#][^\s,;]*)?")


def normalize_intent(body):
    # Dates and meetings are not pressure. Preserve v1's original classifier input.
    text = re.sub(r"\b(?:gặp|ngày)\b"," ",unicodedata.normalize("NFC",body),flags=re.I)
    # Host/path tokens must not become instructions or cross-turn evidence.
    return _LINK_TOKEN.sub(" ; ", normalize(text))


def assess(body, history=(), prediction=None):
    result = legacy(body, history, prediction)
    msg = normalize_intent(body)
    flags = set(result["evidence"])
    for key in ("TRANSFER", "OTP_REQUEST", "URGENCY", "CONTACT_CHANGE"):
        flags.discard(key)
    changed = any(re.search(r"\b(doi so|so moi|mat dien thoai)\b", part)
                  and not re.search(r"\b(?:khong|ko|chua) (?:he )?(?:doi so|co so moi|mat dien thoai)\b",part)
                  for h in history for part in re.split(r"[,;.!?\n]|\bnhung\b",normalize_intent(h)))
    for part in re.split(r"[,;.!?\n]|\b(?:nhung|thay vao do|hay)\b", msg):
        if re.search(r"\b(khong|ko|dung|canh bao|tuyet doi khong)\b.{0,22}\b(gui|doc|chia se|chuyen|cung cap|ck)\b", part):
            flags.add("WARNING")
            continue
        if re.search(r"\b(gui|doc|cung cap|chia se|cho xin)\b.{0,28}\botp\b", part):
            if not re.search(r"\b(da gui|vua gui|gui den ban)\b", part):
                flags.add("OTP_REQUEST")
        if re.search(r"\b(chuyen tien|chuyen khoan|ck)\b", part):
            if re.search(r"\b(da|vua) chuyen|thanh cong|hoan tat", part):
                flags.add("RECEIPT")
                continue
            flags.add("TRANSFER")
            if changed:
                flags.add("CONTACT_CHANGE")
            if re.search(r"\b(gap|ngay|khan cap)\b", part) and not re.search(r"\bck\b", part):
                flags.add("URGENCY")
    if flags & {"OTP_REQUEST", "CONTACT_CHANGE", "URGENCY"}:
        risk = "HIGH_RISK"
    elif result["risk"] == "INSUFFICIENT_DATA" or "MODEL_ERROR" in flags:
        risk = "INSUFFICIENT_DATA"
    elif result["isSpam"] or "LINK_UNVERIFIED" in flags:
        risk = "REVIEW"
    elif not re.search("[a-z]{2}", msg):
        risk = "INSUFFICIENT_DATA"
    else:
        risk = "LOW_RISK"
    action = "Không chia sẻ OTP hoặc mở liên kết lạ."
    if "SPAM_SIGNAL" in flags and flags <= {"SPAM_SIGNAL","RECEIPT","WARNING"}:
        action = "Có dấu hiệu tin rác, chưa đủ bằng chứng kết luận lừa đảo. Kiểm tra nguồn gửi."
    if "TRANSFER" in flags or risk == "HIGH_RISK":
        action += " Dừng giao dịch, gọi số đã lưu từ trước. Nếu đã chuyển, liên hệ ngân hàng ngay."
    return dict(result, risk=risk, evidence=sorted(flags), action=action)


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
            return self.send_json({"status": "ok", "model": "group_cv_v1"})
        return self.send_json(response_error("NOT_FOUND", "Endpoint không tồn tại."), 404)

    def do_POST(self):
        path = urlsplit(self.path).path
        if path not in ("/api/v1/analyze", "/api/v1/analyze/batch", "/api/v2/analyze"):
            return self.send_json(response_error("NOT_FOUND", "Endpoint không tồn tại."), 404)
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX_BODY_BYTES:
                raise ValueError("Request body phải có kích thước từ 1 đến 200000 bytes.")
            payload = json.loads(self.rfile.read(size).decode("utf-8"))
            if path == "/api/v2/analyze":
                if not isinstance(payload, dict):
                    raise ValueError("Expected object")
                body, history = payload.get("body"), payload.get("history", [])
                if not isinstance(body, str) or len(body) > 16000:
                    raise ValueError("Invalid body")
                if not isinstance(history, list) or len(history) > 5 or any(
                    not isinstance(x, str) or len(x) > 1000 for x in history
                ):
                    raise ValueError("Invalid history")
                return self.send_json({"data": assess(body, history)})
            if path.endswith("/batch"):
                messages = payload.get("messages") if isinstance(payload, dict) else None
                if not isinstance(messages, list) or not messages or len(messages) > 100:
                    raise ValueError("messages phải là mảng gồm 1 đến 100 SMS.")
                result = [self.validate_and_analyze(item) for item in messages]
                return self.send_json({"data": result})
            return self.send_json({"data": self.validate_and_analyze(payload)})
        except (json.JSONDecodeError, UnicodeError, RecursionError):
            return self.send_json(response_error("INVALID_JSON", "Request body phải là JSON hợp lệ."), 400)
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
        return analyze_message(sender.strip(), body.strip())


def main() -> None:
    server = ThreadingHTTPServer((HOST, PORT), ApiHandler)
    print(f"SMS Guard API listening on http://{HOST}:{PORT}")
    server.serve_forever()


if __name__ == "__main__":
    main()
