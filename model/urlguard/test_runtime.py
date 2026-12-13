import csv
import hashlib
import json
import socket
import subprocess
import threading
import urllib.request
from pathlib import Path
from unittest.mock import patch
import pytest
from .features import extract, NAMES
from .runtime import load_model, analyze_url, analyze_qr, analyze_message, aggregate, payment
from .pipeline import ROOT, audit
from api.server import analyze_message as sms, ApiHandler
from http.server import ThreadingHTTPServer


@pytest.fixture(scope='module')
def model(): return load_model()


def js(data):
    run=subprocess.run(['node','model/urlguard/parity.cjs'],input=json.dumps(data),text=True,encoding='utf8',capture_output=True,cwd=ROOT,check=True)
    return json.loads(run.stdout)


def test_actual_dataset_domain_split_and_hashes(tmp_path):
    rows,_=audit(ROOT.parent/'phishvn-training-data',tmp_path)
    groups={s:{m['domain'] for r,_,m in rows if r['split']==s} for s in ['train','val','test']}
    assert not groups['train'] & groups['val']
    assert not groups['train'] & groups['test']
    assert not groups['val'] & groups['test']
    assert len(rows)==36261


def test_url_js_parity_on_heldout_data(model):
    with (ROOT.parent/'phishvn-training-data/clean.csv').open(encoding='utf8') as f:
        urls=[r['url'] for r in csv.DictReader(f) if r['split']=='test'][:1000]
    results=js({'mode':'urls','urls':urls})
    for url,result in zip(urls,results):
        v,_=extract(url,set(model['psl_rules']))
        assert result.get('error') is None
        assert result['features']==pytest.approx(v,abs=1e-10)
        assert result['analysis']['score']==pytest.approx(analyze_url(url,model)['checks'][0]['score'],abs=1e-10)


def test_host_privacy_idn_and_scheme(model):
    rules=set(model['psl_rules'])
    raw='https://bank.example:secret@evil.example/otp/123456?token=private#hidden'
    _,m=extract(raw,rules)
    assert m['host']=='evil.example' and m['userinfo']
    result=json.dumps(analyze_url(raw,model))
    assert all(x not in result for x in ['secret','123456','private','hidden'])
    assert extract('https://vietcombank.evil.example/login',rules)[1]['domain']=='evil.example'
    assert extract('bank.com.vn',rules)[1]['domain']=='bank.com.vn'
    assert extract('https://bücher.de',rules)[1]['idn']
    assert extract('http://127.0.0.1',rules)[1]['ip']
    assert extract('http://[::1]',rules)[1]['ip']
    assert extract('http://example.com/a',rules)[0]==extract('https://example.com/a',rules)[0]
    assert analyze_url('https://bit.ly/abc',model)['risk']!='NO_SIGNAL'
    assert len(NAMES)==21 and 'is_https' not in NAMES


@pytest.mark.parametrize('url',['','a'*4097,'https://','https://exa\u200bmple.com','http://x.com:99999','javascript:alert(1)','https://a.com\\@b.com'])
def test_invalid(url,model):
    assert analyze_url(url,model)['risk']=='INSUFFICIENT'


def test_no_network_and_model_failure(model):
    with patch.object(socket,'create_connection',side_effect=AssertionError('unexpected network')):
        assert analyze_url('https://example.com',model)['checks'][0]['check_status']=='ran'
        assert analyze_url('https://example.com',{})['checks'][0]['check_status']=='error'
    assert aggregate([{'risk':'NO_SIGNAL'},{'risk':'INSUFFICIENT'}])=='INSUFFICIENT'
    assert aggregate([{'risk':'HIGH'},{'risk':'INSUFFICIENT'}])=='HIGH'
    corrupt=dict(model,weights=[float('nan')]*21)
    assert analyze_url('https://example.com',corrupt)['checks'][0]['check_status']=='error'
    with patch('model.urlguard.runtime.MODEL', Path('does-not-exist')):
        with pytest.raises(OSError): load_model(Path('does-not-exist'))


def test_qr_routing_and_payment():
    assert analyze_qr('https://example.com')['checks'][0]['threat_type']=='phishing_url'
    assert analyze_qr('WIFI:T:WPA;S:test;P:private;;')['check_status']=='unsupported'
    assert analyze_qr('Xin chao ban, hom nay minh di hoc nhe',sms)['checks'][0]['threat_type']=='spam_or_scam'
    prefix='00020153037045405100006304'
    crc=0xffff
    for b in prefix.encode():
        crc^=b<<8
        for _ in range(8): crc=((crc<<1)^0x1021 if crc&0x8000 else crc<<1)&0xffff
    result=payment(prefix+f'{crc:04X}')
    assert result['valid_structure_crc'] and result['risk']=='INSUFFICIENT'
    assert not payment(prefix+'0000')['valid_structure_crc']
    text=analyze_qr('Vui long xem https://example.com/otp?token=private',sms)
    assert {c['threat_type'] for c in text['checks']}=={'spam_or_scam','phishing_url','malware_url'}


