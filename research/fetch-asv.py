"""ASVspoof 2019 LA, Zenodo 6906306. Resume only verified byte ranges."""
from pathlib import Path
import hashlib
import time
import urllib.request
import shutil

target=Path(__file__).resolve().parent/"audio-cache"/"ASV2019-LA.zip"
url="https://zenodo.org/records/6906306/files/LA.zip?download=1"
size=7640952520
if not target.exists():
    partial=target.with_suffix(".part")
    for attempt in range(4):
        offset=partial.stat().st_size if partial.exists() else 0
        if offset==size:
            break
        if shutil.disk_usage(target.parent).free < size-offset+3*1024**3:
            raise OSError("Insufficient free disk")
        req=urllib.request.Request(url,headers={"Range":f"bytes={offset}-"} if offset else {})
        try:
            with urllib.request.urlopen(req,timeout=45) as stream:
                if offset and (stream.status!=206 or not stream.headers.get("Content-Range","").startswith(f"bytes {offset}-")):
                    raise ValueError("Resume not supported")
                with partial.open("ab") as f:
                    while chunk:=stream.read(1024*1024):
                        if f.tell()+len(chunk)>size:
                            raise ValueError("Unexpected length")
                        f.write(chunk)
            if partial.stat().st_size==size:
                break
        except OSError:
            if attempt==3:
                raise
            time.sleep(3*2**attempt)
    if partial.stat().st_size!=size:
        raise ValueError("Incomplete download")
    with partial.open("rb") as f:
        if hashlib.file_digest(f,"md5").hexdigest()!="30c98f11d8b2bc21f2c257bfd78bb5c5":
            raise ValueError("Zenodo MD5 mismatch")
    partial.rename(target)
with target.open("rb") as f:
    print(hashlib.file_digest(f,"sha256").hexdigest())
