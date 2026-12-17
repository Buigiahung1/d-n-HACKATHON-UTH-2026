"""Bounded HTTPS resume. Only append contiguous bytes; verify Zenodo MD5 before use."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import urllib.request,urllib.error,time,hashlib,shutil
from collections import deque
from datetime import datetime
root=Path(__file__).resolve().parent
assert root.drive.upper()=="E:"
data=root/"audio-cache"/"ASV2019-LA.part"
target=data.with_suffix(".zip")
url="https://zenodo.org/records/6906306/files/LA.zip?download=1"
size=7640952520
block=32*1024**2
def get(a):
    b=min(size,a+block)-1
    for attempt in range(6):
        try:
            request=urllib.request.Request(url,headers={"Range":f"bytes={a}-{b}","Accept-Encoding":"identity"})
            with urllib.request.urlopen(request,timeout=100) as response:
                if response.status!=206 or response.headers.get("Content-Range")!=f"bytes {a}-{b}/{size}":
                    raise ValueError("Range rejected")
                buf=response.read(b-a+2)
                if len(buf)!=b-a+1:
                    raise OSError("Short range")
                return buf
        except OSError as e:
            if attempt>=5 or getattr(e,"code",None) in [401,403,404]:
                raise
            delay=10*2**attempt
            if getattr(e,"code",None)==429:
                delay=max(delay,int(e.headers.get("Retry-After","60")))
            time.sleep(delay)
if not target.exists():
    start=data.stat().st_size
    if start>size or shutil.disk_usage(root).free < size-start+3*1024**3:
        raise RuntimeError("Size check failed")
    print(datetime.now(),start,flush=True)
    offsets=iter(range(start,size,block))
    with data.open("ab") as f,ThreadPoolExecutor(4) as pool:
        queue=deque()
        def submit():
            a=next(offsets,None)
            if a is not None:
                queue.append((a,pool.submit(get,a)))
        for _ in range(4):
            submit()
        while queue:
            a,future=queue.popleft()
            buf=future.result()
            if f.tell()!=a:
                raise ValueError("Non-contiguous file")
            f.write(buf)
            f.flush()
            print(datetime.now(),f.tell(),flush=True)
            submit()
    with data.open("rb") as f:
        if hashlib.file_digest(f,"md5").hexdigest()!="30c98f11d8b2bc21f2c257bfd78bb5c5":
            raise ValueError("Zenodo checksum failed")
    data.rename(target)
with target.open("rb") as f:
    print("SHA256",hashlib.file_digest(f,"sha256").hexdigest(),flush=True)