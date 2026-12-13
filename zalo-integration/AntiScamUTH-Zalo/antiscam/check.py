"""Single independent submission, UTF-8 JSON over stdin/stdout for the Go worker."""
import json
import os
import sys
from pathlib import Path
from chat_model import ChatModel, SCHEMA, normalized
from chat_policy import classify
from policy import decide

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parents[2]
sys.path.insert(0, str(REPO))
try:
    from model.urlguard.zalo_adapter import url_evidence
except ImportError:
    url_evidence = None

class LegacyModel:
    def __init__(self):
        from cascade_model import Model, sha
        import torch

        torch.set_num_threads(1)
        folder = ROOT / 'engine/sms_core/trained_sms'
        config = json.loads((ROOT / 'engine/reference/recall_policy.json').read_text(encoding='utf8'))
        if config['model_manifest_sha256'] != sha(folder/'manifest.json') or config['main']['score'] != 'max_base':
            raise ValueError('Invalid model policy')
        self.model = Model(folder)
        self.threshold = config['main']['threshold']

    def positive(self, text):
        return max(self.model.lr.predict(text), self.model.cnn_score(text)) >= self.threshold


class Checker:
    def __init__(self):
        candidate = ROOT / "engine/chat_candidate_v2"
        self.legacy = os.environ.get("ANTISCAM_ZALO_USE_LEGACY") == "1" or not candidate.is_dir()
        self.engine = "antiscam-v4.1" if self.legacy else SCHEMA
        self.model = LegacyModel() if self.legacy else ChatModel(candidate)

    def reply(self, text):
        if not text or len(text) > 10000:
            return 'Gửi riêng phần văn bản cần kiểm tra, tối đa 10.000 ký tự mỗi tin.'
        try:
            if self.legacy:
                from cascade_model import normalize_input
                t = normalize_input(text)
                state, reason = decide(text, self.model.positive(t))
            else:
                t = normalized(text)
                state, reason = classify(text, self.model.score(t) >= self.model.threshold)
        except ValueError:
            return 'Nội dung chưa đủ để phân tích. Hãy gửi lại phần văn bản của tin nhắn.'
        # URL evidence remains separate and never opens the submitted URL.
        urls = url_evidence(text) if url_evidence is not None else []
        phishing = [check for item in urls for check in item.get('checks', [])
                    if check.get('threat_type') == 'phishing_url']
        if self.legacy and any(item['risk'] == 'HIGH' for item in urls):
            state, reason = 'ALERT', 'Mô hình URL phát hiện dấu hiệu phishing'
        elif any(check['risk'] == 'HIGH' for check in phishing):
            url_reason = 'Chuỗi URL có dấu hiệu phishing, cần xác minh địa chỉ đích'
            if state == 'ALERT':
                reason += '; ' + url_reason
            else:
                state, reason = 'REVIEW', url_reason
        elif (self.legacy and urls) or any(check['risk'] in {'CAUTION', 'INSUFFICIENT'} for check in phishing):
            if state != 'ALERT':
                state, reason = 'REVIEW', 'Chưa có đủ dữ liệu để kiểm tra đường dẫn'
        elif url_evidence is None and ('://' in text or 'www.' in text):
            if state!='ALERT': state='REVIEW'
            reason+='; URL analyzer chưa khả dụng'
        if state == 'ALERT':
            return '⚠️ CẢNH BÁO — ' + reason + '. Tạm dừng làm theo yêu cầu. Hãy xác minh qua kênh chính thức trước khi chuyển tiền hoặc cung cấp mã.'
        if state == 'REVIEW':
            return 'CẦN XÁC MINH — ' + reason + '. Hãy kiểm tra danh tính người gửi qua một kênh khác.'
        return 'Chưa thấy dấu hiệu lừa đảo rõ ràng trong tin nhắn này.'

if __name__ == '__main__':
    obj = json.load(sys.stdin.buffer)
    checker = Checker()
    reply = checker.reply(obj['text'])
    sys.stdout.buffer.write(json.dumps({'reply': reply, 'engine': checker.engine}, ensure_ascii=False).encode('utf8'))
