"""Fixed vocabulary of actions, linear interactions are learned, no prefix, label or customer lookup."""
import re, unicodedata,functools
import numpy as np
from pathlib import Path
from collections import OrderedDict
root=Path(__file__).resolve().parent
def specifications():
    pats={}
    for row in (root/'data/signals.txt').read_text(encoding='utf8').splitlines():
        k,p=row.split('\t')
        pats[k]=re.compile(r'\b(?:'+p+r')\b',re.ASCII)
    return pats
PATS=specifications()
# Interaction list spans behavior groups. There is no decision for a single word.
pairs='pay+urgent pay+redirect pay+isolate pay+threat pay+pressure pay+benefit fee+benefit pay+fee benefit+identity identity+request secret+request secret+reference account+remote account+secret link+secret link+urgent isolate+pressure isolate+redirect urgent+redirect threat+redirect pressure+urgent remote+support secret+warn remote+warn pay+warn pay+verify'.split()
ids=list(PATS)
dim=len(ids)
fields=['now_'+k for k in ids]+['past_'+k for k in ids]+['co_'+p for p in pairs]+['carry_'+p for p in pairs]+['follow_linked','warn_now','neutral_now']
def normalize(raw):
    s=unicodedata.normalize('NFKC',raw[:1024]).lower()
    s=re.sub(r'\S*(?:https?://|www\.|@)\S*',' url ',s)
    s=re.sub(r'\b(?:hủy|huỷ) gói\b','huygoidv',s)
    s=re.sub(r'\b(?:đừng|chớ|dung)\b','dungcam',s)
    s=re.sub(r'\b(?:gặp|ngày)\b',' ',s)
    s=''.join(ch for ch in unicodedata.normalize('NFD',s.replace('đ','d')) if unicodedata.category(ch) not in ('Mn','Cf'))
    return re.sub('[^a-z]+',' ',re.sub('[0-9]+',' so ',s)).strip()[:360]
@functools.lru_cache(maxsize=8192)
def bits(text):
    s=normalize(text)
    return {k:float(bool(p.search(s))) for k,p in PATS.items()}
@functools.lru_cache(maxsize=8192)
def feats(seq):
    current=bits(seq[-1])
    past={k:0. for k in ids}
    for i,s in enumerate(reversed(seq[:-1])):
        b=bits(s)
        for k in ids:past[k]=max(past[k],b[k]*(0.65**i))
        if b['stop']:break
    single=[];combo=[];follow=0.
    for pair in pairs:
        x,y=pair.split('+')
        direct=current[x]*current[y]
        single.append(direct)
        combo.append(max(direct,current[x]*past[y],current[y]*past[x]))
        if x not in ('warn','verify') and y not in ('warn','verify'):
            follow=max(follow,past[x]*past[y])
    v=list(current.values())+[.5*z for z in past.values()]+single+combo+[follow*current['reference'],current['warn'],current['stop']]
    assert len(v)==len(fields)
    return np.array(v)
