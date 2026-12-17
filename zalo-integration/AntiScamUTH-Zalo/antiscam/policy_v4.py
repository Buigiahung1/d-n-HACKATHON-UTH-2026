"""Incoming text policy. Caller isolates each sender/thread and supplies native V3 decision."""
import re
import unicodedata

def fold(text):
    norm = unicodedata.normalize('NFD', text.casefold().replace('đ','d'))
    return ' '.join(''.join(c for c in norm if not unicodedata.combining(c)).split())

ACTION = re.compile(r'\b(chuyen|nap|nop|dong|thanh toan|gui|tra)\b.{0,38}\b(tien|khoan|phi|coc|thue|von|don|trieu|nghin|k)\b|\bphi (mo khoa|xac minh|giu suat)\b')
SECRET = re.compile(r'\b(otp|mat khau|ma (xac thuc|bao mat|xac nhan|pin)|cvv)\b')
ASK = re.compile(r'\b(doc|gui|cung cap|cho (anh|toi|minh|chi)|chup|nhan lai|tiet lo)\b')
PRESSURE = re.compile(r'\b(gap|ngay lap tuc|giu bi mat|dung (hoi|goi|bao)|sap bi cat|mat het|tai khoan (kiem tra|an toan)|hoan (lai|gap doi)|mo khoa giai ngan|rut (tien|von)|giai ngan|nhan (qua|giai|thuong)|giu suat|xac thuc danh tinh|mua nhiem vu|chuyen thue|mo khoa tai khoan)\b')
CONTROL = re.compile(r'\b(cai|bat|cap|cho phep)\b.{0,60}\b(dieu khien tu xa|quyen tro nang|chia se man hinh)\b')
ADVICE = re.compile(r'\b(khong bao gio|khong duoc|tuyet doi khong|dung|khong nen|cho nen|canh giac|canh bao)\s+(?:\w+\s+){0,2}(gui|doc|cung cap|chuyen|nap|cai|tiet lo|chia se)\b')

def decide(text, v3_positive, previous_incoming=''):
    if not isinstance(text,str) or not text.strip():
        raise ValueError('Incoming text required')
    parts=re.split(r'[.!?;\n]+|\bnhung\b',fold(text.replace('\n','. ')))
    risky=[]
    money=False
    for clause in parts:
        if ADVICE.search(clause):
            continue
        if ASK.search(clause) and SECRET.search(clause):
            risky.append('Yêu cầu cung cấp thông tin xác thực')
        if CONTROL.search(clause):
            risky.append('Yêu cầu cấp quyền truy cập thiết bị')
        money |= bool(ACTION.search(clause))
    if money and (PRESSURE.search(fold(text)) or PRESSURE.search(fold(previous_incoming))):
        risky.append('Yêu cầu giao dịch kèm dấu hiệu gây áp lực hoặc hứa hẹn')
    if risky:
        return 'ALERT',risky[0]
    if v3_positive or money:
        return 'REVIEW','Chưa đủ bằng chứng để phát cảnh báo mạnh'
    return 'NO_ALERT','Chưa phát hiện dấu hiệu trong lượt này'
