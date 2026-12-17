"""Aggregate only. Import a consented, locked blind cohort, never messages."""
import csv
import json
import random
import re
import sys
from collections import defaultdict
from pathlib import Path

HEADER = ["case","incident","rater_a","rater_b","adjudication","locked_prediction"]
CELL = {("1","1"):0,("0","1"):1,("1","0"):2,("0","0"):3}  # TP, FP, FN, TN


def _ratio(a,b):
    return a/b if b else None


def _scores(tp,fp,fn,tn):
    return dict(accuracy=_ratio(tp+tn,tp+tn+fp+fn),
                precision=_ratio(tp,tp+fp),recall=_ratio(tp,tp+fn),
                f1=_ratio(2*tp,2*tp+fp+fn),fpr=_ratio(fp,fp+tn),fnr=_ratio(fn,fn+tp))


def _kappa(both,only_b,only_a,neither):
    n=both+only_a+only_b+neither
    expected=(both+only_a)*(both+only_b)+(neither+only_a)*(neither+only_b)
    return {"kappa":_ratio((both+neither)*n-expected,n*n-expected)}


def incident_summary(blocks,measure=_scores):
    """Sample whole incidents with replacement; undefined ratios remain null."""
    if not blocks:
        raise ValueError("No incidents")
    def compute(sample):
        return measure(*(sum(col) for col in zip(*sample)))
    point=compute(blocks)
    draws={key:[] for key in point}
    if len(blocks)>1:
        rng=random.Random(42)
        for _ in range(2000):
            for key,value in compute(rng.choices(blocks,k=len(blocks))).items():
                if value is not None:
                    draws[key].append(value)
    report={}
    for key,value in point.items():
        samples=sorted(draws[key])
        n=len(samples)
        bounds=[samples[(n-1)//40],samples[(39*n-1)//40]] if n else None
        report[key]=dict(value=value,ci95=bounds,valid=n)
    return report


def agreement(rows):
    """Kappa is measured on independent, pre-arbitration ratings only."""
    groups=defaultdict(lambda:[0,0,0,0])
    for a,b,group in rows:
        groups[group][CELL[a,b]]+=1
    stats=incident_summary([groups[k] for k in sorted(groups)],_kappa)["kappa"]
    return dict(n=sum(map(sum,groups.values())),incidents=len(groups),
                kappa=stats["value"],ci95=stats["ci95"],valid=stats["valid"])


def evaluate(rows, excluded_groups=frozenset()):
    groups = defaultdict(lambda:[0,0,0,0])
    ratings = []
    seen = set()
    agreed = 0
    for case, group, x, y, decision, prediction in rows:
        if group in excluded_groups:
            raise ValueError("Incident overlaps train/dev")
        if case in seen or not re.fullmatch("C[0-9]{3}",case) or not re.fullmatch("G[0-9]{3}",group):
            raise ValueError("Invalid anonymous ID")
        seen.add(case)
        if not {x,y,prediction} <= {"0","1"} or decision not in ({"0","1"} if x!=y else {""}):
            raise ValueError("Missing or invalid independent labels / arbitration")
        ratings.append((x,y,group))
        agreed += x==y
        groups[group][CELL[decision or x,prediction]]+=1
    n = len(seen)
    if n!=200 or len(groups)<2:
        raise ValueError("Require 200 cases and multiple independent incidents")
    blocks=[groups[k] for k in sorted(groups)]
    metrics=incident_summary(blocks)
    independent=agreement(ratings)
    return dict(n=n, incidents=len(blocks), disagreements=n-agreed,
                exclusion_list_checked=bool(excluded_groups),
                kappa=independent["kappa"],pooled_role_agreement=independent,
                confusion=dict(zip(("tp","fp","fn","tn"),map(sum,zip(*blocks)))),
                metrics=metrics,accuracy=metrics["accuracy"]["value"],
                incident_bootstrap95=metrics["accuracy"]["ci95"])


if __name__=="__main__":
    if sys.argv[1]=="--template":
        with Path(__file__).with_name("blind-template.csv").open("x",encoding="utf-8-sig",newline="") as out:
            writer=csv.writer(out)
            writer.writerow(HEADER)
            writer.writerows([f"C{i:03}","","","","",""] for i in range(1,201))
    else:
        excluded = set()
        if len(sys.argv)==3:
            excluded = set(Path(sys.argv[2]).read_text(encoding="utf-8-sig").splitlines())
            if not excluded or any(not re.fullmatch("G[0-9]{3}",g) for g in excluded):
                raise ValueError("Expected one anonymous incident ID per line")
        elif len(sys.argv)!=2:
            raise SystemExit("Expected ratings.csv [train-dev-groups.txt]")
        with open(sys.argv[1],encoding="utf-8-sig",newline="") as source:
            reader=csv.reader(source)
            if next(reader,None)!=HEADER:
                raise ValueError("Unexpected header")
            print(json.dumps(evaluate(reader, excluded)))