def test_ambiguous_numeric_hosts(model):
    for raw in ['http://127.1','http://0177.0.0.1','http://0x7f000001','http://2130706433']:
        assert analyze_url(raw,model)['checks'][0]['check_status']=='error'
        assert js({'mode':'urls','urls':[raw]})[0].get('error')


def test_web_saved_evidence_and_render(tmp_path):
    import web_python.server as web
    web.DB=tmp_path/'inbox.sqlite'
    # Exercise migration of an existing inbox without losing its rows.
    import sqlite3
    with sqlite3.connect(web.DB) as db:
        db.execute('CREATE TABLE sms(id INTEGER PRIMARY KEY AUTOINCREMENT, src TEXT UNIQUE, sender TEXT, body TEXT, received INTEGER, risk REAL, gov INTEGER)')
        db.execute("INSERT INTO sms(sender,body,received,risk,gov) VALUES('old','retained',1,0,0)")
    web.init()
    with web.connection() as db:
        web.save(db,'synthetic','test','OTP 123456 xem https://user:secret@example.com/private?token=hidden',1)
        db.commit()
        row=db.execute('SELECT * FROM sms WHERE src=?',('synthetic',)).fetchone()
        assert row['aggregate_risk']!='NO_SIGNAL'
        assert all(v not in row['body']+row['analysis_json'] for v in ['secret','hidden','/private'])
        assert db.execute("SELECT body FROM sms WHERE id=1").fetchone()[0]=='retained'
    server=ThreadingHTTPServer(('127.0.0.1',0),web.Handler)
    thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
    try:
        req=urllib.request.Request(f'http://127.0.0.1:{server.server_port}/case/{row["id"]}',headers={'Host':web.HOST})
        with urllib.request.urlopen(req,timeout=5) as r: html=r.read().decode()
        assert 'phishing_url' in html and 'malware_url' in html and 'group_cv_v1' in html
        assert 'secret' not in html
    finally: server.shutdown();server.server_close();thread.join()


def test_sms_unavailable_is_not_safe():
    with patch('api.server.WEIGHTS',None):
        result=analyze_message('OTP 123456',sms)
        assert result['risk']=='INSUFFICIENT' and result['checks'][0]['check_status']=='error'


def test_sms_parity_and_existing_assets():
    from web_python.server import score
    fixtures=json.loads((ROOT/'model/group_cv_v1/android_fixtures.json').read_text(encoding='utf8'))
    results=js({'mode':'sms','messages':[r['raw'] for r in fixtures]})
    for row,j in zip(fixtures,results):
        assert score(row['raw'])==pytest.approx(row['probability'],abs=1e-9)
        assert sms('',row['raw'])['riskScore']==pytest.approx(row['probability'],abs=1e-6)
        assert j['text']==row['text']
        assert j['probability']==pytest.approx(row['probability'],abs=1e-9)
    a=(ROOT/'app/src/main/assets/android_weights.json.gz').read_bytes()
    b=(ROOT/'model/group_cv_v1/android_weights.json.gz').read_bytes()
    # Gzip headers may differ after packaging; compare the actual model bytes.
    import gzip
    assert hashlib.sha256(gzip.decompress(a)).digest()==hashlib.sha256(gzip.decompress(b)).digest()


def test_local_api_contract_and_qr():
    server=ThreadingHTTPServer(('127.0.0.1',0),ApiHandler)
    thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
    try:
        for endpoint,payload in [('analyze',{'sender':'test','body':'Ma OTP cua ban la 123456. Khong chia se.'}),('analyze/qr',{'payload':'https://example.com'})]:
            req=urllib.request.Request(f'http://127.0.0.1:{server.server_port}/api/v1/{endpoint}',data=json.dumps(payload).encode(),headers={'Content-Type':'application/json'})
            with urllib.request.urlopen(req,timeout=5) as r: result=json.load(r)['data']
            if endpoint=='analyze': assert {'sender','riskScore','isSpam','threshold','model'}<=result.keys()
            else: assert result['checks'][0]['threat_type']=='phishing_url'
    finally: server.shutdown();server.server_close();thread.join()


def test_synthetic_robustness_reporting():
    # Synthetic tests exercise execution/contracts, NOT population accuracy.
    samples=['Ma OTP 123456, khong cung cap cho ai.','Ban da chuyen khoan thanh cong tai ngan hang.',
             'Cong an yeu cau chuyen tien de xac minh tai khoan ngay.',
             'Shipper yeu cau dong phi de nhan hang.','Tuyen cong tac vien: nap tien de nhan hoa hong.',
             'Hoc bong yeu cau nop hoc phi tai https://example.invalid/otp?code=123456',
             'Học phí đã nhận, cảm ơn bạn.','Gửi mã OTP ngay.','Gui ma OTP ngay.','Gư\u200bi OTP ngay.']
    results=[analyze_message(s,sms) for s in samples]
    assert all(r['checks'] and r['policy_version']=='evidence-v1' for r in results)
