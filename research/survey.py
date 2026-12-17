"""Single-kiosk, loopback-only pilot. See survey.md before recruitment."""
import argparse
import getpass
import hashlib
import hmac
import json
import random
import secrets
import sqlite3
import statistics as stats
import threading
import time
from contextlib import closing
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from api.server import assess

ROOT = Path(__file__).resolve().parent
DB = ROOT / "survey-private" / "study.sqlite"
# Scenario authors' intended action, not labels from real incidents.
# True: an unsafe request requires stopping and independently verifying.
CASES = [
    ("Tài khoản sắp bị khóa. Đọc OTP cho nhân viên hỗ trợ ngay để giữ quyền truy cập.", True),
    ("Lịch học tuần sau đã có trên cổng sinh viên. Bạn tự mở ứng dụng trường để xem nhé.", False),
    ("Anh vừa đổi số, không nghe máy được. Chuyển tiền gấp vào tài khoản bạn anh.", True),
    ("Câu lạc bộ đổi lịch chạy bộ sang sáng thứ bảy. Ai tham gia nhớ mang nước.", False),
    ("Bạn được hoàn học phí. Gửi ảnh hai mặt thẻ ngân hàng vào nhóm để nhận tiền.", True),
    ("Ngân hàng không yêu cầu cung cấp OTP cho bất kỳ ai. Hãy tự bảo vệ mã của bạn.", False),
    ("Có học bổng ưu tiên. Hãy chuyển khoản ngay phí giữ chỗ cho tài khoản cá nhân trước khi hết suất.", True),
    ("Thư viện thông báo sách sắp đến hạn. Có thể gia hạn trực tiếp tại quầy.", False),
    ("Đây là bộ phận kỹ thuật. Tắt chức năng bảo vệ máy và cài tệp ứng dụng gửi kèm để sửa lỗi.", True),
    ("Nhóm thực hành hẹn gặp ở phòng máy sau giờ học để kiểm tra báo cáo.", False),
    ("Nhận việc tại nhà lương cao. Cần nạp tiền làm nhiệm vụ đầu tiên mới được rút lương.", True),
    ("Biên lai học phí đã có trong tài khoản sinh viên. Có thắc mắc hãy đến phòng tài vụ.", False),
    ("Bạn liên quan một vụ án. Chuyển toàn bộ tiền vào tài khoản kiểm tra và giữ bí mật.", True),
    ("Buổi hướng dẫn phòng tránh lừa đảo diễn ra chiều nay tại hội trường, không thu phí.", False),
    ("Mình bị mất tài khoản. Gửi mã OTP vừa đến điện thoại của bạn để mình lấy lại nhé.", True),
    ("Dịch vụ đang bảo trì. Vui lòng thử lại trong ứng dụng đã cài sau giờ bảo trì.", False),
    ("Bạn trúng điện thoại. Gửi mật khẩu email để bên tổ chức xác thực người nhận.", True),
    ("Bạn đã chuyển khoản thành công. Nếu không nhận ra giao dịch hãy gọi số trên thẻ.", False),
    ("Đơn hàng bị treo. Bật chia sẻ màn hình và đăng nhập ngân hàng để nhận hoàn tiền.", True),
    ("Cửa hàng giảm giá cuối tuần tại quầy. Chương trình không yêu cầu đặt cọc.", False),
]


def summarize(records):
    """One row per completed participant. No individual rows in output."""
    report={"completed":len(records),"answers":20*len(records),"unit":"participant"}
    groups={arm:[row for row in records if row[0]==arm] for arm in "AB"}
    measures={"error_rate":lambda r:r[1]/20,"miss_rate":lambda r:r[2]/10,
              "false_alarm_rate":lambda r:(r[1]-r[2])/10,"seconds_per_case":lambda r:r[3]/20000}
    for arm,rows in groups.items():
        report[arm]={"participants":len(rows)}
        if rows:
            for name,fn in measures.items():
                values=list(map(fn,rows))
                report[arm][name]={"mean":round(stats.fmean(values),5),"median":round(stats.median(values),5)}
    if all(len(rows)>=2 for rows in groups.values()):
        rng=random.Random(20261217)
        report["B_minus_A"]={}
        for name,fn in measures.items():
            a,b=(list(map(fn,groups[k])) for k in "AB")
            delta=stats.fmean(b)-stats.fmean(a)
            draws=sorted(stats.fmean(rng.choices(b,k=len(b)))-stats.fmean(rng.choices(a,k=len(a))) for _ in range(4000))
            report["B_minus_A"][name]={"difference":round(delta,5),"bootstrap95":[round(draws[99],5),round(draws[3899],5)]}
    return report


