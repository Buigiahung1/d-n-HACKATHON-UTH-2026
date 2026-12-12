"""Candidate inference and explicit evidence policy. Never follows a supplied URL."""
import json
import math
import re
from pathlib import Path
from .features import NAMES, VERSION, extract

MODEL = Path(__file__).resolve().parents[1]/'url_candidate_v1/url_model.json'
POLICY = 'evidence-v1'
URL_PATTERN = re.compile(r'(?:https?://|www\.)[^\s<>]+|(?<![\w@])(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,63}(?:/[^\s<>]*)?')


def branch(kind, risk, status, engine, reason, **extra):
    return dict(threat_type=kind, risk=risk, check_status=status, engine=engine, reason=reason, **extra)


def aggregate(checks):
    # Scores from different tasks are never averaged.
    risks=[c['risk'] for c in checks]
    for r in ['HIGH','CAUTION','INSUFFICIENT','NO_SIGNAL']:
        if r in risks:
            return r
    return 'INSUFFICIENT'


def load_model(path=MODEL):
    artifact=json.loads(Path(path).read_text(encoding='utf8'))
    if artifact['extractor_version']!=VERSION or artifact['features']!=NAMES or len(artifact['weights'])!=21:
        raise ValueError('model_schema_mismatch')
    if not all(math.isfinite(v) for v in artifact['weights']+[artifact['intercept'],artifact['threshold']]) or not 0<artifact['threshold']<1:
        raise ValueError('model_invalid_values')
    return artifact


def analyze_url(raw, model=None):
    try:
        model=load_model() if model is None else model
        if len(model['weights'])!=21 or not all(math.isfinite(v) for v in model['weights']+[model['intercept'],model['threshold']]):
            raise ValueError('model_invalid_values')
        vector,meta=extract(raw,set(model['psl_rules']))
        z=model['intercept']+sum(a*b for a,b in zip(vector,model['weights']))
        score=1/(1+math.exp(-max(-700,min(700,z))))
        result=branch('phishing_url','HIGH' if score>=model['threshold'] else 'NO_SIGNAL','ran',model['model_version'],
                      'Phân tích chuỗi URL; không xác minh trang đích.',score=score,threshold=model['threshold'])
        # Only safe metadata, never userinfo, path, query or fragment in output/storage.
        result.update(host=meta['host'],registrable_domain=meta['domain'],userinfo=meta['userinfo'],ip=meta['ip'],idn=meta['idn'])
        limitations=['redirects_not_resolved','page_not_fetched','brand_tokens_do_not_prove_ownership']
        if meta['shortener']:
            limitations.append('shortened_destination_unknown')
            if result['risk']=='NO_SIGNAL': result['risk']='INSUFFICIENT'
        result['limitations']=limitations
    except (OSError,ValueError,KeyError,TypeError,UnicodeError,OverflowError):
        result=branch('phishing_url','INSUFFICIENT','error','url-unavailable','URL không hợp lệ hoặc model chưa khả dụng.')
    malware=branch('malware_url','INSUFFICIENT','not_run','urlhaus-unavailable','Chưa có feed URLhaus để đối chiếu; không có trong feed không chứng minh an toàn.')
    return {'policy_version':POLICY,'risk':aggregate([result,malware]),'checks':[result,malware]}


def payment(raw):
    """Bounded EMV TLV + CRC16/CCITT-FALSE validation, no payee trust claim."""
    valid=False
    fields={}
    if len(raw)<=4096 and raw.startswith('000201') and raw.isascii():
        i=0
        try:
            while i<len(raw):
                tag=raw[i:i+2]; size=int(raw[i+2:i+4]);i+=4
                if not tag.isdigit() or tag in fields or size<1 or i+size>len(raw): raise ValueError()
                fields[tag]=raw[i:i+size];i+=size
            crc=0xffff
            for b in raw[:-4].encode('ascii'):
                crc ^= b<<8
                for _ in range(8): crc=((crc<<1)^0x1021 if crc&0x8000 else crc<<1)&0xffff
            valid=raw[-8:-4]=='6304' and fields.get('63','').upper()==f'{crc:04X}' and fields.get('00')=='01'
        except (ValueError,UnicodeError): pass
    return {'format':'EMV-TLV' if raw.startswith('000201') else 'unsupported', 'valid_structure_crc':valid,
            'field_tags':sorted(fields),'risk':'INSUFFICIENT','check_status':'ran',
            'engine':'emv-tlv-crc-v1','reason':'Định dạng hợp lệ không xác minh độ tin cậy người nhận.' if valid else 'Mã thanh toán sai định dạng/CRC hoặc chưa hỗ trợ.'}


def analyze_qr(payload, sms_analyzer=None):
    if not isinstance(payload,str) or not payload.strip() or len(payload)>4096:
        return {'risk':'INSUFFICIENT','check_status':'error','reason':'QR không đọc được hoặc vượt giới hạn.'}
    if payload.startswith('000201'): return payment(payload)
    if URL_PATTERN.fullmatch(payload.strip()): return analyze_url(payload)
    if re.match(r'^[a-zA-Z][a-zA-Z0-9+.-]*:',payload):
        return {'risk':'INSUFFICIENT','check_status':'unsupported','reason':'Định dạng QR chưa hỗ trợ.'}
    if sms_analyzer is None:
        return {'risk':'INSUFFICIENT','check_status':'not_run','reason':'Chưa chạy SMS analyzer.'}
    return analyze_message(payload,sms_analyzer)


def analyze_message(body, sms_analyzer):
    checks=[]
    try:
        sms=sms_analyzer('',body)
        checks.append(branch('spam_or_scam','HIGH' if sms['isSpam'] else 'NO_SIGNAL','ran',sms['model'],
                             'Kết quả model văn bản SMS.',score=sms['riskScore'],threshold=sms['threshold']))
    except Exception:
        checks.append(branch('spam_or_scam','INSUFFICIENT','error','sms-unavailable','Model SMS chưa khả dụng.'))
    urls=list(dict.fromkeys(m.group().rstrip('.,;)') for m in URL_PATTERN.finditer(body)))
    for url in urls[:16]: checks.extend(analyze_url(url)['checks'])
    if len(urls)>16: checks.append(branch('phishing_url','INSUFFICIENT','not_run','url-limit','Vượt giới hạn 16 URL.'))
    return {'risk':aggregate(checks),'policy_version':POLICY,'checks':checks}
