"""Offline URL lexical inference: no DNS, HTTP or live URLs opened."""
import ipaddress,math,re,unicodedata,json,gzip
from urllib.parse import urlsplit
from collections import Counter
from pathlib import Path
BASE=Path(__file__).resolve().parent

def parse_url(url):
    s=''.join(c for c in unicodedata.normalize('NFKC',url).strip() if unicodedata.category(c)!='Cf')
    if not s or len(s)>4096 or any(c.isspace() or unicodedata.category(c)=='Cc' for c in s) or '\\' in s:raise ValueError('unsupported URL')
    p=urlsplit(s if re.match(r'^[a-zA-Z][a-zA-Z0-9+.-]*://',s) else 'https://'+s)
    if p.scheme.lower() not in ('http','https') or not p.hostname:raise ValueError('unsupported scheme/host')
    h=p.hostname.lower().rstrip('.')
    try:h=ipaddress.ip_address(h).compressed
    except ValueError:
        h=h.encode('idna').decode('ascii');a=h.split('.')
        if len(h)>253 or len(a)<2 or any(not re.fullmatch(r'[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?',v) for v in a):raise ValueError('invalid host')
    _=p.port
    return p,h
class PSL:
    def __init__(self,path=BASE/'public_suffix_list.dat'):
        self.exact=set();self.wild=set();self.exc=set()
        for x in Path(path).read_text(encoding='utf-8').splitlines():
            x=x.strip();target=self.exact
            if not x or x.startswith('//'):continue
            if x.startswith('!'):target=self.exc;x=x[1:]
            elif x.startswith('*.'):target=self.wild;x=x[2:]
            try:target.add(x.encode('idna').decode('ascii').lower())
            except UnicodeError:continue
    def group(self,h):
        try:return str(ipaddress.ip_address(h))
        except ValueError:pass
        a=h.split('.');n=1
        for i in range(len(a)):
            s='.'.join(a[i:]);k=len(a)-i
            if s in self.exc:n=k-1;break
            if s in self.exact:n=max(n,k)
            if i and s in self.wild:n=max(n,k+1)
        return '.'.join(a[-min(len(a),n+1):])
def representation(url):
    p,h=parse_url(url);h=h[4:] if h.startswith('www.') else h
    return ('[userinfo]@' if p.username is not None else '')+h+(':'+str(p.port) if p.port is not None else '')+p.path+('?' + p.query if p.query else '')
def features(url):
    p,h=parse_url(url);x=representation(url);h=h[4:] if h.startswith('www.') else h
    try:ipaddress.ip_address(h);ip=1
    except ValueError:ip=0
    c=Counter(x);n=max(1,len(x));entropy=-sum(v/n*math.log2(v/n) for v in c.values());a=h.split('.')
    return [len(x),len(h),len(p.path),len(p.query),h.count('.'),h.count('-'),x.count('%'),x.count('@'),x.count('/'),sum(t.isdigit() for t in x)/n,sum(t.isdigit() for t in h)/max(1,len(h)),entropy,ip,int('xn--' in h),int(p.username is not None),int(any(ord(t)>127 for t in x)),len(p.query.split('&')) if p.query else 0,len(a[-1]),max(map(len,a)),x.count('='),x.count('_'),x.count('-'),x.count('.')]
def grams(url):
    x=representation(url).casefold();return [x[i:i+n] for n in (3,4,5) for i in range(len(x)-n+1)]
def sigmoid(z):return 1/(1+math.exp(-max(-700,min(700,z))))
class URLModel:
    def __init__(self,path):
        with gzip.open(path,'rt',encoding='utf-8') as f:self.d=json.load(f)
        if self.d['feature_version']!='lexical-v2':raise ValueError('feature mismatch')
    def scores(self,url):
        d=self.d;x=features(url);r=d['lr'];out={'lexical_lr':sigmoid(r['intercept']+sum((v-m)/s*w for v,m,s,w in zip(x,r['mean'],r['scale'],r['coef'])))};z=d['gb']['baseline']
        for tree in d['gb']['trees']:
            i=0
            while not tree[i][0]:
                _,f,t,l,r,_=tree[i];i=l if x[f]<=t else r
            z+=tree[i][5]
        out['hist_gb']=sigmoid(z);r=d['char'];z=r['intercept'];norm=0;weighted=[]
        for k,n in Counter(grams(url)).items():
            if k not in r['weights']:continue
            idf,w=r['weights'][k];v=(1+math.log(n))*idf;weighted.append((v,w));norm+=v*v
        if norm:z+=sum(v*w for v,w in weighted)/math.sqrt(norm)
        out['char_lr']=sigmoid(z);out['mean_ensemble']=sum(out.values())/3;return out
    def score(self,url):return self.scores(url)[self.d['selected']]
    def classify(self,url):
        v=self.score(url);return {'status':'elevated' if v>=self.d['high_threshold'] else 'review' if v>=self.d['review_threshold'] else 'no_model_flag','phishing_model_score':v,'model':self.d['selected'],'calibrated':False}
