"""Official Bot API; accept explicit /check text only. No personal account scraping."""
import hashlib
import hmac
import json
import queue
import re
import threading
import time
from urllib.parse import urlsplit
from urllib.request import Request, build_opener, HTTPRedirectHandler
from urllib.error import HTTPError
from api.server import assess, normalize


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def send(token, chat, text):
    req = Request("https://bot-api.zaloplatforms.com/bot"+token+"/sendMessage",
                  data=json.dumps({"chat_id":chat,"text":text}).encode(),
                  headers={"Content-Type":"application/json"})
    for attempt in range(3):
        try:
            with build_opener(NoRedirect()).open(req,timeout=5) as resp:
                return json.loads(resp.read(65536)).get("ok") is True
        except HTTPError as exc:
            if exc.code not in (429,502,503,504) or attempt==2:
                return False
            time.sleep(2**attempt)
        except (OSError,ValueError):
            return False


def media_result(kind,url,hosts):
    # Only provider attachments, never a URL found in text, QR or link previews.
    parsed = urlsplit(url)
    if (parsed.scheme!="https" or parsed.netloc not in hosts or
            not re.fullmatch(r"[a-z0-9.-]+\.(?:zadn\.vn|zaloapp\.com|zalo\.me)",parsed.netloc)):
        raise ValueError("Untrusted attachment origin")
    with build_opener(NoRedirect()).open(Request(url),timeout=6) as response:
        raw = response.read(4400001)
    if len(raw)>4400000:
        raise ValueError("Attachment too large")
    if kind=="image":
        from api.media import analyze_image
        return analyze_image(raw)
    from api.voice import analyze_audio
    return analyze_audio(raw)


def media_reply(result):
    summary = result["risk"]+": "+result["action"]
    if "audio" not in result:
        return summary
    voice = {"SPOOF_SIGNAL":"có dấu hiệu tổng hợp",
             "NO_SPOOF_SIGNAL":"chưa thấy dấu hiệu tổng hợp"}.get(
                 result["voiceAssessment"],"không đủ dữ liệu")
    content = {"HIGH_RISK":"nguy cơ cao","REVIEW":"cần kiểm tra",
               "LOW_RISK":"chưa thấy dấu hiệu rõ"}.get(result["contentRisk"],"không đủ dữ liệu")
    if "AUDIO_PARTIAL_SIGNAL" in result.get("evidence", []):
        voice = "có đoạn nghi tổng hợp, chưa thể kết luận toàn bản ghi"
    return f"{summary}\nGiọng: {voice}. Nội dung: {content}. Chưa xác minh danh tính."


class Bot:
    def __init__(self, secret, deliver, clock=time.time, hosts=(), record=None, allowed=None):
        if not 8 <= len(secret) <= 256 or not secret.isascii():
            raise ValueError("Invalid webhook secret")
        self.secret,self.deliver,self.clock = secret,deliver,clock
        self.lock = threading.Lock()
        self.jobs = queue.Queue(64)
        self.stopping = False
        from api.campaign import Campaigns
        self.campaigns = Campaigns(clock)
        self.seen,self.limit = {},{}
        self.failed = 0
        self.record,self.allowed = record,allowed
        self.hosts = frozenset(hosts)
        self.consent = {}

    def accept(self, header, event):
        if not hmac.compare_digest(header.encode(),self.secret.encode()):
            return 403
        kinds = {"message."+k+".received":k for k in ("text","image","voice","link")}
        if not isinstance(event,dict) or not isinstance(event.get("event_name"),str) or event["event_name"] not in kinds:
            return 204
        kind = kinds[event["event_name"]]
        m = event.get("message")
        if not isinstance(m,dict):
            return 400
        sender,chat = m.get("from"),m.get("chat")
        if not isinstance(sender,dict) or not isinstance(chat,dict):
            return 400
        if sender.get("is_bot") is not False or chat.get("chat_type")!="PRIVATE":
            return 204
        ids = [sender.get("id"),chat.get("id"),m.get("message_id")]
        if not all(isinstance(s,str) and re.fullmatch("[a-zA-Z0-9_-]{1,128}",s) for s in ids):
            return 400
        now = self.clock()
        if self.allowed is not None and ids[0] not in self.allowed:
            return 403
        if not isinstance(m.get("date"),int) or abs(m["date"]-int(now*1000))>300000:
            return 403
        text = m.get("text")
        if kind=="text" and (not isinstance(text,str) or len(text)>4096 or not text.startswith("/check ")):
            return 204
        key = hmac.digest(self.secret.encode(),":".join(ids[:2]).encode(),"sha256")
        msg = hashlib.sha256(key+ids[2].encode()).digest()
        with self.lock:
            if self.stopping:
                return 503
            for cache in (self.seen,self.limit,self.consent):
                for k in [k for k,v in cache.items() if v[0]<=now]:
                    del cache[k]
            if msg in self.seen:
                return 204
            expiry,count = self.limit.get(key,(now+60,0))
            if count>=10 or len(self.seen)>=4096 or self.jobs.full():
                return 429
            attachment = None
            result = None
            if kind!="text":
                if key not in self.consent:
                    return 204
                url = m.get({"image":"photo_url","voice":"voice_url","link":"link_url"}[kind])
                if not isinstance(url,str) or not 1<=len(url)<=4096:
                    return 400
                del self.consent[key]
                if kind=="link":
                    result = self.campaigns.merge_media(key,self.campaigns.snapshot(key),assess(url))
                    reply = result["risk"]+": "+result["action"]
                else:
                    attachment = kind,url,key,self.campaigns.snapshot(key)
                    reply = ""
            elif text.strip()=="/check media":
                self.consent[key] = (now+60,)
                reply = "Đồng ý kiểm tra một ảnh, liên kết hoặc giọng nói trong 60 giây tới. Không gửi OTP."
            else:
                body = text[7:]
                if body.strip()=="/clear":
                    self.campaigns.clear(key)
                    self.consent.pop(key,None)
                    reply = "Đã xóa ngữ cảnh."
                else:
                    result = self.campaigns.update(key,body,assess(body))
                    reply = result["risk"]+": "+result["action"]
            if self.record and result is not None:
                self.record(kind,result)
            self.limit[key] = expiry,count+1
            self.seen[msg] = (now+610,)
            self.jobs.put_nowait((ids[1],reply,attachment))
        return 200

    def stop(self):
        """Drain accepted jobs and release the delivery thread on shutdown."""
        with self.lock:
            if not self.stopping:
                self.stopping = True
                if not self.jobs.full():
                    self.jobs.put_nowait(None)

    def run(self):
        while True:
            if self.stopping and self.jobs.empty():
                return
            try:
                item = self.jobs.get(timeout=30)
            except queue.Empty:
                with self.lock:
                    for cache in (self.seen,self.limit,self.consent):
                        for k in [k for k,v in cache.items() if v[0]<=self.clock()]:
                            del cache[k]
                continue
            if item is None:
                self.jobs.task_done()
                return
            try:
                chat,reply,attachment = item
                if attachment:
                    try:
                        kind,url,key,pending = attachment
                        result = media_result(kind,url,self.hosts)
                        self.campaigns.merge_media(key,pending,result)
                        if self.record:
                            self.record(attachment[0],result)
                        reply = media_reply(result)
                    except Exception:
                        reply = "INSUFFICIENT_DATA: Không đọc được tệp. Không xác nhận giao dịch."
                    finally:
                        del attachment,url,key,pending
                if not self.deliver(chat,reply):
                    self.failed += 1
            except Exception:
                self.failed += 1
            finally:
                self.jobs.task_done()
                del item,chat
