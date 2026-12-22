"""Offline experiments. No weights are published or deployed by this script."""
import argparse, hashlib, json, re, unicodedata
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone
from pathlib import Path
import numpy as np
import sklearn
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix,average_precision_score
from sklearn.model_selection import GroupKFold
from sklearn.pipeline import make_pipeline

ROOT=Path(__file__).resolve().parent
def require(ok,msg):
    if not ok: raise ValueError(msg)

def utc(s):
    d=datetime.fromisoformat(s.replace('Z','+00:00'))
    require(d.tzinfo is not None,'Cần thời gian kèm múi giờ.')
    return d.astimezone(timezone.utc)

def clean(s):
    s=unicodedata.normalize('NFKC',s).casefold()
    s=''.join(c for c in s if unicodedata.category(c)!='Cf')
    s=re.sub(r'https?://\S+|www\.\S+',' url ',s)
    s=re.sub(r'\S+@\S+\.\S+',' email ',s)
    return ' '.join(re.sub(r'\d+', ' so ',s).split())

def mask_key(s):
    s=unicodedata.normalize('NFD',clean(s).replace('đ','d'))
    return re.sub(r'[\W_]+',' ',''.join(c for c in s if unicodedata.category(c)!='Mn')).strip()

def validate(chats,real):
    require(chats and len(set(c['id'] for c in chats))==len(chats),'Thiếu hội thoại hoặc trùng ID.')
    for c in chats:
        require(c['turns'] and c['id'].strip(),'Hội thoại rỗng.')
        if real:
            require(c['origin']=='ZALO_CONSENTED' and c['allowed'] is True and c['reviewed'] is True and
                    c['redacted'] is True and utc(c['expires_at'])>datetime.now(timezone.utc),
                    'Thiếu xác nhận, quyền dùng, ẩn danh hoặc đã hết hạn.')
            for key in ['contributor','incident','campaign','seed','source_group','thread']:
                require(isinstance(c[key],str) and c[key].strip().lower() not in {'','na','none','unknown','-','null','n/a'},'Thiếu mã nhóm '+key)
            require(c.get('relation','UNKNOWN') in {'UNKNOWN','FRIEND','STRANGER','REQUEST'},'Sai trạng thái người gửi.')
            require(c.get('relation','UNKNOWN')=='UNKNOWN' or c.get('relation_basis') in {'MANUAL_CONFIRMED','EXPLICIT_METADATA'},'Không đoán trạng thái người gửi.')
            require(c['kind'] in ['SCAM','SPAM','BENIGN','UNKNOWN'],'Thiếu nhãn kết cục.')
            require(c['kind']=='UNKNOWN' or bool(c['verified_by'].strip()),'Thiếu phương pháp xác minh.')
            times=[utc(t['at']) for t in c['turns']]
            require(all(x<y for x,y in zip(times,times[1:])) and times[-1]<=utc(c['available_at'])<=datetime.now(timezone.utc),'Thời gian hay lúc có nhãn sai.')
        else:
            require(c['origin']=='AI_SYNTHETIC_AI_REVIEWED','Không trộn thật và mô phỏng.')
        for t in c['turns']:
            require(t['action'] in ('U','L','R','H') and clean(t['text']),'Thiếu nhãn hiện tại hoặc nội dung.')
            if real:
                require(t['visible_incoming'] is True,'Chỉ nhận thông báo đến đã hiện.')
                require(not re.search(r'https?://|www\.|[\w.+-]+@|(?:\d[\s.-]*){6}',t['text'],re.I),'Phải ẩn danh trước khi dùng.')
    return chats

def components(chats,real):
    # Conservative pairs. For a pilot under ~5000 short turns, not a large-scale index.
    parent=list(range(len(chats)))
    def root(i):
        while i!=parent[i]:
            parent[i]=parent[parent[i]]
            i=parent[i]
        return i
    def union(i,j):
        parent[root(i)]=root(j)
    bykey={}
    seen={}
    links=0
    for i,c in enumerate(chats):
        attrs=['contributor','incident','campaign','seed','source_group','thread'] if real else ['family','seed']
        keys=[(k,c[k]) for k in attrs]
        if not real: keys += [('ref',s) for s in c['source']]
        texts=[mask_key(t['text']) for t in c['turns']]
        for k in keys: union(i,bykey.setdefault(k,i))
        # Compare full dialogs, every prefix and every informative individual turn.
        strings=[' '.join(texts[:j]) for j in range(1,len(texts)+1)]+texts
        for s in set(strings):
            if not s: continue
            if s in seen:
                if len(s)>=12 or s==strings[len(texts)-1]: union(i,seen[s][0])
                continue
            if len(s)<12:
                seen[s]=(i,set())
                continue
            grams={s[j:j+3] for j in range(len(s)-2)}
            for k,(other,og) in seen.items():
                if not og or root(i)==root(other) or min(len(grams),len(og))<.80*max(len(grams),len(og)): continue
                inter=len(grams & og)
                if inter>=.80*(len(grams)+len(og)-inter):
                    union(i,other)
                    links+=1
            seen[s]=(i,grams)
    return np.array([root(i) for i in range(len(chats))]),links

def folds(chats,g,windows):
    if not windows and 'dev_fold' in chats[0]:
        for n in sorted(set(g)):
            require(len({c['dev_fold'] for i,c in enumerate(chats) if g[i]==n})==1,'Trùng nhóm giữa các fold STEP 5. Dừng.')
        numbers=np.array([c['dev_fold'] for c in chats])
        require(set(numbers.tolist())==set(range(5)),'Thiếu fold STEP 5.')
        for n in range(5):yield str(n),np.where(numbers!=n)[0],np.where(numbers==n)[0]
        return
    if not windows:
        require(len(set(g))>=3,'Quá ít nhóm độc lập, dừng.')
        for i,(a,b) in enumerate(GroupKFold(n_splits=min(5,len(set(g)))).split(chats,groups=g)):
            yield str(i+1),a,b
        return
    # Each calendar boundary is chosen before looking at performance. Last interval stays locked.
    cuts=[utc(x) for x in windows]
    require(len(cuts)>=3 and all(x<y for x,y in zip(cuts,cuts[1:])),'Cần ít nhất ba mốc tăng dần.')
    blocks=defaultdict(list)
    for i,n in enumerate(g): blocks[n].append(i)
    for start,stop in zip(cuts[:-2],cuts[1:-1]):
        a,b=[],[]
        for block in blocks.values():
            first=min(utc(chats[i]['turns'][0]['at']) for i in block)
            last=max(utc(chats[i]['turns'][-1]['at']) for i in block)
            available=max(utc(chats[i]['available_at']) for i in block)
            if max(last,available)<start-timedelta(minutes=5): a.extend(block)
            elif first>=start and last<stop: b.extend(block)
        yield start.isoformat(),np.array(a,dtype=int),np.array(b,dtype=int)

def metrics(y,hat):
    tn,fp,fn,tp=map(int,confusion_matrix(y,hat,labels=[0,1]).ravel())
    def ratio(a,b): return round(a/b,4) if b else None
    return dict(n=len(y),tp=tp,fp=fp,fn=fn,tn=tn,precision=ratio(tp,tp+fp),recall=ratio(tp,tp+fn),
                f1=ratio(2*tp,2*tp+fp+fn),fpr=ratio(fp,tn+fp))
