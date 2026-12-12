"""Portable local-only binary SMS research inference. No pickle or network."""
import collections, hashlib, json, math, re, unicodedata, threading, time
from pathlib import Path
import numpy as np
import torch
from cnn_model import CharCNN, encode, MAX_LEN, normalize
from sms_preprocessing import preprocess_message
SCHEMA='antiscamuth.cascade.sms.preview.v1'
LABELS=['normal_source_label','spam_or_scam']
MAX_INPUT=10000
# Signals veto the early negative route. They never establish fraud or a safe verdict.
SENSITIVE=re.compile(r'\b(?:otp|pin|password|mật khẩu|chuyển tiền|chuyển khoản|tài khoản|đóng phí|nạp tiền|xác minh|mã xác nhận|thanh toán|ngân hàng)\b|https?://|www\.',re.I)

def sha(p):return hashlib.sha256(Path(p).read_bytes()).hexdigest()
def normalize_input(text):
    if not isinstance(text,str) or len(text)>MAX_INPUT or not text.strip():raise ValueError('invalid input')
    t=unicodedata.normalize('NFKC',text)
    t=''.join(c for c in t if c not in '\u200b\ufeff\u00ad')
    t=preprocess_message(t)
    if not t.strip() or len(t)>MAX_INPUT:raise ValueError('empty or overlong normalized input')
    return t

def guard(t):return bool(SENSITIVE.search(t) or len(normalize(t))>MAX_LEN)
def sigmoid(z):
    return 1/(1+math.exp(-z)) if z>=0 else math.exp(z)/(1+math.exp(z))
def route(p,g,policy):
    if policy['mode']=='always_stack':return 'stack'
    if not g and p<policy['low']:return 'lr_low'
    if p>=policy['high']:return 'lr_high'
    return 'stack'

def export_lr(lr,path):
    v,m=lr.steps[0][1],lr.steps[1][1]
    assert v.analyzer=='char' and v.ngram_range==(3,5) and v.lowercase and v.sublinear_tf and v.norm=='l2' and not v.strip_accents
    assert list(m.classes_)==[0,1]
    obj={'vocab':{k:[float(v.idf_[i]),float(m.coef_[0,i])] for k,i in v.vocabulary_.items()},'intercept':float(m.intercept_[0])}
    Path(path).write_text(json.dumps(obj,ensure_ascii=False,separators=(',',':')),encoding='utf8')

class PortableLR:
    def __init__(self,path):
        x=json.loads(Path(path).read_text(encoding='utf8'));self.vocab=x['vocab'];self.intercept=x['intercept']
    def predict(self,t):
        s=re.sub(r'\s\s+',' ',t.lower());counts=collections.Counter(s[i:i+n] for n in (3,4,5) for i in range(len(s)-n+1) if s[i:i+n] in self.vocab)
        norm=0.;dot=0.
        for k,c in counts.items():
            idf,w=self.vocab[k];tf=(1+math.log(c))*idf;norm+=tf*tf;dot+=tf*w
        return sigmoid(self.intercept+(dot/math.sqrt(norm) if norm else 0.))

def export_cnn(cnn,vocab,directory):
    d=Path(directory);(d/'cnn_vocab.json').write_text(json.dumps(vocab,ensure_ascii=False),encoding='utf8')
    np.savez_compressed(d/'cnn_weights.npz',**{k:v.detach().cpu().numpy() for k,v in cnn.state_dict().items()})

class Model:
    def __init__(self,directory):
        self.directory=Path(directory);m=self.directory/'manifest.json';self.manifest=json.loads(m.read_text(encoding='utf8'));self.manifest_sha256=sha(m)
        if self.manifest['schema']!=SCHEMA or self.manifest['production_approved'] is not False or self.manifest['labels']!=LABELS:raise ValueError('bad manifest')
        required={'lr.json','cnn_vocab.json','cnn_weights.npz','policy.json','metrics.json'}
        if set(self.manifest['files'])!=required:raise ValueError('bad file list')
        for name,h in self.manifest['files'].items():
            if sha(self.directory/name)!=h:raise ValueError('artifact hash mismatch: '+name)
        self.policy=json.loads((self.directory/'policy.json').read_text(encoding='utf8'))
        self.lr=PortableLR(self.directory/'lr.json');self.vocab=json.loads((self.directory/'cnn_vocab.json').read_text(encoding='utf8'));self.cnn=CharCNN(len(self.vocab)+2)
        with np.load(self.directory/'cnn_weights.npz',allow_pickle=False) as a:
            self.cnn.load_state_dict({k:torch.from_numpy(a[k].copy()) for k in a.files},strict=True)
        self.cnn.eval();self.lock=threading.Lock()
    def cnn_score(self,t):
        with self.lock,torch.inference_mode():return float(self.cnn(torch.tensor([encode(t,self.vocab)],dtype=torch.long)).softmax(1)[0,1])
    def predict(self,text,mode='selected'):
        start=time.perf_counter();t=normalize_input(text);lr=self.lr.predict(t);p=self.policy[mode];g=guard(t);r=route(lr,g,p);cnn=None;stack=None
        if r=='stack':
            cnn=self.cnn_score(t);w=self.policy['meta'];stack=sigmoid(w['intercept']+w['coef'][0]*lr+w['coef'][1]*cnn);positive=stack>=p['threshold']
        else:positive=r=='lr_high'
        return {'label':LABELS[int(positive)],'route':r,'lr_score':lr,'cnn_score':cnn,'stack_score':stack,'cnn_called':cnn is not None,'sensitive_or_long':g,'research_only':True,'production_approved':False,'latency_ms':(time.perf_counter()-start)*1000}
