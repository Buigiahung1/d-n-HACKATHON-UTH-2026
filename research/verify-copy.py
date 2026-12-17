"""Compare complete trees without following reparse points. Logs contain paths/hashes only."""
import os,sys,json,hashlib,stat
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor

def scan(root):
    files={}
    dirs=set()
    links={}
    def visit(folder):
        with os.scandir(folder) as entries:
            for e in entries:
                path=Path(e.path)
                rel=path.relative_to(root).as_posix()
                info=e.stat(follow_symlinks=False)
                if getattr(info,"st_file_attributes",0)&stat.FILE_ATTRIBUTE_REPARSE_POINT:
                    links[rel]=os.readlink(path)
                elif e.is_dir(follow_symlinks=False):
                    dirs.add(rel)
                    visit(path)
                else:
                    files[rel]=info.st_size
    visit(root)
    return files,dirs,links

def checksum(p):
    with p.open("rb") as f:
        return hashlib.file_digest(f,"sha256").hexdigest()

if __name__=="__main__":
    src,dst,log=map(Path,sys.argv[1:])
    a,da,la=scan(src)
    b,db,lb=scan(dst)
    errors=[]
    def check(k):
        try:
            before=checksum(src/k)
            after=checksum(dst/k)
            if before!=after or a[k]!=b[k]:
                errors.append(k)
            return [k,a[k],before,after]
        except OSError as e:
            errors.append(k)
            return [k,a[k],None,str(e)]
    with (log/"sha256.jsonl").open("w",encoding="utf8") as f, ThreadPoolExecutor(6) as pool:
        for i,row in enumerate(pool.map(check,sorted(a))):
            f.write(json.dumps(row)+"\n")
            if i%10000==0:
                f.flush()
    result=dict(files=len(a),bytes=sum(a.values()),directories=len(da),mismatch=errors,
                extra=sorted(b.keys()-a.keys()),directory_diff=sorted(da^db),links_match=la==lb,links=len(la))
    result["ok"]=not(errors or result["extra"] or da^db or la!=lb)
    (log/"verification.json").write_text(json.dumps(result,indent=2))
    print(json.dumps(result)[:500])
    sys.exit(0 if result["ok"] else 1)
