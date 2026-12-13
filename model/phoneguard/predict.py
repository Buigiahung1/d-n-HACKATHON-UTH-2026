"""Offline prediction for the anonymized SMS context candidate."""
import argparse, json, re
from pathlib import Path
import joblib

def normalize(text):
    return re.sub(r'(?<!\w)(?:\+?84|0)(?:[35789]\d{2})[\s.-]?\d{3}[\s.-]?\d{3,4}(?!\w)',' [PHONE] ',text)

def main():
    try: __import__('sys').stdout.reconfigure(encoding='utf-8')
    except Exception: pass
    p=argparse.ArgumentParser(); p.add_argument('--model',default='model/phoneguard/phone_context_v1/phone_context_model.joblib'); p.add_argument('--text',required=True); a=p.parse_args()
    model=joblib.load(Path(a.model)); score=float(model.predict_proba([normalize(a.text)])[0,1])
    print(json.dumps({'threat_type':'spam_or_scam','score':score,'risk':'HIGH' if score>=.5 else 'NO_SIGNAL','check_status':'ran','engine':'phone-context-char-lr-v1','limitation':'Số điện thoại không phải nhãn; unknown không có nghĩa an toàn.'},ensure_ascii=False))
if __name__=='__main__': main()
