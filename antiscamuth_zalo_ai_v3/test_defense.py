"""Bounded defensive regression suite, no live URLs, no adaptive evasion search."""
import unittest,unicodedata,re
from service import Engine
from unittest.mock import patch
class Defense(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.e=Engine()
    def test_unicode_and_whitespace_consistency(self):
        samples=['Vui lòng cung cấp mã OTP.','Không cung cấp mã OTP cho bất kỳ ai.','Bạn chuyển tiền giúp tôi nhé.','Mai đi học lúc 7 giờ.','Kiểm tra https://example.invalid/']
        for text in samples:
            expected=self.e.analyze(text)['action']
            for v in [unicodedata.normalize('NFD',text),'  '+text+'  ',re.sub(' +','   ',text)]:
                with self.subTest(sample=samples.index(text)):self.assertEqual(self.e.analyze(v)['action'],expected)
    def test_nonaccent_sensitive_and_negation(self):
        self.assertEqual(self.e.analyze('Vui long cung cap ma OTP')['action'],'REFUSE_SENSITIVE_REQUEST');self.assertEqual(self.e.analyze('Khong cung cap ma OTP')['action'],'REVIEW_SAFETY_WARNING')
    def test_text_and_url_risk_priority(self):
        self.assertEqual(self.e.analyze('Vui lòng cung cấp mã OTP. https://example.invalid/')['action'],'REFUSE_SENSITIVE_REQUEST')
    def test_no_trusted_url_from_model(self):
        with patch.object(self.e.url_v3,'classify',return_value={'status':'no_model_flag','score':0.01}):
            self.assertEqual(self.e.analyze('https://example.invalid/')['action'],'VERIFY_LINK')
    def test_empty_overlong_unsupported(self):
        for s in ['', ' '*5,'a'*8001]:
            with self.assertRaises(ValueError):self.e.analyze(s)
        self.assertIn(self.e.analyze('file://example.invalid/')['action'],['VERIFY_LINK','VERIFY_LINK_RISK'])
    def test_semantic_additive_not_auto(self):
        class FakeSemantic:
            task='scenario'
            def predict(self,text):return {'benign':.01,'task_scam':.99}
        old=self.e.phobert;self.e.phobert=FakeSemantic()
        try:r=self.e.analyze('Mai đi học lúc 7 giờ.');self.assertFalse(r['auto_send']);self.assertIn('phobert_experimental_review_signal',r['evidence']);self.assertNotIn(r['action'],['REFUSE_SENSITIVE_REQUEST','VERIFY_PAYMENT','VERIFY_LINK_RISK'])
        finally:self.e.phobert=old
if __name__=='__main__':unittest.main(verbosity=2)
