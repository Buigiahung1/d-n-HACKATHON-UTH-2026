"""Range cache for ASVspoof LA. No unpacking, only cm.dev and central directory."""
import io
import json
import hashlib
import zipfile
import urllib.request
import time
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor

ROOT=Path(__file__).resolve().parent/"audio-cache"
CACHE=ROOT/"asv-ranges"
CACHE.mkdir(exist_ok=True)
SIZE=7640952520
URL="https://zenodo.org/records/6906306/files/LA.zip?download=1"
BLOCK=32*1024*1024


def fetch(i):
    path=CACHE/str(i)
    a=i*BLOCK
    b=min(SIZE,a+BLOCK)-1
    if path.exists() and path.stat().st_size==b-a+1:
        return
    for j in range(5):
        try:
            req=urllib.request.Request(URL,headers={"Range":f"bytes={a}-{b}"})
            with urllib.request.urlopen(req,timeout=90) as r:
                if r.status!=206 or r.headers["Content-Range"]!=f"bytes {a}-{b}/{SIZE}":
                    raise ValueError("Unexpected byte range")
                buf=r.read(b-a+2)
                if len(buf)!=b-a+1:
                    raise OSError("Truncated response")
                path.write_bytes(buf)
                return
        except OSError as e:
            if j==4:
                raise
            time.sleep(10*2**j)


class ReadRanges(io.RawIOBase):
    def __init__(self,online=False):
        self.pos=0
        self.online=online

    def seekable(self):
        return True

    def tell(self):
        return self.pos

    def seek(self,offset,whence=0):
        self.pos=(0,self.pos,SIZE)[whence]+offset
        return self.pos

    def read(self,n=-1):
        end=min(SIZE,self.pos+n) if n>=0 else SIZE
        blocks=[]
        while self.pos<end:
            i,offset=divmod(self.pos,BLOCK)
            if self.online:
                fetch(i)
            with (CACHE/str(i)).open("rb") as f:
                f.seek(offset)
                data=f.read(min(end-self.pos,BLOCK-offset))
                if not data:
                    raise OSError("Missing cached data")
                self.pos+=len(data)
                blocks.append(data)
        return b"".join(blocks)


if __name__=="__main__":
    with zipfile.ZipFile(ReadRanges(True)) as z:
        protocol=next(k for k in z.namelist() if ".cm.dev." in k)
        blocks=set()
        for entry in z.infolist():
            if entry.filename==protocol or entry.filename.startswith("LA/ASVspoof2019_LA_dev/flac/"):
                pos=entry.header_offset
                blocks.update(range(pos//BLOCK,(pos+entry.compress_size+256)//BLOCK+1))
        print(protocol,len(blocks),flush=True)
        with ThreadPoolExecutor(4) as pool:
            list(pool.map(fetch,sorted(blocks)))
    hashes={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in CACHE.iterdir() if p.name.isdigit()}
    (CACHE/"hashes.json").write_text(json.dumps(hashes))