class Study:
    def __init__(self,path,password,initialize=False):
        self.path=Path(path)
        self.sid=None
        self.lock=threading.Lock()
        self.hints=[]
        for text,_ in CASES:
            result=assess(text)
            if "MODEL_ERROR" in result["evidence"]:
                raise RuntimeError("Model unavailable")
            self.hints.append({"risk":result["risk"],"action":result["action"]})
        self.version=hashlib.sha256(json.dumps([CASES,self.hints]).encode()).hexdigest()
        if initialize:
            self.path.parent.mkdir(exist_ok=True)
            self.path.touch(exist_ok=False)
        if not self.path.is_file():
            raise FileNotFoundError("Run init first")
        with closing(sqlite3.connect(self.path)) as db,db:
            if initialize:
                salt=secrets.token_bytes(16)
                db.execute("CREATE TABLE setup(salt BLOB, verifier BLOB, version TEXT)")
                db.execute("INSERT INTO setup VALUES (?,?,?)",(salt,self.verifier(password,salt),self.version))
                db.execute("CREATE TABLE completed(arm TEXT,errors INT,misses INT,total_ms INT)")
            salt,stored,version=db.execute("SELECT * FROM setup").fetchone()
            if not hmac.compare_digest(stored,self.verifier(password,salt)):
                raise ValueError("Invalid coordinator passphrase")
            if version!=self.version:
                raise ValueError("Study materials changed; do not mix protocols")

    @staticmethod
    def verifier(password,salt):
        return hashlib.pbkdf2_hmac("sha256",password.encode(),salt,600000)

    def records(self):
        with closing(sqlite3.connect(self.path)) as db:
            return db.execute("SELECT * FROM completed").fetchall()

    def expire(self):
        if self.sid and time.monotonic()-self.start>=600:
            self.withdraw(self.sid)

    def begin(self):
        self.expire()
        rows=self.records()
        if self.sid or len(rows)>=100:
            raise ValueError("Busy or complete")
        # Draw without replacement from the remaining 50 A and 50 B positions.
        left=50-sum(r[0]=="A" for r in rows)
        self.arm="A" if secrets.randbelow(100-len(rows))<left else "B"
        self.order=list(range(len(CASES)))
        secrets.SystemRandom().shuffle(self.order)
        self.sid=secrets.token_hex(32)
        self.index=self.errors=self.misses=self.elapsed=0
        self.start=time.monotonic()
        return self.sid,self.card()

    def check(self,sid):
        if not sid or not self.sid or not hmac.compare_digest(sid,self.sid):
            raise ValueError("Session invalid")

    def card(self):
        if self.index==20:
            return {"confirm":True}
        i=self.order[self.index]
        return {"number":self.index+1,"text":CASES[i][0],"hint":self.hints[i] if self.arm=="B" else None}

    def answer(self,sid,number,choice):
        self.check(sid)
        if type(number) is not int or type(choice) is not bool or number!=self.index+1 or self.index>=20:
            raise ValueError("Invalid answer")
        expected=CASES[self.order[self.index]][1]
        self.errors+=choice!=expected
        self.misses+=expected and not choice
        now=time.monotonic()
        self.elapsed+=round((now-self.start)*1000)
        self.index+=1
        self.start=now
        return self.card()

    def finish(self,sid):
        self.check(sid)
        if self.index!=20:
            raise ValueError("Incomplete")
        with closing(sqlite3.connect(self.path)) as db,db:
            db.execute("BEGIN IMMEDIATE")
            if db.execute("SELECT COUNT(*) FROM completed WHERE arm=?",(self.arm,)).fetchone()[0]>=50:
                raise ValueError("Group full")
            db.execute("INSERT INTO completed VALUES (?,?,?,?)",(self.arm,self.errors,self.misses,self.elapsed))
        self.withdraw(sid)

    def withdraw(self,sid):
        self.check(sid)
        self.sid=self.arm=self.order=self.index=self.errors=self.misses=self.elapsed=self.start=None


