"""Paired weighted Hist control. Only VN dev is scored; LA cm.train only."""
import runpy
import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from research.paired_v3 import ROOT, dump, stats


def run():
    source = runpy.run_path(str(ROOT/"lfcc-source-mix.py"))
    train, dev = [source["vn_rows"](ROOT/"audio-cache/robust1.sqlite", part)
                  for part in ("train","dev")]
    if {r[0] for r in train} & {r[0] for r in dev} or {r[2] for r in train} & {r[2] for r in dev}:
        raise ValueError("VN overlap")
    la = source["la_train"](ROOT/"audio-cache/ASV2019-LA.zip",{r[2] for r in train+dev})
    vn, la, dev = map(source["inputs"],(train, la, dev))
    report = {"vn_train":len(vn[1]),"la_train":len(la[1]),"vn_dev":len(dev[1])}
    for name, groups in (("VN",[vn]),("VN_LA",[vn,la])):
        x,y,w = [np.concatenate(col) for col in zip(*groups)]
        model = HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=15,
                    early_stopping=False,random_state=42,l2_regularization=1)
        model.fit(x,y,sample_weight=w*len(w)/w.sum())
        report[name] = stats(dev[1],model.predict_proba(dev[0])[:,1])
    dump("mix-hist-v3.json",report)
    print(report["VN"]["auc"],report["VN_LA"]["auc"])


if __name__=="__main__":
    run()
