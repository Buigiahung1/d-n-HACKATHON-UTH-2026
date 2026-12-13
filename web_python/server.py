"""SMS Guard local web inbox. Run with Python 3.10+."""
import gzip
import hashlib
import html
import json
import math
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import threading
import time
from collections import Counter
from contextlib import closing
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlencode, urlsplit

HERE = Path(__file__).resolve().parent
MODEL = HERE.parent / "model"
sys.path.insert(0, str(HERE.parent))
sys.path.insert(0, str(MODEL / "scripts"))
from sms_preprocessing import preprocess_message
from model.urlguard.runtime import analyze_message as analyze_evidence, URL_PATTERN

try:
    with gzip.open(MODEL / "group_cv_v1/android_weights.json.gz", "rt", encoding="utf8") as f:
        weights = json.load(f)
    if weights['preprocessing'] != '1.1.0': raise ValueError('schema mismatch')
except (OSError, ValueError, KeyError):
    weights = None
DB = Path(os.getenv("LOCALAPPDATA", Path.home())) / "SMSGuardWeb" / "inbox.sqlite"
HOST = "127.0.0.1:8770"
esc = html.escape
lock = threading.Lock()
selected = None
status = "Chưa bật đồng bộ"


def score(body):
    if weights is None: raise RuntimeError('SMS model unavailable')
    text = re.sub(r"\s{2,}", " ", preprocess_message(body).lower())
    counts = Counter(text[i:i+n] for n in range(weights["min_n"], weights["max_n"]+1)
                     for i in range(len(text)-n+1))
    norm = dot = 0.0
    for gram, count in counts.items():
        pair = weights["features"].get(gram)
        if pair:
            value = (1 + math.log(count)) * pair[0]
            norm += value * value
            dot += value * pair[1]
    return 1 / (1 + math.exp(-weights["intercept"] - (dot / math.sqrt(norm) if norm else 0)))


def connection():
    db = sqlite3.connect(DB, timeout=30)
    db.row_factory = sqlite3.Row
    return db


def init():
    DB.parent.mkdir(exist_ok=True)
    with closing(connection()) as db:
        db.execute("CREATE TABLE IF NOT EXISTS sms(id INTEGER PRIMARY KEY AUTOINCREMENT, src TEXT UNIQUE, sender TEXT, body TEXT, received INTEGER, risk REAL, gov INTEGER)")
        columns = {row[1] for row in db.execute('PRAGMA table_info(sms)')}
        if 'analysis_json' not in columns:
            db.execute("ALTER TABLE sms ADD COLUMN analysis_json TEXT NOT NULL DEFAULT '{}'")
        if 'aggregate_risk' not in columns:
            db.execute("ALTER TABLE sms ADD COLUMN aggregate_risk TEXT NOT NULL DEFAULT 'INSUFFICIENT'")
        db.commit()


def save(db, key, sender, body, date):
    if key and db.execute("SELECT 1 FROM sms WHERE src=?", (key,)).fetchone():
        return
    domains = {"VNEID": ("vneid.gov.vn","dancuquocgia.gov.vn"), "BHXHVN": ("baohiemxahoi.gov.vn","vss.gov.vn")}.get(sender.upper(), ())
    gov = bool(domains)
    for raw in re.findall(r"(?:\w+://|\bwww\.)[^\s<>]+", body, re.I):
        try:
            url = urlsplit(raw.rstrip(".,;)"))
            gov = gov and url.scheme == "https" and not url.username and any(url.hostname == d or (url.hostname or "").endswith("."+d) for d in domains)
        except ValueError:
            gov = False
    try: probability = score(body)
    except (RuntimeError, KeyError, ValueError): probability = None
    evidence = analyze_evidence(body, lambda _sender, _body: dict(
        model='group_cv_v1', riskScore=probability, isSpam=probability>=weights['threshold'], threshold=weights['threshold']))
    # Analyze original in memory, then remove full URLs before persistence.
    protected = preprocess_message(URL_PATTERN.sub('[URL]', body))
    db.execute("INSERT OR IGNORE INTO sms(src,sender,body,received,risk,gov,analysis_json,aggregate_risk) VALUES(?,?,?,?,?,?,?,?)",
               (key, sender, protected, date, probability, int(gov), json.dumps(evidence,ensure_ascii=False), evidence['risk']))


def adb(*args):
    path = shutil.which("adb") or Path(os.getenv("TEMP", ".")) / "smsguard-tan-android-tools/android-sdk/platform-tools/adb.exe"
    if not Path(path).is_file():
        raise ValueError("Cần Android Platform Tools (adb) trên máy tính.")
    p = subprocess.run([str(path), *args], capture_output=True, timeout=120)
    if p.returncode:
        raise ValueError("ADB không truy cập được điện thoại. Kiểm tra kết nối và quyền trên máy.")
    return p.stdout.decode("utf8", "replace").replace("\r\n", "\n")


