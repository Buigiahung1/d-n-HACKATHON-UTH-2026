"""Single-owner local vault, read-only analyst view. No message content in timeline."""
import hashlib
import hmac
import json
import os
import sqlite3
import time
import uuid
from contextlib import closing, contextmanager
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


class Vault:
    def __init__(self,path,key,clock=time.time):
        if len(key)!=32:
            raise ValueError("Expected 256-bit key")
        self.path,self.clock = path,clock
        self.box = AESGCM(key)
        self.mac = hmac.digest(key,b"UTH audit v1","sha256")
        with closing(sqlite3.connect(path)) as db:
            db.executescript("""
            CREATE TABLE IF NOT EXISTS cases(id TEXT PRIMARY KEY,created INTEGER,source TEXT,
              risk TEXT,codes TEXT,status TEXT,expires INTEGER,digest TEXT,secret BLOB);
            CREATE TABLE IF NOT EXISTS audit(seq INTEGER PRIMARY KEY,entry TEXT,tag TEXT);
            """)

    @contextmanager
    def transaction(self, history=None, case_id=None):
        with closing(sqlite3.connect(self.path)) as db, db:
            db.row_factory = sqlite3.Row
            db.execute("PRAGMA secure_delete=ON")
            db.execute("BEGIN IMMEDIATE")
            prev = ""
            expected = {}
            for row in db.execute("SELECT entry,tag FROM audit ORDER BY seq"):
                prev = hmac.new(self.mac,(prev+row["entry"]).encode(),"sha256").hexdigest()
                if not hmac.compare_digest(prev,row["tag"]):
                    raise ValueError("Audit mismatch")
                stamp,_,op,key,value = json.loads(row["entry"])
                if history is not None and key == case_id:
                    history.append({"time":stamp,"operation":op})
                if op in ("create","resolve","investigating","dismissed"):
                    expected[key] = value
                elif op=="expire":
                    expected.pop(key)
            if expected != {r["id"]:self.fingerprint(r) for r in db.execute("SELECT * FROM cases")}:
                raise ValueError("Inventory mismatch")
            now = int(self.clock())
            def record(actor,operation,key,digest=""):
                nonlocal prev
                entry = json.dumps([now,actor,operation,key,digest])
                prev = hmac.new(self.mac,(prev+entry).encode(),"sha256").hexdigest()
                db.execute("INSERT INTO audit(entry,tag) VALUES(?,?)",(entry,prev))
            for row in db.execute("SELECT id FROM cases WHERE expires<=?",(now,)).fetchall():
                record("system","expire",row["id"])
            db.execute("DELETE FROM cases WHERE expires<=?",(now,))
            yield db,record,now

    @staticmethod
    def fingerprint(row):
        fields = list(row)
        fields[-1] = hashlib.sha256(fields[-1]).hexdigest() if fields[-1] is not None else None
        return hashlib.sha256(json.dumps(fields).encode()).hexdigest()

    def add(self,source,result,raw=None):
        key = uuid.uuid4().hex
        with self.transaction() as (db,record,now):
            digest,secret = "",None
            if raw is not None:
                digest = hashlib.sha256(raw).hexdigest()
                nonce = os.urandom(12)
                secret = nonce+self.box.encrypt(nonce,raw,(key+digest).encode())
            db.execute("INSERT INTO cases VALUES(?,?,?,?,?,?,?,?,?)",
                       (key,now,source,result["risk"],",".join(result["evidence"]),"OPEN",
                        now+86400,digest,secret))
            record("owner","create",key,self.fingerprint(db.execute("SELECT * FROM cases WHERE id=?",(key,)).fetchone()))
        return key

    def feed(self):
        with self.transaction() as (db,_,now):
            return [dict(row) for row in db.execute("""SELECT id,created,source,risk,codes,status,
                expires,secret IS NOT NULL AS saved FROM cases ORDER BY rowid DESC LIMIT 100""")]

    def forget(self,key):
        with self.transaction() as (db,record,_):
            if db.execute("DELETE FROM cases WHERE id=?",(key,)).rowcount!=1:
                raise KeyError()
            record("user","expire",key)

    def history(self,key):
        from collections import deque
        events = deque(maxlen=100)
        with self.transaction(events,key) as (db,_,now):
            if not db.execute("SELECT 1 FROM cases WHERE id=? AND expires>?",(key,now)).fetchone():
                raise KeyError()
        return list(events)

    def resolve(self,key,status="RESOLVED"):
        if status not in ("INVESTIGATING","RESOLVED","DISMISSED"):
            raise ValueError("Invalid transition")
        with self.transaction() as (db,record,_):
            if not db.execute("UPDATE cases SET status=? WHERE id=? AND status IN ('OPEN','INVESTIGATING') AND status<>?",(status,key,status)).rowcount:
                raise KeyError()
            operation = "resolve" if status=="RESOLVED" else status.lower()
            record("owner",operation,key,self.fingerprint(db.execute("SELECT * FROM cases WHERE id=?",(key,)).fetchone()))

    def read(self,key):
        with self.transaction() as (db,record,_):
            row = db.execute("SELECT secret,digest FROM cases WHERE id=?",(key,)).fetchone()
            if not row or not row["secret"]:
                raise KeyError()
            blob,digest = row
            raw = self.box.decrypt(blob[:12],blob[12:],(key+digest).encode())
            if hashlib.sha256(raw).hexdigest()!=digest:
                raise ValueError("Digest mismatch")
            record("owner","read",key,digest)
            return raw,digest
