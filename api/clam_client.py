"""One bounded ClamAV process, no listening socket and no application credentials."""
import atexit
import os
from pathlib import Path
import struct
import subprocess
import sys
import threading
from time import monotonic

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT/"research/audio-cache"
LIBRARY = ROOT/"tools/clamav-1.5.5/clamav-1.5.5.win.x64/libclamav.dll"


class Scanner:
    def __init__(self):
        self.lock = threading.Lock()
        self.process = None
        self.version = None
        atexit.register(self.close)

    @property
    def pid(self):
        return self.process.pid if self.process and self.process.poll() is None else None

    def _stop(self):
        process, self.process = self.process, None
        self.version = None
        if process is not None:
            if process.poll() is None:
                process.kill()
            process.wait()
            process.stdin.close()
            process.stdout.close()

    def close(self):
        with self.lock:
            self._stop()

    def _start(self):
        env = {k:os.environ[k] for k in ("SystemRoot","WINDIR") if k in os.environ}
        env.update(TEMP=str(CACHE),TMP=str(CACHE))
        return subprocess.Popen(
            [sys.executable,"-I","-B",str(Path(__file__).with_name("clam_worker.py"))],
            cwd=CACHE, env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
            stderr=subprocess.DEVNULL, creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))

    def request(self, database, raw=None):
        deadline = monotonic()+36
        if not self.lock.acquire(timeout=30):
            return "busy"
        watchdog = None
        try:
            version = sorted((file.name,file.stat().st_mtime_ns,file.stat().st_size)
                             for file in database.iterdir() if file.suffix in (".cvd",".cld"))
            cold = not self.pid or version != self.version
            if cold:
                self._stop()
                self.process = self._start()
            process = self.process
            watchdog = threading.Timer(max(0,deadline-monotonic()),process.kill)
            watchdog.daemon = True
            watchdog.start()
            if cold:
                if process.stdout.read(1)!=b"R":
                    raise OSError("Engine not ready")
                self.version = version
            if raw is None:
                return "ready"
            process.stdin.write(struct.pack("<I",len(raw)))
            process.stdin.write(raw)
            process.stdin.flush()
            status = process.stdout.read(1)
            return {b"N":"no_match",b"M":"match",b"I":"incomplete",b"E":"error"}[status]
        except (OSError, KeyError):
            self._stop()
            return "timeout" if monotonic()>=deadline else "unavailable"
        finally:
            if watchdog:
                watchdog.cancel()
            self.lock.release()


scanner = Scanner()
