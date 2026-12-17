"""Quality indicators are heuristics, not calibrated probabilities of fraud."""
import math
import numpy as np


def tree_score(features,model):
    z=(features-model["mean"])/model["scale"]
    value=model["bias"]
    for tree in model["trees"]:
        node=tree[0]
        while node[2]:
            node=tree[node[2] if z[node[0]]<=node[1] else node[3]]
        value+=node[4]
    return 1/(1+math.exp(-value))


def quality_flags(x):
    flags=[]
    if len(x)<24000:
        flags.append("SHORT_AUDIO")
    if np.mean(abs(x)>=.99)>.005:
        flags.append("CLIPPED_AUDIO")
    if np.std(x)<.003:
        flags.append("QUIET_AUDIO")
    frames=x[:len(x)//320*320].reshape(-1,320)
    energy=np.sqrt(np.mean(frames**2,axis=1))
    if np.percentile(energy,10)>.15*np.percentile(energy,90):
        flags.append("LOW_DYNAMIC_RANGE")
    return flags
