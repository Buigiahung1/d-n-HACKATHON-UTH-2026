"""Read-only review of demo ZIPs. Findings are indicators, never matched values."""
import gzip
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path, PureWindowsPath
import re
import stat
import struct
import sys
import tokenize
from zipfile import ZipFile

LIMIT=160*2**20
PATTERNS={
    "private_key":rb"-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----",
    "credential":rb"""(?i)\b(?:ZALO_BOT_TOKEN|ZALO_WEBHOOK_SECRET|UTH_(?:KEY_HEX|OWNER|JUDGE|OWNER_PASSWORD|JUDGE_PASSWORD)|password|api[_-]?key|client_secret)\b["']?\s*[:=]\s*["']?[a-z0-9_+:/.-]{12,}""",
    "provider_secret":rb"\b(?:gh[pousr]_[a-zA-Z0-9]{32,}|AKIA[A-Z0-9]{16}|sk-[a-zA-Z0-9_-]{30,}|AIza[a-zA-Z0-9_-]{35})\b",
    "mail":rb"(?i)\b[A-Z0-9._%+-]{1,64}@[A-Z0-9.-]{1,100}\.[A-Z]{2,10}\b",
    "phone_vn":rb"(?<![a-zA-Z0-9.])(?:\+84[ -]?|0)[35789](?:[ -]?[0-9]){8}(?![a-zA-Z0-9.])",
    "user_folder":rb"(?i)[a-z]:[/\\]+users[/\\]+[^/\\\s]+[/\\]",
}
PRIVATE={".sqlite",".sqlite3",".db",".env",".key",".pem",".jks",".keystore",".pfx",".p12",
         ".dpapi",".log",".wav",".flac",".mp4",".mp3",".pkl",".pickle",".npz"}


def dex_text(raw):
    # Distinguish constant strings from chance byte patterns in executable code.
    if not raw.startswith(b"dex\n") or len(raw)<112:
        raise ValueError("Invalid DEX")
    size,offset=struct.unpack_from("<II",raw,56)
    if size>500000 or offset+4*size>len(raw):
        raise ValueError("Invalid DEX string table")
    text=bytearray()
    for (start,) in struct.iter_unpack("<I",raw[offset:offset+4*size]):
        for _ in range(5):
            if start>=len(raw):
                raise ValueError("Invalid DEX text")
            start+=1
            if raw[start-1]<128:
                break
        end=raw.find(b"\0",start,min(len(raw),start+2**20))
        if end<0 or len(text)+end-start>len(raw)*2:
            raise ValueError("Unbounded DEX text")
        text.extend(raw[start:end])
        text.append(10)
    return bytes(text)


def flags(raw,suffix=""):
    hits=[k for k,pattern in PATTERNS.items() if re.search(pattern,raw)]
    if suffix==".py" and "mail" in hits:
        tokens=tokenize.tokenize(BytesIO(raw).readline)
        if not any(re.search(PATTERNS["mail"],t.string.encode()) for t in tokens
                   if t.type in (tokenize.STRING,tokenize.COMMENT)):
            hits.remove("mail")
    if suffix==".dex" and "mail" in hits and not re.search(PATTERNS["mail"],dex_text(raw)):
        hits.remove("mail")
    return hits


def members(z,cap):
    seen=set()
    for item in z.infolist():
        name=item.filename
        path=PureWindowsPath(name)
        if (path.drive or path.root or "\\" in name or ":" in name or
            any(part in (".","..","") or part.endswith((" ",".")) or PureWindowsPath(part).is_reserved()
                for part in name.split("/")) or name.casefold() in seen or
            stat.S_ISLNK(item.external_attr>>16) or item.flag_bits&1):
            raise ValueError("Unsafe or duplicate archive member")
        seen.add(name.casefold())
        cap[0]-=item.file_size
        if cap[0]<0:
            raise ValueError("Uncompressed content exceeds demo budget")
    return z.namelist()


def verify(file):
    cap=[LIMIT]
    findings=[]
    nested=0
    def inspect(name,raw,tag,depth=0):
        nonlocal nested
        n=Path(name).name.lower()
        if Path(n).suffix in PRIVATE or n.startswith((".env","credentials","id_rsa","local-key")) or n.endswith(("-journal","-wal","-shm")):
            findings.append([tag,"private_file_type"])
        if raw.startswith(b"PK\x03\x04"):
            if depth or not n.endswith((".apk",".xlsx")):
                raise ValueError("Unexpected nested archive")
            with ZipFile(BytesIO(raw)) as z:
                for i,child in enumerate(members(z,cap)):
                    nested+=1
                    inspect(child,z.read(child),tag+"#"+str(i),depth+1)
            return
        if raw[:2]==b"\x1f\x8b":
            with gzip.GzipFile(fileobj=BytesIO(raw)) as data:
                raw=data.read(min(cap[0],16*2**20)+1)
            if len(raw)>min(cap[0],16*2**20):
                raise ValueError("Oversized compressed asset")
            cap[0]-=len(raw)
        for kind in flags(raw,Path(n).suffix):
            findings.append([tag,kind])
    with ZipFile(file) as z:
        names=members(z,cap)
        if not names:
            raise ValueError("Empty package")
        root=names[0].split("/")[0]+"/"
        marker=root+"SHA256SUMS.txt"
        if not all(p.startswith(root) for p in names) or marker not in names:
            raise ValueError("Missing package root or manifest")
        expected={}
        for line in z.read(marker).decode("utf8").splitlines():
            digest,sep,path=line.partition("  ")
            if not sep or root+path in expected or not re.fullmatch("[0-9a-f]{64}",digest):
                raise ValueError("Invalid SHA-256 manifest")
            expected[root+path]=digest
        if not expected or set(names)!={marker,*expected}:
            raise ValueError("Manifest and inventory differ")
        for index,name in enumerate(names):
            raw=z.read(name)  # checks CRC
            if name!=marker and sha256(raw).hexdigest()!=expected[name]:
                raise ValueError("Digest mismatch")
            inspect(name,raw,str(index))
    checksum=sha256(file.read_bytes()).hexdigest()
    sidecar=Path(str(file)+".sha256")
    if sidecar.exists() and sidecar.read_text().split()[0].lower()!=checksum:
        raise ValueError("External checksum mismatch")
    return dict(files=len(names),nested_members=nested,sha256=checksum,sidecar=sidecar.exists(),
                findings=findings,scope="CRC, manifest, types and selected byte patterns; not proof of absence of PII")


if __name__=="__main__":
    report=verify(Path(sys.argv[1]))
    print(json.dumps(report))
    sys.exit(1 if report["findings"] else 0)
