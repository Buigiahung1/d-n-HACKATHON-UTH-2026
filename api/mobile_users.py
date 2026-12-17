"""Provision personal accounts locally or through an authenticated operator session."""
from getpass import getpass
from hashlib import pbkdf2_hmac
import hmac
import os
from pathlib import Path
import re
import sqlite3
from contextlib import closing

from api.vault import Vault


def valid(name):
    return isinstance(name,str) and bool(re.fullmatch(r"[a-z0-9_-]{3,40}",name)) and name not in ("owner","judge","admin","viewer")


def validate_credentials(name,password):
    if (not valid(name) or not isinstance(password,str) or
            not 12 <= len(password) <= 128 or not password.strip() or
            any(not c.isprintable() for c in password)):
        raise ValueError("Expected a private account alias and a 12-128 character password")


def provision(path,name,password):
    validate_credentials(name,password)
    salt=os.urandom(16)
    digest=pbkdf2_hmac("sha256",password.encode(),salt,600000)
    with closing(sqlite3.connect(path)) as db, db:
        db.execute("CREATE TABLE IF NOT EXISTS mobile_users(name TEXT PRIMARY KEY,salt BLOB,digest BLOB)")
        db.execute("INSERT INTO mobile_users VALUES(?,?,?)",(name,salt,digest))


class Accounts:
    def __init__(self,path,key):
        self.root=path
        self.db=Path(str(path)+".users.sqlite")
        self.key=hmac.digest(key,b"mobile user isolation v1","sha256")

    def create(self,name,password):
        try:
            provision(self.db,name,password)
        except sqlite3.IntegrityError:
            return False
        return True

    def login(self,name,password):
        if not valid(name) or not self.db.is_file():
            return None
        with closing(sqlite3.connect(self.db)) as db:
            row=db.execute("SELECT salt,digest FROM mobile_users WHERE name=?",(name,)).fetchone()
            if row and db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='suspended'").fetchone():
                if db.execute("SELECT 1 FROM suspended WHERE name=?",(name,)).fetchone():
                    row=None
        salt,expected=row or (bytes(16),bytes(32))
        if not hmac.compare_digest(pbkdf2_hmac("sha256",password.encode(),salt,600000),expected) or not row:
            return None
        return hmac.digest(self.key,name.encode()+salt,"sha256")

    def set_enabled(self,name,enabled):
        if not valid(name) or type(enabled) is not bool:
            raise ValueError("Invalid account setting")
        if not self.db.is_file():
            return None
        with closing(sqlite3.connect(self.db)) as db, db:
            db.execute("BEGIN IMMEDIATE")
            row=db.execute("SELECT salt FROM mobile_users WHERE name=?",(name,)).fetchone()
            if not row:
                return None
            db.execute("CREATE TABLE IF NOT EXISTS suspended(name TEXT PRIMARY KEY)")
            if enabled:
                db.execute("DELETE FROM suspended WHERE name=?",(name,))
            else:
                db.execute("INSERT OR IGNORE INTO suspended(name) VALUES(?)",(name,))
            return hmac.digest(self.key,name.encode()+row[0],"sha256")

    def vault(self,identity):
        tag=hmac.digest(self.key,identity,"sha256")
        return Vault(str(self.root)+"."+tag.hex()+".sqlite",hmac.digest(self.key,tag,"sha256"))


if __name__=="__main__":
    import sys
    if len(sys.argv)!=2:
        raise SystemExit("python -m api.mobile_users alias")
    password=getpass("Password: ")
    if password!=getpass("Confirm: "):
        raise SystemExit("Passwords differ")
    provision(Path(__file__).resolve().parents[1]/"research/incidents.sqlite.users.sqlite",sys.argv[1],password)
