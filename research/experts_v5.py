"""Train-only domain routing probe. The gate never receives corpus metadata at inference."""
from pathlib import Path
import json

import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier
from threadpoolctl import threadpool_limits

from research.domains_v4 import MODES, ROOT, UNSEEN, bootstrap, describe, dump, prepare, sha, stats, weights


def clf():
    return HistGradientBoostingClassifier(max_iter=60,max_leaf_nodes=15,
                                          early_stopping=False,random_state=42,l2_regularization=1)


def run():
    prior=json.loads((ROOT/"domains-v4.json").read_text())
    if prior["script"] != sha((ROOT/"domains_v4.py").read_bytes()):
        raise ValueError("Unexpected split implementation")
    occupied=set()
    sets={d:prepare(d,occupied) for d in ("VN","LA")}
    report=dict(script=sha(Path(__file__).read_bytes()),prior=prior["script"],threshold=.5)
    experts=[]
    matrices=[]
    for d,(train,probe,_) in sets.items():
        if prior[d]["train"]!=describe(train) or prior[d]["probe"]!=describe(probe):
            raise ValueError("Changed train/probe partition")
        x=np.vstack([r[3] for r in train])
        y=np.repeat([r[2] for r in train],2)
        experts.append(clf().fit(x,y,sample_weight=weights(np.zeros(len(y),dtype=int),y)))
        matrices.append((x,y))
    x,y=(np.concatenate(seq) for seq in zip(*matrices))
    domains=np.repeat([0,1],[len(pair[1]) for pair in matrices])
    gate=clf().fit(x,domains,sample_weight=weights(domains,y))
    for index,(domain,(_,probe,_)) in enumerate(sets.items()):
        groups,method,y,x,_=map(np.asarray,zip(*probe))
        unseen=np.isin(method,list(UNSEEN))
        result=report[domain]={}
        for subset,mask in (("unseen",~y|unseen),("seen",~unseen)):
            values=result[subset]={}
            for i,mode in enumerate(MODES):
                batch=x[mask,i]
                alpha=gate.predict_proba(batch)[:,1]
                p=[model.predict_proba(batch)[:,1] for model in experts]
                routed=p[0]*(1-alpha)+p[1]*alpha
                local=stats(y[mask],p[index])
                if not np.isclose(local["auc"],prior[domain][subset][mode][domain]["auc"]):
                    raise ValueError("Expert baseline mismatch")
                values[mode]=dict(routed=stats(y[mask],routed),
                    gate_error=float(np.mean((alpha>=.5)!=index)),
                    routed_minus_local=bootstrap(y[mask],groups[mask],[p[index],routed]))
    dump("experts-v5.json",report)


if __name__=="__main__":
    with threadpool_limits(1):
        run()
