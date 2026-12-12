"""Offline supplementary URL classifier. Scores are not calibrated probabilities."""
import gzip,json,math,re
from collections import Counter
from url_model import parse_url,features,grams,sigmoid

def structural_grams(url):
    p,h=parse_url(url);h=re.sub(r'\d','0',h.removeprefix('www.'));s='H|'+h+'|P|'+re.sub(r'\d+','0',p.path.casefold())+'|Q|'+re.sub(r'\d+','0',p.query.casefold())
    return [s[i:i+n] for n in (2,3,4,5) for i in range(len(s)-n+1)]
class URLSupplement:
    def __init__(self,path):
        with gzip.open(path,'rt',encoding='utf8') as f:self.d=json.load(f)
        if self.d['version']!='url-supplement-v3':raise ValueError('Unsupported URL model')
    def score(self,u):
        d=self.d;z=d['intercept']
        for fn,weights in zip((grams,structural_grams),d['weights']):
            terms=[((1+math.log(n))*weights[k][0],weights[k][1]) for k,n in Counter(fn(u)).items() if k in weights];norm=math.sqrt(sum(v*v for v,_ in terms))
            if norm:z+=sum(v*w for v,w in terms)/norm
        if d['mode']=='combined':
            r=d['lex'];z+=sum(max(-8,min(8,(v-m)/s))*r['multiplier']*w for v,m,s,w in zip(features(u),r['mean'],r['scale'],r['weights']))
        return sigmoid(z)
    def classify(self,u):
        p=self.score(u);return {'score':p,'status':'elevated' if p>=self.d['high_threshold'] else 'review' if p>=self.d['review_threshold'] else 'no_model_flag','calibrated':False}
