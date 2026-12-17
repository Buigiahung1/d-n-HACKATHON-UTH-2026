"""Bounded static triage. Never extract, launch or persist submissions."""
from functools import lru_cache
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import re
import struct
from api.clam_client import LIBRARY, scanner
from zipfile import ZipFile, BadZipFile

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "research/audio-cache"
DB = CACHE / "clam-db"
SENSITIVE = {"READ_SMS", "RECEIVE_SMS", "SEND_SMS", "REQUEST_INSTALL_PACKAGES",
             "SYSTEM_ALERT_WINDOW", "READ_CALL_LOG", "RECORD_AUDIO"}


@lru_cache(maxsize=1)
def rules():
    import yara
    return yara.compile(source="""
        import "hash"
        rule EicarTest {
            condition: filesize == 68 and hash.md5(0, filesize) == "44d88612fea8a8f36de82e1278abb02f"
        }
        rule DocumentAutoRunReview {
            strings:
                $auto = "AutoOpen" ascii wide nocase fullword
                $doc = "Document_Open" ascii wide nocase fullword
            condition: any of them
        }
    """)


def database_ready():
    return all(any((DB / (name+ext)).is_file() for ext in (".cvd",".cld"))
               for name in ("daily","main"))


def clam(raw=None):
    if not LIBRARY.is_file() or not database_ready():
        return "unavailable"
    return scanner.request(DB,raw)


def _strings(chunk, header):
    count, _, flags, start = struct.unpack_from("<4I", chunk, 8)
    if count > 65536 or start < header + 4*count or start > len(chunk):
        raise ValueError("Invalid string pool")
    utf8 = bool(flags & 256)
    width = 1 if utf8 else 2
    high = 128 if utf8 else 32768
    code = "<B" if utf8 else "<H"

    @lru_cache(maxsize=1024)
    def get(index):
        if index >= count:
            raise ValueError("Invalid string index")
        pos = start + struct.unpack_from("<I", chunk, header + 4*index)[0]
        # UTF-8 pools contain a character count followed by a byte count.
        for _ in range(2 if utf8 else 1):
            length = struct.unpack_from(code, chunk, pos)[0]
            pos += width
            if length & high:
                length = (length-high)*high*2 + struct.unpack_from(code, chunk, pos)[0]
                pos += width
        end = pos + length*width
        if end > len(chunk) or length > 1024:
            raise ValueError("Invalid metadata")
        return chunk[pos:end].decode("utf-8" if utf8 else "utf-16le")
    return get


def permissions(raw):
    with ZipFile(BytesIO(raw)) as archive:
        items = archive.infolist()
        manifests = [i for i in items if i.filename == "AndroidManifest.xml"]
        if len(items)>8192 or len(manifests)!=1 or manifests[0].file_size>2**20:
            raise ValueError("Invalid archive")
        data = archive.read(manifests[0])
    if struct.unpack_from("<HHI",data) != (3,8,len(data)):
        raise ValueError("Invalid binary manifest")
    pos, get, found = 8, None, set()
    root = False
    while pos < len(data):
        kind, header, size = struct.unpack_from("<HHI",data,pos)
        if not 8 <= header <= size <= len(data)-pos:
            raise ValueError("Invalid chunk")
        chunk = data[pos:pos+size]
        pos += size
        if kind == 1:
            get = _strings(chunk, header)
        elif kind == 0x102 and get:
            _, name, offset, stride, count = struct.unpack_from("<IIHHH",chunk,header)
            tag = get(name)
            if not root and tag != "manifest":
                raise ValueError("Missing root")
            root = True
            if tag not in ("uses-permission","uses-permission-sdk-23"):
                continue
            if stride < 20 or header+offset+count*stride > size:
                raise ValueError("Invalid attributes")
            for i in range(count):
                _, attr, _, _, _, typ, value = struct.unpack_from("<IIIHBBI",chunk,header+offset+i*stride)
                if typ == 3 and get(attr)=="name":
                    permission = get(value)
                    if re.fullmatch(r"android\.permission\.[A-Z_0-9]{1,80}",permission):
                        found.add(permission)
    if not root:
        raise ValueError("No manifest")
    return sorted(found)


def scan(raw, extension, *, use_clam=True):
    if not 0 < len(raw) <= 12*2**20:
        raise ValueError("Invalid size")
    codes, perms = [], []
    kind = "unknown"
    if raw.startswith(b"PK\x03\x04"):
        kind = "ZIP"
        try:
            perms = permissions(raw)
            kind = "APK"
        except (ValueError, BadZipFile, RuntimeError, OSError, struct.error, EOFError):
            if extension == ".apk":
                codes.append("APK_UNVERIFIED")
    elif raw.startswith(b"MZ"):
        kind = "MZ"
    elif raw.startswith(b"%PDF-"):
        kind = "PDF"
    if (extension in (".apk",".pdf",".exe",".zip") and
            kind != {".apk":"APK",".pdf":"PDF",".exe":"MZ",".zip":"ZIP"}[extension]) or (
            kind in ("APK","MZ") and extension not in ((".apk",) if kind=="APK" else (".exe",".dll"))):
        codes.append("TYPE_MISMATCH")
    if any(p.rsplit(".",1)[-1] in SENSITIVE for p in perms):
        codes.append("SENSITIVE_PERMISSIONS")
    try:
        import yara
        try:
            hits = [m.rule for m in rules().match(data=raw,timeout=3)]
            yara_status = "match" if hits else "no_match"
        except yara.Error:
            hits, yara_status = [], "error"
    except ImportError:
        hits, yara_status = [], "unavailable"
    engines = {"YARA":yara_status, "ClamAV":clam(raw) if use_clam else "unavailable"}
    if hits:
        codes.append("YARA_MATCH")
    if engines["ClamAV"] == "match":
        codes.append("CLAMAV_MATCH")
    if any(status not in ("match","no_match") for status in engines.values()):
        codes.append("SCAN_INCOMPLETE")
    blocked = "CLAMAV_MATCH" in codes or "EicarTest" in hits
    return dict(risk="HIGH_RISK" if blocked else "REVIEW" if set(codes)-{"SCAN_INCOMPLETE"} else "INSUFFICIENT_DATA",
                action="Không mở tệp. Cách ly bản gốc trên thiết bị." if blocked else
                       "Kiểm tra nguồn và quyền trước khi mở. Quét tĩnh không chứng minh tệp an toàn.",
                evidence=codes, file=dict(sha256=sha256(raw).hexdigest(), sizeBytes=len(raw),
                                          kind=kind, engines=engines, permissions=perms))
