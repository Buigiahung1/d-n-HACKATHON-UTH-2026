"""Clean-only training control. No access to external audio or evaluation splits."""
import json
import sqlite3
import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from research.paired_v3 import CACHE, ROOT, MODES, stats, sha, dump


def run():
    with sqlite3.connect(CACHE.resolve().as_uri()+"?mode=ro&immutable=1",uri=True) as db:
        train, dev = [db.execute("SELECT speaker,label,pcm,clean,extra FROM features "
                                 "WHERE part=? ORDER BY id",(part,)).fetchall() for part in ("train","dev")]
    if {r[0] for r in train} & {r[0] for r in dev} or len({r[2] for r in train+dev}) != len(train+dev):
        raise ValueError("Overlap")
    def matrix(rows, col):
        return np.stack([np.frombuffer(r[col],dtype=np.float64) for r in rows])
    x = matrix(train,3)
    y = np.array([r[1]=="spoof" for r in train])
    lock = json.loads((ROOT/"paired-lock-v3.json").read_text())
    if sha(np.vstack([x,matrix(train,4)]).tobytes()+np.tile(y,2).tobytes()) != lock["train_sha"]:
        raise ValueError("Training cache differs")
    model = HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=15,
                early_stopping=False,random_state=42,l2_regularization=1).fit(x,y)
    reference = json.loads((ROOT/"paired-vn-v3.json").read_text())["VN"]
    labels = np.array([r[1]=="spoof" for r in dev])
    variants = matrix(dev,4).reshape(len(dev),len(MODES)-1,60)
    report = {}
    for i, mode in enumerate(MODES):
        features = matrix(dev,3) if not i else variants[:,i-1]
        control = stats(labels,model.predict_proba(features)[:,1])
        report[mode] = dict(clean_only=control, augmented=reference[mode]["hist"])
        print(mode,round(control["auc"],4),round(reference[mode]["hist"]["auc"],4))
    dump("clean-ablation-v3.json",report)


if __name__=="__main__":
    run()
