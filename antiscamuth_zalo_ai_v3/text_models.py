"""Local inference, no network, no pickle for linear model."""
import collections, gzip, json, math, re, unicodedata
from pathlib import Path

URL_RE = re.compile(r'(?i)(?:https?://|www\.)[^\s<>"\[\]]+')
DOMAIN_RE = re.compile(r'(?i)(?<![\w@])(?:[a-z0-9](?:[a-z0-9-]{0,62})\.)+(?:vn|com|net|org|info|biz|top|xyz|site|online|app|io|me|shop|vip|live|cc|co|link|dev|edu|gov|bank|ly|click|icu|pro|web|cloud|tech|xyz|win|fun)(?![\w-])(?:/[^\s<>"\[\]]*)?')

def links(text):
    out=[]
    for pattern in (URL_RE,DOMAIN_RE):
        for m in pattern.finditer(text):
            if any(a<=m.start() and m.end()<=b for a,b in out): continue
            out.append(m.span())
    return sorted(out)

def normalize(text):
    s=unicodedata.normalize('NFKC',str(text)).casefold()
    s=''.join(c for c in s if unicodedata.category(c)!='Cf')
    for a,b in reversed(links(s)):
        s=s[:a]+' [url] '+s[b:]
    s=re.sub(r'\d{5,}', ' [number] ',s)
    return ' '.join(s.split())

def grams(text):
    s=normalize(text)
    return [s[i:i+n] for n in (3,4,5) for i in range(len(s)-n+1)]

def grams5(text):
    s=normalize(text)
    return [s[i:i+5] for i in range(len(s)-4)] or [s]

class LinearModel:
    def __init__(self,path):
        with gzip.open(path,'rt',encoding='utf-8') as f: self.data=json.load(f)
        self.classes=self.data['classes']; self.weights=self.data['weights']; self.intercept=self.data['intercept']
    def predict(self,text):
        cnt=collections.Counter(grams(text)); vec=[]; norm=0.0
        for token,n in cnt.items():
            v=self.weights.get(token)
            if v is None: continue
            x=(1.0+math.log(n))*v[0]; vec.append((x,v)); norm+=x*x
        z=list(self.intercept)
        if norm:
            norm=math.sqrt(norm)
            for x,v in vec:
                for i in range(len(z)): z[i]+=x/norm*v[i+1]
        if len(z)==1:
            p=1/(1+math.exp(-max(-700,min(700,z[0])))); ps=[1-p,p]
        else:
            e=[math.exp(x-max(z)) for x in z]; tot=sum(e); ps=[x/tot for x in e]
        return dict(zip(self.classes,ps))

# This class is used for both training and inference; no arbitrary pickle loading.
def cnn_class():
    import torch
    from torch import nn
    class CharCNN(nn.Module):
        def __init__(self,n_vocab,n_labels):
            super().__init__(); self.embedding=nn.Embedding(n_vocab,32,padding_idx=0)
            self.convs=nn.ModuleList(nn.Conv1d(32,48,k,padding=k//2) for k in (3,5,7))
            self.head=nn.Sequential(nn.Dropout(.25),nn.Linear(144,n_labels))
        def forward(self,x):
            v=self.embedding(x).transpose(1,2)
            return self.head(torch.cat([torch.relu(c(v)).amax(dim=2) for c in self.convs],dim=1))
    return CharCNN

def encode(text,vocab,length):
    ids=[vocab.get(c,1) for c in normalize(text)[:length]]
    return ids+[0]*(length-len(ids))

class CNNModel:
    def __init__(self,path):
        import torch
        self.torch=torch
        torch.set_num_threads(2)
        ck=torch.load(path,map_location='cpu',weights_only=True)
        self.classes=ck['classes']; self.vocab=ck['vocab']; self.length=ck['length']
        self.model=cnn_class()(len(self.vocab)+2,len(self.classes)); self.model.load_state_dict(ck['state_dict']); self.model.eval()
    def predict(self,text):
        t=self.torch
        with t.inference_mode():
            ps=self.model(t.tensor([encode(text,self.vocab,self.length)],dtype=t.long)).softmax(dim=1)[0].tolist()
        return dict(zip(self.classes,ps))