def sync(serial):
    raw = adb("-s", serial, "exec-out", "content", "query", "--uri", "content://sms/inbox",
              "--projection", "_id:date:address:body")
    if raw.strip() == "No result found.":
        return 0
    pattern = r"(?m)^Row: \d+ _id=(\d+), date=(\d+), address=([^\n]*?), body="
    rows = list(re.finditer(pattern, raw))
    if not rows or rows[0].start() != 0:
        raise ValueError("Android chưa cho ADB đọc SMS. Kiểm tra quyền trên thiết bị hoặc dùng mục thêm tin.")
    source = hashlib.sha256(serial.encode()).hexdigest()
    with closing(connection()) as db, db:
        for i, row in enumerate(rows):
            end = rows[i+1].start() if i+1 < len(rows) else len(raw)
            save(db, source+":"+row[1], row[3], raw[row.end():end].rstrip("\n"), int(row[2]))
        return db.total_changes


def worker():
    global status
    while True:
        with lock:
            serial = selected
        if serial:
            try:
                count = sync(serial)
                result = f"{datetime.now():%H:%M:%S} · Thêm {count} tin"
            except (ValueError, OSError, subprocess.TimeoutExpired, sqlite3.Error) as err:
                result = str(err) if isinstance(err, ValueError) else "Đồng bộ gián đoạn. Sẽ thử lại."
            with lock:
                if selected == serial:
                    status = result
        time.sleep(5)