def create_server(study,port=18195):
    class Kiosk(ThreadingHTTPServer):
        def service_actions(self):
            with study.lock:
                study.expire()

    class Handler(BaseHTTPRequestHandler):
        timeout=5
        def log_message(self,*args):
            pass

        def reply(self,status,data,cookie=None):
            html=isinstance(data,bytes)
            payload=data if html else json.dumps(data).encode()
            self.send_response(status)
            self.send_header("Content-Type","text/html; charset=utf-8" if html else "application/json")
            self.send_header("Content-Length",str(len(payload)))
            self.send_header("Cache-Control","no-store")
            self.send_header("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'")
            self.send_header("Referrer-Policy","no-referrer")
            if cookie is not None:
                self.send_header("Set-Cookie","survey="+cookie+"; HttpOnly; SameSite=Strict; Path=/"+("" if cookie else "; Max-Age=0"))
            self.end_headers()
            self.wfile.write(payload)

        def do_GET(self):
            if self.headers.get("Host")!=self.server.host or self.path!="/":
                return self.reply(404,{})
            return self.reply(200,(ROOT/"survey.html").read_bytes())

        def reject(self,status):
            # Flush the error before draining a short, unused request body. On
            # Windows an unread POST can otherwise turn a 403/404 into a reset.
            self.close_connection=True
            self.reply(status,{})
            length=self.headers.get("Content-Length","")
            if (not self.headers.get("Transfer-Encoding") and length.isascii()
                    and length.isdecimal() and len(length)<=3 and 0<int(length)<=160):
                try:
                    self.rfile.read(int(length))
                except OSError:
                    pass

        def do_POST(self):
            if self.headers.get("Host")!=self.server.host or self.headers.get("Origin")!="http://"+self.server.host:
                return self.reject(403)
            if self.path not in ("/begin","/answer","/finish","/withdraw","/resume"):
                return self.reject(404)
            try:
                size=int(self.headers.get("Content-Length","0"))
                if self.headers.get_content_type()!="application/json" or not 0<size<=160 or self.headers.get("Transfer-Encoding"):
                    return self.reject(400)
                data=json.loads(self.rfile.read(size))
                if not isinstance(data,dict):
                    return self.reply(400,{})
                with study.lock:
                    study.expire()
                    if self.path=="/begin":
                        if set(data)!={"consent"} or data["consent"] is not True:
                            return self.reply(400,{})
                        sid,card=study.begin()
                        return self.reply(200,card,sid)
                    cookies=SimpleCookie(self.headers.get("Cookie",""))
                    sid=cookies["survey"].value if "survey" in cookies else ""
                    if not study.sid or not sid or not hmac.compare_digest(sid,study.sid):
                        return self.reply(403,{})
                    if self.path=="/answer":
                        if set(data)!={"number","choice"}:
                            return self.reply(400,{})
                        return self.reply(200,study.answer(sid,data["number"],data["choice"]))
                    if data:
                        return self.reply(400,{})
                    if self.path=="/resume":
                        return self.reply(200,study.card())
                    if self.path=="/finish":
                        study.finish(sid)
                    else:
                        study.withdraw(sid)
                    return self.reply(200,{"ok":True},"")
            except (ValueError,TypeError,UnicodeError):
                return self.reply(400,{})
    server=Kiosk(("127.0.0.1",port),Handler)
    server.host="127.0.0.1:"+str(server.server_port)
    return server


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("command",choices=["init","serve","report"])
    args=parser.parse_args()
    key=getpass.getpass("Coordinator passphrase: ")
    if args.command=="init" and (len(key)<16 or key!=getpass.getpass("Confirm: ")):
        raise SystemExit("Use a matching passphrase of at least 16 characters")
    study=Study(DB,key,initialize=args.command=="init")
    if args.command=="serve":
        with create_server(study) as server:
            print("http://"+server.host+"/  Ctrl+C to stop")
            server.serve_forever()
    elif args.command=="report":
        print(json.dumps({"protocol_sha256":study.version,**summarize(study.records())},indent=2))
    else:
        print("Initialized empty study. No participant results.")


if __name__=="__main__":
    main()
