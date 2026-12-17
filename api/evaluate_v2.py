"""Validation only. Target: existing mixed spam_or_scam label."""
import csv
import hashlib
import time
import io
from statistics import quantiles
from api.server import MODEL, legacy as assess


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify():
    data = MODEL / "data/processed"
    for name, expected in (
        ("train", "9461a23fbc7de1b5392b1456706caabfd3cee652b57dc01293f305ac2b5848b5"),
        ("validation", "6fb9419875ebbc1f56b571921809ccef2808095ba1e01edb048a2985d994d574"),
    ):
        canonical = io.StringIO(newline="")
        with (data / (name + ".csv")).open(encoding="utf8") as source:
            csv.writer(canonical).writerows(csv.reader(source))
        if hashlib.sha256(canonical.getvalue().encode()).hexdigest() != expected:
            raise ValueError("CSV differs from split manifest: " + name)
    return data


def main():
    data = verify()
    with (data / "train.csv").open(encoding="utf-8-sig") as stream:
        groups = {row["group_id"] for row in csv.DictReader(stream)}
    counts = {k: [0]*4 for k in ("ml", "rule", "hybrid")}
    times = []
    for_validation = data / "validation.csv"
    with for_validation.open(encoding="utf-8-sig") as stream:
        for row in csv.DictReader(stream):
            if not row["group_id"] or row["group_id"] in groups:
                raise ValueError("group overlap or missing ID")
            start = time.perf_counter_ns()
            result = assess(row["text"])
            times.append((time.perf_counter_ns()-start)/1e6)
            if result["isSpam"] is None or row["label"] not in ("0","1"):
                raise ValueError("invalid model or label")
            rule = bool({"OTP_REQUEST","TRANSFER","LINK_UNVERIFIED"} & set(result["evidence"]))
            for key, flag in zip(counts, (result["isSpam"], rule, result["risk"] in ("REVIEW","HIGH_RISK"))):
                counts[key][2*int(row["label"])+int(flag)] += 1
    q = quantiles(times,n=100,method="inclusive")
    print("Validation SHA256", digest(for_validation), "weights", digest(MODEL/"group_cv_v1/android_weights.json.gz"))
    print("n",len(times),"ms p50/p95",round(q[49],3),round(q[94],3))
    for name,(tn,fp,fn,tp) in counts.items():
        print(name,tn,fp,fn,tp,*(round(x,4) for x in (
            tp/max(1,tp+fp), tp/(tp+fn), 2*tp/(2*tp+fp+fn), fp/(fp+tn),fn/(fn+tp))))


if __name__ == "__main__":
    main()
