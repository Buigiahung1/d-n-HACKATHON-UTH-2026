"""Backend-only configuration. Never source executable .env content."""
from pathlib import Path
import os
import time
from threading import Lock


def enabled(path=Path(__file__).resolve().parents[1]/".env"):
    value=os.getenv("COMPETITION_MODE")
    if value is None and path.is_file():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            name,_,raw=line.partition("=")
            if name.strip()=="COMPETITION_MODE":
                value=raw.strip().strip('"').strip("'")
                break
    return (value or "").strip().lower()=="true"


class Window:
    def __init__(self,limit=30):
        self.entries={}
        self.lock=Lock()
        self.limit=limit

    def accept(self,role):
        with self.lock:
            now=time.monotonic()
            expiry,count=self.entries.get(role,(0,0))
            if expiry<=now:
                expiry,count=now+60,0
            if count>=self.limit:
                return False
            self.entries[role]=expiry,count+1
            return True
