"""Single independent submission, UTF-8 JSON over stdin/stdout for the Go worker."""
import json
import sys
from pathlib import Path
from policy import decide

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT / 'engine/sms_core'))
from cascade_model import Model, normalize_input, sha
import torch

class Checker:
    def __init__(self):
        torch.set_num_threads(1)
        folder = ROOT / 'engine/sms_core/trained_sms'
        config = json.loads((ROOT / 'engine/reference/recall_policy.json').read_text(encoding='utf8'))
        if config['model_manifest_sha256'] != sha(folder/'manifest.json') or config['main']['score'] != 'max_base':
            raise ValueError('Invalid model policy')
        self.model = Model(folder)
        self.threshold = config['main']['threshold']

    def reply(self, text):
        if not text or len(text) > 10000:
            return 'Gửi riêng phần văn bản cần kiểm tra, tối đa 10.000 ký tự mỗi tin.'
        try:
            t = normalize_input(text)
        except ValueError:
            return 'Nội dung chưa đủ để phân tích. Hãy gửi lại phần văn bản của tin nhắn.'
        score = max(self.model.lr.predict(t), self.model.cnn_score(t))
        state, reason = decide(text, score >= self.threshold)
        if state == 'ALERT':
            return '⚠️ CẢNH BÁO — ' + reason + '. Tạm dừng làm theo yêu cầu. Hãy xác minh qua kênh chính thức trước khi chuyển tiền hoặc cung cấp mã.'
        if state == 'REVIEW':
            return 'CẦN XÁC MINH — ' + reason + '. Hãy kiểm tra danh tính người gửi qua một kênh khác.'
        return 'CHƯA PHÁT HIỆN DẤU HIỆU — Kết quả chỉ dựa trên văn bản bạn gửi và chưa xác nhận giao dịch an toàn.'

if __name__ == '__main__':
    obj = json.load(sys.stdin.buffer)
    reply = Checker().reply(obj['text'])
    sys.stdout.buffer.write(json.dumps({'reply':reply},ensure_ascii=False).encode('utf8'))
