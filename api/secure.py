"""Opt-in, loopback-only companion; no change to the v1 listener."""
import base64
from collections import defaultdict, deque
import hmac
import json
import os
import threading
import secrets
import re
from api.campaign import Campaigns, apply_callback
from time import monotonic, perf_counter
from concurrent.futures import ThreadPoolExecutor, TimeoutError as FutureTimeout
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from pathlib import Path
from api.server import assess
from api.vault import Vault
from api.competition import enabled, Window
from api.mobile_users import Accounts, validate_credentials
from api.capabilities import prepare_scanner, snapshot
from api.zalo_v2 import Bot,send

ROOT = Path(__file__).resolve().parents[1]


class Handler(BaseHTTPRequestHandler):
    timeout = 10

    def log_message(self,*args):
        pass

    def reply(self,status,obj=None):
        if getattr(self,"sample",None) is not None:
            role,source,start = self.sample
            self.sample = None
            with self.server.metrics_lock:
                self.server.metrics[role,source].append(((perf_counter()-start)*1000,status>=400))
        html = isinstance(obj,bytes)
        data = obj if html else json.dumps(obj).encode() if obj is not None else b""
        self.send_response(status)
        self.send_header("Content-Type","text/html; charset=utf-8" if html else "application/json")
        self.send_header("Cache-Control","no-store")
        self.send_header("X-Content-Type-Options","nosniff")
        self.send_header("Content-Security-Policy","default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'")
        if status!=204:
            self.send_header("Content-Length",str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path=="/api/v2/health":
            return self.reply(200,{"api":"ready","zalo":self.server.zalo_state})
        if self.path=="/api/v2/capabilities":
            core = self.server.core_only
            return self.reply(200,{"profile":"core" if core else "full",
                                   "modules":snapshot(core),"zalo":self.server.zalo_state})
        if self.path=="/":
            html=(ROOT/"api/soc.html").read_bytes()
            if self.server.core_only:
                html=html.replace(b'<main>',b'<main data-profile="core">',1)
            return self.reply(200,html)
        return self.reply(404)

    def do_POST(self):
        upload = self.path in ("/api/v2/file","/api/v2/video")
        if upload and not self.server.upload_slots.acquire(False):
            self.close_connection = True
            return self.reply(429)
        try:
            return self.dispatch()
        except (ValueError,TypeError,RecursionError,KeyError,UnicodeError):
            return self.reply(400)
        except Exception:
            return self.reply(503)
        finally:
            if upload:
                self.server.upload_slots.release()

    def reject_post(self):
        # On Windows, closing with unread request bytes can reset the socket
        # before the client receives its 403. Drain a bounded body after replying,
        # without parsing or retaining it.
        self.close_connection = True
        self.reply(403)
        length = self.headers.get("Content-Length", "")
        if self.headers.get("Transfer-Encoding") or not (length.isascii() and length.isdecimal() and len(length) <= 7):
            return
        remaining = int(length)
        if remaining > 6_000_000:
            return
        deadline = monotonic() + self.timeout
        try:
            while remaining:
                wait = deadline - monotonic()
                if wait <= 0:
                    break
                self.connection.settimeout(wait)
                chunk = self.rfile.read1(min(remaining, 65536))
                if not chunk:
                    break
                remaining -= len(chunk)
        except OSError:
            pass

    def dispatch(self):
        service = self.server
        if self.path == "/api/v2/login":
            return self.login()
        hook = self.path=="/api/v2/zalo"
        if hook:
            header = self.headers.get("X-Bot-Api-Secret-Token","")
            if not service.bot or not hmac.compare_digest(header.encode(),service.bot.secret.encode()):
                return self.reject_post()
        else:
            auth = self.headers.get("Authorization","").encode()
            mobile = None
            signed_in = auth.startswith(b"Session ")
            if signed_in:
                with service.session_lock:
                    expiry, credential = service.sessions.get(auth, (0, b""))
                if expiry <= monotonic():
                    return self.reject_post()
                if isinstance(credential,tuple):
                    mobile = credential[1]
                else:
                    auth = b"Bearer " + credential
            owner = hmac.compare_digest(auth,b"Bearer "+service.owner)
            judge = bool(service.judge and hmac.compare_digest(auth,b"Bearer "+service.judge))
            demo_action = self.path in ("/api/v2/demo/history","/api/v2/demo/resolve")
            if demo_action and not (judge and signed_in):
                return self.reject_post()
            if (self.path.startswith("/api/v2/accounts/") or self.path=="/api/v2/botcheck") and not (owner and signed_in):
                return self.reject_post()
            if self.path == "/api/v2/review" and not (signed_in and (judge or owner)):
                return self.reject_post()
            if judge and not demo_action and self.path not in ("/api/v2/events","/api/v2/sms","/api/v2/audio","/api/v2/image","/api/v2/file","/api/v2/video","/api/v2/clear","/api/v2/logout","/api/v2/metrics","/api/v2/graph","/api/v2/review"):
                return self.reject_post()
            if mobile is not None and self.path not in {"/api/v2/"+r for r in
                    ("events","sms","audio","image","file","video","clear","logout","graph","forget")}:
                return self.reject_post()
            if mobile is None and not owner and not judge and not (self.path=="/api/v2/events" and service.viewer and
                                  hmac.compare_digest(auth,b"Bearer "+service.viewer)):
                return self.reject_post()
        size = int(self.headers.get("Content-Length","0"))
        if self.headers.get_content_type()!="application/json" or self.headers.get("Transfer-Encoding"):
            return self.reply(415)
        uploads = {"/api/v2/file":12*2**20, "/api/v2/video":24*2**20}
        limit = 65536 if hook else 6000000
        if self.path.startswith("/api/v2/accounts/") or self.path in ("/api/v2/botcheck", "/api/v2/review") or (not hook and demo_action):
            limit = 2048
        if self.path in uploads:
            limit = uploads[self.path]*4//3 + 1024
        if not 0<size<=limit:
            return self.reply(413)
        payload = json.loads(self.rfile.read(size))
        if not isinstance(payload,dict):
            return self.reply(400)
        if hook:
            return self.reply(service.bot.accept(header,payload))
        if self.path == "/api/v2/review":
            from api import verification_review
            available = not service.core_only and verification_review.enabled()
            if not payload:
                return self.reply(200, {"enabled": available})
            codes = verification_review.categories(payload)
            if not available:
                return self.reply(503)
            if not service.review_limit.accept("verification") or not service.review_slot.acquire(False):
                return self.reply(429)
            try:
                priority = verification_review.prioritize(codes)
            finally:
                service.review_slot.release()
            return self.reply(200, {"priority": priority}) if priority else self.reply(503)
        if self.path=="/api/v2/botcheck":
            if payload:
                return self.reply(400)
            if not service.probe_limit.accept("owner"):
                return self.reply(429)
            from api.zalo_probe import connection_status
            result="disabled" if service.core_only else connection_status()
            return self.reply(200,{"diagnostic":result,"state":service.zalo_state})
        if self.path=="/api/v2/accounts/status":
            if set(payload)!={"username","enabled"}:
                return self.reply(400)
            if not service.provision_limit.accept("owner"):
                return self.reply(429)
            with service.account_lock:
                identity=service.accounts.set_enabled(payload["username"],payload["enabled"])
                if identity is not None and not payload["enabled"]:
                    with service.session_lock:
                        service.sessions={k:v for k,v in service.sessions.items() if v[1]!=("user",identity)}
            return self.reply(204 if identity is not None else 404)
        if self.path=="/api/v2/accounts/create":
            if set(payload)!={"username","password"}:
                return self.reply(400)
            name,password = payload["username"],payload["password"]
            validate_credentials(name,password)
            if not service.provision_limit.accept("owner"):
                return self.reply(429)
            if not service.accounts.create(name,password):
                return self.reply(409)
            return self.reply(201,{"account":"user"})
        if self.path == "/api/v2/logout":
            with service.session_lock:
                removed = service.sessions.pop(self.headers["Authorization"].encode(), None)
            return self.reply(204 if removed else 403)
        if (judge or mobile is not None) and payload.get("retain"):
            return self.reply(403)
        vault = service.judge_vault if judge else service.vault
        if demo_action:
            history = self.path.endswith("/history")
            allowed = {"id"} if history else {"id","status"}
            if set(payload)-allowed or not isinstance(payload.get("id"),str):
                return self.reply(400)
            if not service.demo_limits.accept("judge"):
                return self.reply(429)
            if history:
                return self.reply(200,service.judge_vault.history(payload["id"]))
            service.judge_vault.resolve(payload["id"],payload.get("status","RESOLVED"))
            return self.reply(204)
        role = "judge" if judge else "owner"
        if mobile is not None:
            role = mobile
            vault = service.accounts.vault(mobile)
            if self.path=="/api/v2/forget":
                vault.forget(payload["id"])
                return self.reply(204)
        conversation = payload.get("conversationId")
        if conversation is not None:
            if not isinstance(conversation,str) or not re.fullmatch(r"[a-zA-Z0-9_-]{1,64}",conversation):
                return self.reply(400)
            scope = hmac.digest(auth, self.headers.get("Authorization","").encode()+b":"+conversation.encode(), "sha256")
        if self.path=="/api/v2/clear":
            if not conversation:
                return self.reply(400)
            service.campaigns.clear(scope)
            return self.reply(204)
        if self.path=="/api/v2/events":
            return self.reply(200,vault.feed())
        if self.path=="/api/v2/graph":
            if payload:
                return self.reply(400)
            if not service.graph_limits.accept(role):
                return self.reply(429)
            from api.intelligence import summarize
            return self.reply(200,summarize(vault.feed()))
        if self.path=="/api/v2/history":
            return self.reply(200,vault.history(payload["id"]))
        if self.path=="/api/v2/metrics":
            with service.metrics_lock:
                samples = {k:list(v) for (role,k),v in service.metrics.items() if role==judge}
            result = {}
            for name,rows in samples.items():
                n = len(rows)
                ms = sorted(ms for ms,_ in rows)
                result[name] = dict(n=n,errors=sum(error for _,error in rows),
                                    p50Ms=round(ms[(50*n-1)//100],2),
                                    p95Ms=round(ms[(95*n-1)//100],2))
            return self.reply(200,result)
        if self.path=="/api/v2/resolve":
            vault.resolve(payload["id"],payload.get("status","RESOLVED"))
            return self.reply(204)
        if self.path=="/api/v2/evidence":
            raw,digest = vault.read(payload["id"])
            return self.reply(200,{"sha256":digest,"base64":base64.b64encode(raw).decode()})
        source = self.path.removeprefix("/api/v2/")
        if service.core_only and source in ("audio","video","image"):
            return self.reply(503,{"risk":"INSUFFICIENT_DATA","evidence":["MODULE_UNAVAILABLE"]})
        if self.path!="/api/v2/"+source or source not in ("sms","audio","image","file","video"):
            return self.reply(404)
        if self.path in uploads:
            if payload.get("retain"):
                return self.reply(422)
            extension = payload.get("filename","")
            if set(payload)-{"base64","filename","retain"} or not re.fullmatch(r"(?:\.[a-z0-9]{1,12})?",extension):
                return self.reply(400)
            if source=="video" and extension!=".mp4":
                return self.reply(400)
        if mobile is None:
            self.sample = judge,source,perf_counter()
        callback = payload.get("callback","unknown")
        if callback not in ("unknown","match","mismatch","unreachable"):
            return self.reply(400)
        if not service.limits.accept(role) or not service.slots.acquire(False):
            return self.reply(429)
        release = True
        try:
            if source=="sms":
                body = payload["body"]
                if not isinstance(body,str) or len(body)>16000 or not body.strip():
                    return self.reply(400)
                result = assess(body)
                if conversation:
                    service.campaigns.update(scope,body,result)
                raw = body.encode()
            else:
                raw = base64.b64decode(payload["base64"],validate=True)
                if not raw:
                    return self.reply(400)
                if source=="file":
                    from functools import partial
                    from api.guard import scan
                    analyze = partial(scan,extension=extension,use_clam=not service.core_only)
                elif source=="video":
                    from api.video import analyze
                elif source=="audio":
                    from api.voice import analyze_audio
                    analyze = analyze_audio
                else:
                    from api.media import analyze_image
                    analyze = analyze_image
                if conversation:
                    pending = service.campaigns.snapshot(scope)
                task = service.executor.submit(analyze,raw)
                try:
                    result = task.result(timeout=service.inference_timeout)
                except FutureTimeout:
                    release = False
                    task.add_done_callback(lambda _:service.slots.release())
                    return self.reply(504,{"risk":"INSUFFICIENT_DATA","evidence":["MODEL_TIMEOUT"]})
                except OSError:
                    return self.reply(400)
                if conversation:
                    service.campaigns.merge_media(scope,pending,result)
            retain = payload.get("retain") is True
            if retain and source=="sms":
                from api.server import normalize
                if re.search(r"otp|mat[\W_]*khau|password|passcode|ma pin|ma xac (?:thuc|nhan)|\d{4,}",normalize(body)):
                    return self.reply(422)
            if retain and source != "sms":
                return self.reply(422)
            apply_callback(result,callback)
            key = vault.add(source,result,raw if retain else None)
            return self.reply(200,dict(result,id=key))
        finally:
            if release:
                service.slots.release()


    def login(self):
        service = self.server
        if not service.login_limit.accept("loopback"):
            return self.reply(429)
        size = int(self.headers.get("Content-Length","0"))
        if not 0 < size <= 2048 or self.headers.get("Transfer-Encoding") or self.headers.get_content_type() != "application/json":
            return self.reply(400)
        data = json.loads(self.rfile.read(size))
        if not isinstance(data,dict) or not isinstance(data.get("password"),str):
            return self.reply(400)
        role = data.get("account")
        if role=="user":
            # Serialize login and suspension through session issuance, not socket I/O.
            with service.account_lock:
                identity=service.accounts.login(data.get("username"),data["password"])
                ticket=self.issue(("user",identity)) if identity else None
            if not ticket:
                return self.reply(403)
        else:
            # Older clients omit the alias. It never determines the role or replaces a password.
            if role not in ("owner","judge") or data.get("username", "phantom") != "phantom":
                return self.reply(403)
            expected = service.passwords.get(role)
            credential = getattr(service,role)
            if not credential or not expected or not hmac.compare_digest(expected,data["password"].encode()):
                return self.reply(403)
            ticket=self.issue(credential)
        return self.reply(200,{"session":ticket,"account":role})

    def issue(self,credential):
        service=self.server
        ticket = "Session " + secrets.token_urlsafe(32)
        with service.session_lock:
            now = monotonic()
            service.sessions = {k:v for k,v in service.sessions.items() if v[0] > now}
            service.sessions[ticket.encode()] = now+1800,credential
        return ticket


class LocalServer(ThreadingHTTPServer):
    def server_close(self):
        if getattr(self,"https",None):
            self.https.shutdown()
            self.https.server_close()
            self.https=None
        if getattr(self,"bot",None):
            self.bot.stop()
        if hasattr(self,"executor"):
            self.executor.shutdown(wait=False,cancel_futures=True)
        super().server_close()


def create(path,key,owner,viewer="",port=0,judge="",*,core_only=False):
    if len(owner)<24 or viewer and (len(viewer)<24 or viewer==owner):
        raise ValueError("Use separate strong tokens")
    if judge and (len(judge)<24 or judge in (owner,viewer)):
        raise ValueError("Use a distinct judge credential")
    vault = Vault(path,key)
    server = LocalServer(("127.0.0.1",port),Handler)
    server.core_only = core_only
    server.accounts = Accounts(path,key)
    server.account_lock = threading.Lock()
    server.executor = ThreadPoolExecutor(max_workers=2)
    server.inference_timeout = 40
    server.owner,server.viewer = owner.encode(),viewer.encode()
    server.judge = judge.encode()
    server.judge_vault = None
    if judge:
        digest = hmac.digest(key,b"judge:"+server.judge,"sha256")
        server.judge_vault = Vault(str(path)+"."+digest.hex()[:20]+".sqlite",hmac.digest(key,digest,"sha256"))
    server.limits = Window()
    server.login_limit = Window(10)
    server.provision_limit = Window(10)
    server.probe_limit = Window(4)
    server.review_limit = Window(6)
    server.review_slot = threading.BoundedSemaphore(1)
    server.demo_limits = Window(60)
    server.graph_limits = Window(12)
    server.session_lock = threading.Lock()
    server.sessions = {}
    server.metrics_lock = threading.Lock()
    server.metrics = defaultdict(lambda:deque(maxlen=256))
    server.campaigns = Campaigns()
    server.passwords = {}
    for role in ("owner","judge"):
        password = os.getenv("UTH_"+role.upper()+"_PASSWORD","").encode()
        if len(password)>=12:
            server.passwords[role] = password
    if len(set(server.passwords.values())) != len(server.passwords):
        server.server_close()
        raise ValueError("Use distinct account passwords")
    server.slots = threading.BoundedSemaphore(2)
    server.upload_slots = threading.BoundedSemaphore(2)
    server.vault,server.bot = vault,None
    server.zalo_state = "off"
    if not core_only:
        prepare_scanner()
    return server


if __name__=="__main__":
    env = os.environ
    vault_path = ROOT/"research/incidents.sqlite"
    if env.get("UTH_EPHEMERAL_DEMO")=="1":
        import tempfile
        demo_dir = tempfile.TemporaryDirectory(dir=ROOT/"research/audio-cache")
        vault_path = Path(demo_dir.name)/"incidents.sqlite"
        print("Temporary demo vault: synthetic data only, not retained after shutdown.",flush=True)
    server = create(vault_path,bytes.fromhex(env["UTH_KEY_HEX"]),
                    env["UTH_OWNER"],env.get("UTH_VIEWER",""),8091,env.get("UTH_JUDGE",""))
    from api.transport_tls import start_https
    try:
        tls_listener = start_https(server,env)
    except (OSError,ValueError):
        server.server_close()
        raise SystemExit("TLS configuration invalid. Server not started.") from None
    if tls_listener:
        print("Additional TLS listener on loopback port",tls_listener.server_port,flush=True)
    if env.get("ZALO_BOT_TOKEN") and env.get("ZALO_WEBHOOK_SECRET") and env.get("ZALO_MODE","webhook")=="webhook":
        server.bot = Bot(env["ZALO_WEBHOOK_SECRET"],lambda chat,text:send(env["ZALO_BOT_TOKEN"],chat,text),
                         hosts=env.get("ZALO_MEDIA_HOSTS","").split(","),
                         record=lambda kind,result:server.vault.add("zalo:"+kind,result),
                         allowed=set(env.get("ZALO_COMPETITION_IDS","").split(",")) if enabled() else None)
        threading.Thread(target=server.bot.run,daemon=True).start()
        server.zalo_state = "webhook-local"
    elif env.get("ZALO_MODE")=="poll":
        from api.zalo_probe import probe
        def poll():
            def ready():
                server.zalo_state = "polling"
                print("Zalo: polling",flush=True)
            message,_ = probe(True, ready, lambda kind,result:server.vault.add("zalo:"+kind,result))
            server.zalo_state = "unavailable"
            print(message,flush=True)
        server.zalo_state = "checking"
        threading.Thread(target=poll,daemon=True).start()
    print("Mini SOC + API ready: http://127.0.0.1:8091/ | Zalo: "+server.zalo_state,flush=True)
    def cleanup():
        import time
        while True:
            time.sleep(60)
            try:
                server.vault.feed()
                if server.judge_vault:
                    server.judge_vault.feed()
            except Exception:
                print("Vault maintenance failed; verify audit integrity.",flush=True)
    threading.Thread(target=cleanup,daemon=True).start()
    with server:
        if env.get("UTH_OPEN_SOC")=="1":
            import webbrowser
            threading.Thread(target=webbrowser.open,args=("http://127.0.0.1:8091/",),daemon=True).start()
        server.serve_forever()
