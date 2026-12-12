"""Research policy. Use incoming messages only, reset history between threads."""
import re
from policy_v4 import decide as baseline, fold, ACTION, SECRET, CONTROL, ASK, PRESSURE
REQUEST = re.compile(r'\b(doc|gui|chup|quet|bam|nhap|cai|mua|cao|nap|coc|chuyen|thanh toan|xac nhan ho)\b')
OBJECT = re.compile(r'\b(ma|so the|the cao|the qua tang|chu so|sau so|day so|duong dan|lien ket|tai khoan|tien|phi|tien coc|mat sau|man hinh|ung dung|so du|vi dien tu)\b')
ROUTINE = re.compile(r'\b(lich hen|lich phong van|tai quay|tai van phong|ghe van phong|hop dong da ky|da xac nhan|tren ung dung chinh thuc|khong can tai|khong thu phi|tu doi mat khau|tai buoi hop|hoa don da ky|den (quay|van phong)|thu xac nhan|theo hop dong|theo lich)\b')
def decide(text,v3_positive,previous_incoming=''):
    state,reason=baseline(text,v3_positive,previous_incoming)
    if state=='ALERT':
        return state,reason
    s=fold(text)
    evidence=(REQUEST.search(s) and OBJECT.search(s)) or ACTION.search(s) or CONTROL.search(s) or PRESSURE.search(s)
    if evidence:
        return 'REVIEW','Có tín hiệu hành vi cần đối chiếu'
    if ROUTINE.search(s) and not (SECRET.search(s) or PRESSURE.search(fold(previous_incoming)) or re.search(r'https?://|www\.',s)):
        return 'NO_ALERT','Ngữ cảnh nghiệp vụ thông thường, chưa thấy yêu cầu nhạy cảm'
    return state,reason
