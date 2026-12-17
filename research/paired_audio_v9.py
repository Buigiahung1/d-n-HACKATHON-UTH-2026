"""Paired comparison on a user-supplied holdout. No transcripts, network or file names in reports."""
from collections import Counter
import hashlib
import json
from pathlib import Path

from api.voice import acoustic, decode


def summarize(rows):
    def ratio(a,b):
        return a/b if b else None
    c=Counter(rows)
    tp,tn,fp,fn=c[1,1],c[0,0],c[0,1],c[1,0]
    return dict(n=len(rows), tp=tp, tn=tn, fp=fp, fn=fn,
                abstain_real=c[0,None], abstain_fake=c[1,None],
                coverage=ratio(tp+tn+fp+fn,len(rows)),
                coverage_fake=ratio(tp+fn,tp+fn+c[1,None]),
                coverage_real=ratio(tn+fp,tn+fp+c[0,None]),
                selective_error=ratio(fp+fn,tp+tn+fp+fn),
                positive_capture=ratio(tp,tp+fn+c[1,None]),
                fpr_decided=ratio(fp,fp+tn), recall_decided=ratio(tp,tp+fn),
                review_rate_real=ratio(fp,fp+tn+c[0,None]))


def evaluate(root):
    root=root.resolve(strict=True)
    old,new,triage=[],[],[]
    seen=set()
    reasons=Counter()
    for label,folder in enumerate(("real","fake")):
        directory=root/folder
        if directory.resolve().parent!=root or directory.is_symlink():
            raise ValueError("Use local holdout directories")
        files=[p for p in directory.iterdir() if p.suffix.lower() in (".wav",".flac")]
        if not files:
            raise ValueError("Need both real/ and fake/ with WAV or FLAC")
        for p in files:
            if p.is_symlink() or not p.is_file() or p.resolve().parent!=directory or p.stat().st_size>12*2**20:
                raise ValueError("Expected local clips up to 12 MiB")
            try:
                x=decode(p.read_bytes())
            except ValueError:
                reasons["invalid"]+=1
                for rows in (old,new,triage):
                    rows.append((label,None))
                continue
            key=hashlib.sha256(x.tobytes()).digest()
            if key in seen:
                raise ValueError("Duplicate decoded clip. Review holdout.")
            seen.add(key)
            timeline,flags,votes,spoof,_,_=acoustic(x)
            if set(flags)&{"LFCC_UNAVAILABLE","AUX_UNAVAILABLE"}:
                raise RuntimeError("Incomplete model bundle")
            reasons.update(flags)
            first=timeline[0]["assessment"]
            old.append((label,{"SPOOF_SIGNAL":1,"NO_SPOOF_SIGNAL":0}.get(first)))
            new.append((label,None if flags else spoof))
            triage.append((label,True if True in votes else None if flags else False))
    return dict(scope="Acoustic only. Clip counts, no independent-speaker inference.",
                v8_first=summarize(old),v9_consensus=summarize(new),
                v9_any_signal_review=summarize(triage),reasons=dict(reasons))


if __name__=="__main__":
    import argparse
    parser=argparse.ArgumentParser()
    parser.add_argument("holdout",type=Path)
    print(json.dumps(evaluate(parser.parse_args().holdout),indent=2,allow_nan=False))
