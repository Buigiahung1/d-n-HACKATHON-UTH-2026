"""Private stdin/stdout worker for the pinned Windows ClamAV 1.5.5 C API."""
import ctypes as c
import os
from pathlib import Path
import struct
import sys

ROOT = Path(__file__).resolve().parents[1]
BIN = ROOT/"tools/clamav-1.5.5/clamav-1.5.5.win.x64"
DATABASE = ROOT/"research/audio-cache/clam-db"
MAX_BYTES = 12 * 2**20


class ScanOptions(c.Structure):
    # Layout and flag values from the shipped include/clamav.h.
    _fields_ = [(name, c.c_uint32) for name in ("general","parse","heuristic","mail","dev")]


def load_library():
    with os.add_dll_directory(str(BIN)):
        lib = c.CDLL(str(BIN/"libclamav.dll"))
    ptr, string, uint = c.c_void_p, c.c_char_p, c.c_uint
    signatures = {
        "cl_retver": (string, []),
        "cl_init": (c.c_int, [uint]),
        "cl_engine_new": (ptr, []),
        "cl_engine_free": (c.c_int, [ptr]),
        "cl_engine_set_num": (c.c_int, [ptr, c.c_int, c.c_longlong]),
        "cl_engine_set_str": (c.c_int, [ptr, c.c_int, string]),
        "cl_load": (c.c_int, [string, ptr, c.POINTER(uint), uint]),
        "cl_engine_compile": (c.c_int, [ptr]),
        "cl_fmap_open_memory": (ptr, [string, c.c_size_t]),
        "cl_fmap_close": (None, [ptr]),
        "cl_scanmap_callback": (c.c_int, [ptr, string, c.POINTER(string), c.POINTER(c.c_ulong),
                                          ptr, c.POINTER(ScanOptions), ptr]),
    }
    for name,(result,args) in signatures.items():
        function = getattr(lib,name)
        function.restype, function.argtypes = result, args
    if lib.cl_retver() != b"1.5.5" or lib.cl_init(0):
        raise RuntimeError("Unsupported engine")
    return lib


def configure(lib, engine):
    # DLL defaults are relative to python.exe, not the ClamAV installation.
    if (lib.cl_engine_set_str(engine,37,os.fsencode(BIN/"certs")) or
            lib.cl_engine_set_str(engine,13,os.fsencode(DATABASE.parent))):
        raise RuntimeError("Unable to configure CVD certificates or temporary storage")
    # MAX_SCANSIZE, MAX_FILESIZE, MAX_RECURSION and MAX_FILES.
    for index,value in enumerate((48*2**20,16*2**20,8,2048)):
        if lib.cl_engine_set_num(engine,index,value):
            raise RuntimeError("Scan limit unavailable")
    official_stdopt = 0x1000 | 0x2 | 0x8 | 0x2000
    count = c.c_uint()
    if lib.cl_load(os.fsencode(DATABASE),engine,c.byref(count),official_stdopt) or not count.value:
        raise RuntimeError("No official signatures")
    if lib.cl_engine_compile(engine):
        raise RuntimeError("Invalid signatures")


def scan(lib, engine, raw):
    # Keep raw alive until the map is closed. Never pass a client-supplied path.
    mapping = lib.cl_fmap_open_memory(raw,len(raw))
    if not mapping:
        return b"E"
    try:
        options = ScanOptions(general=0x4,parse=0x1fff,heuristic=0x4)
        name = c.c_char_p()
        status = lib.cl_scanmap_callback(mapping,None,c.byref(name),None,engine,c.byref(options),None)
        if status == 1 and (name.value or b"").startswith(b"Heuristics.Limits.Exceeded"):
            return b"I"
        return {0:b"N",1:b"M"}.get(status,b"E")
    finally:
        lib.cl_fmap_close(mapping)


def main():
    lib = load_library()
    engine = lib.cl_engine_new()
    if not engine:
        raise RuntimeError("Cannot initialize ClamAV")
    try:
        configure(lib,engine)
        sys.stdout.buffer.write(b"R")
        sys.stdout.buffer.flush()
        while header := sys.stdin.buffer.read(4):
            length, = struct.unpack("<I",header)
            if not 0 < length <= MAX_BYTES:
                return
            raw = sys.stdin.buffer.read(length)
            if len(raw) != length:
                return
            result = scan(lib,engine,raw)
            del raw
            sys.stdout.buffer.write(result)
            sys.stdout.buffer.flush()
    finally:
        lib.cl_engine_free(engine)


if __name__=="__main__":
    main()
