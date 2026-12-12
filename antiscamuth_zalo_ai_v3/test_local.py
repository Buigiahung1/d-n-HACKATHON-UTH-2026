"""Deterministic policy and API regression tests, using only harmless fixtures."""
import json,os,threading,unittest,tempfile,shutil,urllib.request,urllib.error,time,statistics,unicodedata
from pathlib import Path
from unittest.mock import patch
from service import Engine,make_server,BASE,behaviors,canonical_text
from url_model import PSL,parse_url,representation

class Tests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.e=Engine()
    def check(self,s,actions):
        r=self.e.analyze(s);self.assertIn(r['action'],actions);self.assertFalse(r['auto_send']);return r
    def test_sensitive_request(self):
        self.check('Vui lòng cung cấp mã OTP.',{'REFUSE_SENSITIVE_REQUEST'})
    def test_warning_not_request(self):
        r=self.check('Không cung cấp mã OTP cho bất kỳ ai.',{'REVIEW_SAFETY_WARNING'});self.assertIsNone(r['suggested_reply'])
    def test_independent_clauses(self):
        self.check('Không cung cấp mật khẩu. Vui lòng gửi mã OTP.',{'REFUSE_SENSITIVE_REQUEST'})
    def test_payment(self):
        self.check('Bạn chuyển tiền giúp tôi nhé.',{'VERIFY_PAYMENT'})
    def test_negated_payment(self):
        self.assertFalse(behaviors('Không chuyển tiền cho người lạ.')[2])
    def test_normal_no_auto_reply(self):
        r=self.check('Mai đi học lúc 7 giờ nha.',{'NO_FLAG','REVIEW_SMS_SIGNAL','VERIFY_MESSAGE'});self.assertFalse(r['auto_send'])
    def test_url(self):
        r=self.check('Kiểm tra https://example.com/ và example.org nhé.',{'VERIFY_LINK','VERIFY_LINK_RISK'});self.assertEqual(r['links_found'],2);self.assertEqual(len(r['links_checked']),2);self.assertIn(r['links_checked'][0]['status'],{'no_model_flag','review','elevated'})
    def test_url_model_affects_policy(self):
        with patch.object(self.e.url_v3,'classify',return_value={'status':'elevated','score':.99,'calibrated':False}):self.check('https://example.com/',{'VERIFY_LINK_RISK'})
        with patch.object(self.e.url_v3,'classify',return_value={'status':'no_model_flag','score':.01,'calibrated':False}):self.check('https://example.com/',{'VERIFY_LINK'})
    def test_unsupported_uri(self):
        self.check('file://example.invalid/document',{'VERIFY_LINK','VERIFY_LINK_RISK'})
    def test_bounded_link_count(self):
        r=self.check(' '.join('https://example.com/page'+str(i) for i in range(12)),{'VERIFY_LINK','VERIFY_LINK_RISK'});self.assertEqual(r['links_omitted'],2)
    def test_long_message(self):
        r=self.e.analyze(('Nội dung minh họa. '*35)+'Vui lòng cung cấp mã OTP.');self.assertEqual(r['action'],'REFUSE_SENSITIVE_REQUEST');self.assertIn('cnn_input_truncated',r['evidence'])
    def test_unicode(self):
        a='Vui lòng cung cấp mã OTP.';self.assertEqual(self.e.analyze(a)['action'],self.e.analyze(unicodedata.normalize('NFD',a))['action'])
    def test_no_network(self):
        with patch('socket.getaddrinfo',side_effect=AssertionError('network forbidden')),patch('socket.create_connection',side_effect=AssertionError('network forbidden')):
            self.check('https://example.com/',{'VERIFY_LINK','VERIFY_LINK_RISK'})
    def test_parity_representation(self):
        self.assertEqual(representation('http://www.example.com/a'),representation('https://example.com/a'));self.assertEqual(PSL().group('sub.example.com.vn'),'example.com.vn')
    def test_bad_input(self):
        for s in [None,'',' '*4,'a'*8001]:
            with self.assertRaises(ValueError):self.e.analyze(s)
    def test_hash_mismatch(self):
        with tempfile.TemporaryDirectory() as td:
            f=Path(td);shutil.copytree(BASE/'models',f/'models');p=f/'models'/'sms_lr.json.gz';p.write_bytes(p.read_bytes()+b'x')
            with self.assertRaises(ValueError):Engine(f/'models')
    def test_robust_models_loaded(self):
        self.assertTrue(self.e.health()['orthography_supplement']);r=self.e.analyze('Vui long xac minh thong tin.');self.assertIsNotNone(r['models']['sms_robust_lr']);self.assertFalse(r['auto_send'])
    def test_http_contract(self):
        token='test-only-'+('a'*24);srv=make_server(self.e,token,0);t=threading.Thread(target=srv.serve_forever,daemon=True);t.start();url='http://127.0.0.1:'+str(srv.server_port)
        def req(body=None,auth=True,path='/analyze'):
            h={'Content-Type':'application/json'}
            if auth:h['Authorization']='Bearer '+token
            return urllib.request.urlopen(urllib.request.Request(url+path,data=body,headers=h),timeout=5)
        try:
            with req(path='/health') as r:self.assertEqual(json.load(r)['url_model'],self.e.url.d['selected'])
            with req(json.dumps({'text':'Vui long cung cap ma OTP'}).encode()) as r:self.assertEqual(json.load(r)['action'],'REFUSE_SENSITIVE_REQUEST')
            with self.assertRaises(urllib.error.HTTPError) as cm:req(b'{}',False)
            self.assertEqual(cm.exception.code,401)
            with self.assertRaises(urllib.error.HTTPError) as cm:req(b'{}')
            self.assertEqual(cm.exception.code,400)
            with self.assertRaises(urllib.error.HTTPError) as cm:req(b'x'*65537)
            self.assertEqual(cm.exception.code,413)
        finally:srv.shutdown();srv.server_close();t.join()
if __name__=='__main__':unittest.main(verbosity=2)