def page(title, content):
    zalo_origin = os.getenv("UTH_ZALO_DASHBOARD_ORIGIN", "").strip()
    zalo_link = ""
    if re.fullmatch(r"https://[A-Za-z0-9.-]+(?::[0-9]{1,5})?", zalo_origin):
        zalo_link = f'<p><a href="{esc(zalo_origin)}/#/bots">Bot Zalo AntiScam UTH</a></p>'
    return f'''<!doctype html><html lang="vi"><meta charset=utf-8><meta name=viewport content="width=device-width, initial-scale=1"><title>{title} · SMS Guard</title><style>
    *{{box-sizing:border-box}}body{{font:16px/1.5 system-ui;background:#f0f5f2;color:#183b32;margin:0}}main{{max-width:46rem;margin:auto;padding:1.3rem}}section,article,form.card{{background:white;padding:1rem;margin:1rem 0;border:1px solid #c9dbd1;border-radius:12px}}a{{color:#075746}}button,input,textarea{{font:inherit;padding:.55rem}}button{{cursor:pointer}}input,textarea{{width:100%;margin-bottom:.5rem}}nav{{display:flex;flex-wrap:wrap;gap:1rem}}p{{overflow-wrap:anywhere}}small{{color:#49665c}}.body{{white-space:pre-wrap}}summary{{cursor:pointer}}</style><main><small>SMS GUARD</small><h1>{title}</h1>{zalo_link}{content}</main></html>'''


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def output(self, body, kind="text/html", code=200):
        data = body.encode()
        self.send_response(code)
        self.send_header("Content-Type", kind+"; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.headers.get("Host") != HOST:
            return self.send_error(403)
        path = urlsplit(self.path)
        q = parse_qs(path.query)
        threshold = weights["threshold"] if weights else 1.0
        with closing(connection()) as db:
            if path.path == "/alerts":
                try:
                    after = int(q.get("after", ["0"])[0])
                except ValueError:
                    return self.send_error(400)
                latest = db.execute("SELECT coalesce(max(id),0) FROM sms").fetchone()[0]
                ids = [r[0] for r in db.execute("SELECT id FROM sms WHERE id>? AND id<=? AND (risk>=? OR aggregate_risk='HIGH') ORDER BY id LIMIT 50",(after,latest,threshold))]
                return self.output(json.dumps(dict(ids=ids,status=status,latest=latest)), "application/json")
            if path.path == "/app.js":
                return self.output((HERE/"app.js").read_text("utf8"), "text/javascript")
            if re.fullmatch(r"/case/\d+", path.path):
                row = db.execute("SELECT * FROM sms WHERE id=?", (path.path.split("/")[-1],)).fetchone()
                if not row:
                    return self.send_error(404)
                body = re.sub(r'https://[^\s<>"\']+', lambda m: '<a href="'+m[0]+'" target="_blank" rel="noopener noreferrer">'+m[0]+'</a>', esc(row["body"]))
                evidence = json.loads(row['analysis_json'])
                sms_score = f'{row["risk"]:.1%}' if row['risk'] is not None else 'chưa khả dụng'
                reasons = '<br>'.join(esc(f"{c['threat_type']} · {c['risk']} · {c['check_status']} · {c['engine']}: {c['reason']}") for c in evidence.get('checks', []))
                return self.output(page(f'Hồ sơ #{row["id"]}', f'<a href="/">← Hộp thư</a><article><b>{esc(row["sender"])}</b><p>{label(row)}</p><small>{stamp(row)} · Điểm mô hình SMS {sms_score}</small><p class="body">{body}</p><p>{reasons}</p></article>'))
            if path.path != "/":
                return self.send_error(404)
            filt = q.get("filter", ["all"])[0]
            where = {"spam":" WHERE (risk>=? OR aggregate_risk='HIGH')", "gov":" WHERE gov=1"}.get(filt,"")
            try:
                offset = max(0,int(q.get("offset",["0"])[0]))
            except ValueError:
                return self.send_error(400)
            args = (threshold,) if filt=="spam" else ()
            latest = db.execute("SELECT coalesce(max(id),0) FROM sms").fetchone()[0]
            rows = list(db.execute("SELECT * FROM sms"+where+" ORDER BY received DESC,id DESC LIMIT 51 OFFSET ?", (*args,offset)))
        items = "".join(f'<article><a href="/case/{r["id"]}"><b>{esc(r["sender"])}</b></a> · {label(r)}<p>{esc(r["body"][:120])}</p><small>{stamp(r)}</small></article>' for r in rows[:50])
        nav = "".join(f'<a href="/?filter={k}">{v}</a>' for k,v in (("all","Tất cả"),("gov","Cơ quan nhà nước"),("spam","Nghi spam")))
        more = '<a href="/?'+esc(urlencode(dict(filter=filt,offset=offset+50)))+'">Tin cũ hơn →</a>' if len(rows)>50 else ''
        notice = esc(q.get("notice",[""])[0])
        self.output(page("Hộp thư", f'''<nav>{nav}</nav><p role=status>{notice}</p><section><b>SMS trên Android</b><p id=status>{esc(status)}</p>
        <form action="/sync" method=post><button name=mode value="on">Đồng bộ từ điện thoại</button> <button name=mode value="off">Dừng</button></form>
        <small>Đọc SMS đến còn trên một điện thoại đã cho phép ADB. Bản sao lưu trên máy tính này.</small></section>
        <details><summary>Thêm tin từ iPhone hoặc nhập tay</summary><form class=card method=post action="/add"><label>Người gửi<input name=sender maxlength=120 required></label><label>Nội dung<textarea name=body rows=4 maxlength=16000 required></textarea></label><button>Phân tích và lưu hồ sơ</button></form></details>
        <p><button id=notify>Bật thông báo khi mở web</button></p><div id=alerts data-last="{latest}" aria-live=polite></div>{items or "<p>Chưa có tin trong mục này.</p>"}{more}<script src="/app.js"></script>'''))

    def do_POST(self):
        global selected, status
        if self.headers.get("Host") != HOST or self.headers.get("Origin") != "http://"+HOST:
            return self.send_error(403)
        size = int(self.headers.get("Content-Length",0))
        if not 0 < size <= 200000:
            return self.send_error(413)
        fields = parse_qs(self.rfile.read(size).decode())
        try:
            if self.path == "/add":
                sender = fields.get("sender",[""])[0].strip()
                body = fields.get("body",[""])[0].strip()
                if not sender or not body or len(body)>16000 or len(sender)>120:
                    raise ValueError("Kiểm tra người gửi và nội dung tin.")
                with closing(connection()) as db, db:
                    save(db,None,sender,body,int(time.time()*1000))
                    target = "/case/"+str(db.execute("SELECT last_insert_rowid()").fetchone()[0])
            elif self.path == "/sync":
                serial = None
                if fields.get("mode")==["on"]:
                    devices = re.findall(r"(?m)^([^\s]+)\s+device\s*$", adb("devices"))
                    if len(devices)!=1:
                        raise ValueError("Cần kết nối đúng một điện thoại Android và cho phép gỡ lỗi USB.")
                    serial = devices[0]
                with lock:
                    selected = serial
                    status = "Đang chờ đọc SMS…" if serial else "Đã dừng đồng bộ"
                target = "/"
            else:
                return self.send_error(404)
        except (ValueError, subprocess.TimeoutExpired, OSError) as err:
            target = "/?"+urlencode(dict(notice=str(err) if isinstance(err,ValueError) else "Chưa kết nối được thiết bị."))
        self.send_response(303)
        self.send_header("Location",target)
        self.end_headers()


def label(row):
    tags = []
    if row["gov"]:
        tags.append("Khớp tên và miền cơ quan · chưa xác thực người gửi")
    if weights and row['risk'] is not None and row["risk"] >= weights["threshold"]:
        tags.append("Nghi spam")
    if row['aggregate_risk'] == 'HIGH':
        tags.append('Có tín hiệu nguy cơ cao')
    elif row['aggregate_risk'] == 'INSUFFICIENT':
        tags.append('Chưa kiểm tra đầy đủ')
    return " · ".join(tags) or "Chưa phát hiện trong phần đã kiểm tra"


def stamp(row):
    return datetime.fromtimestamp(row["received"]/1000).strftime("%d/%m/%Y %H:%M")


if __name__ == "__main__":
    init()
    server = ThreadingHTTPServer(("127.0.0.1",8770), Handler)
    threading.Thread(target=worker,daemon=True).start()
    print("SMS Guard: http://"+HOST, flush=True)
    server.serve_forever()
