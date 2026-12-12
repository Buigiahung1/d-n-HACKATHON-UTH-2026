"""Post-freeze stress diagnostics on known validation only; no tuning or raw examples exported."""
import argparse,json,zipfile,unicodedata,time,statistics
from pathlib import Path
import numpy as np
from source_data import load
from text_models import LinearModel,CNNModel
from service import Engine,BASE
from sklearn.metrics import f1_score

def main():
    p=argparse.ArgumentParser();p.add_argument('audit_zip');p.add_argument('--models',default=str(BASE/'models'));p.add_argument('--output',required=True);a=p.parse_args();folder=Path(a.models);result={'scope':'Post-freeze known validation stress diagnostics; transformations are generic format/diacritic changes, not adaptive attacks. No threshold or model changes. No real Zalo data.'}
    variants={'original':lambda s:s,'unicode_nfd':lambda s:unicodedata.normalize('NFD',s),'extra_whitespace':lambda s:'  '+s.replace(' ','  ')+'  ','accent_removed':lambda s:''.join(c for c in unicodedata.normalize('NFD',s) if unicodedata.category(c)!='Mn').replace('đ','d').replace('Đ','D')}
    with zipfile.ZipFile(a.audit_zip) as z:
        for kind,base in [('sms','model/data/processed'),('scenario','model/data/external/vnphish/raw/data')]:
            _,val,_=load(z,base,'sms' if kind=='sms' else 'scenario');l=LinearModel(folder/(kind+'_lr.json.gz'));c=CNNModel(folder/(kind+'_cnn.pt'));classes=l.classes;target=[r[1] for r in val];result[kind]={};orig=None
            for name,func in variants.items():
                p1=[];p2=[]
                for t,y,g in val:
                    text=func(t);p1.append([l.predict(text)[k] for k in classes]);p2.append([c.predict(text)[k] for k in classes])
                pp={'lr':np.array(p1),'cnn':np.array(p2),'mean':(np.array(p1)+np.array(p2))/2};preds={k:np.array(classes)[v.argmax(1)] for k,v in pp.items()}
                if orig is None:orig=preds
                result[kind][name]={k:{'macro_f1':float(f1_score(target,v,average='macro',zero_division=0)),'label_agreement_with_original':float((v==orig[k]).mean())} for k,v in preds.items()}
    engine=Engine(folder);fixtures=['Mai đi học lúc 7 giờ nha.','Vui lòng cung cấp mã OTP.','Không cung cấp mã OTP cho người khác.','Chuyển tiền giúp tôi nhé.','Kiểm tra https://example.com/ giúp tôi.'];times=[]
    for s in fixtures:engine.analyze(s)
    for i in range(100):
        start=time.perf_counter();engine.analyze(fixtures[i%len(fixtures)]);times.append((time.perf_counter()-start)*1000)
    result['latency']={'scope':'warm Engine.analyze CPU, 100 calls on 5 synthetic fixtures; includes all text models, rules and URL scoring for URL fixture; no HTTP/network/Zalo','n':len(times),'mean_ms':statistics.mean(times),'p50_ms':float(np.percentile(times,50)),'p95_ms':float(np.percentile(times,95)),'p99_ms':float(np.percentile(times,99))}
    Path(a.output).write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print(json.dumps(result,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
