"""Escalate on concrete requests and keep model-only signals at review level."""
import re
import unicodedata

from policy_v4 import CONTROL, SECRET, fold

SPLIT = re.compile(r"[.!?;\n]+|\b(?:nhung|tuy nhien)\b")
SHARE = re.compile(r"\b(?:doc|gui|cung cap|tiet lo|dua|chia se|chup|cho (?:anh|toi|minh|chi|em))\b")
NEGATED = re.compile(r"\b(?:khong(?: bao gio| can| duoc| nen)?|dung)\s+(?:doc|gui|cung cap|tiet lo|dua|chia se|chuyen|nap|cai|bam|quet)\b")
ADVICE_QUERY = re.compile(r"\b(?:co nen|co phai|la gi|nghia la gi|lam sao|co an toan|co lua dao|co phai lua dao)\b")
MONEY_REQUEST = re.compile(r"(?:^\s*|\b(?:hay|vui long|yeu cau|bat buoc|phai|can|giup)\s+)(?:chuyen|nap|nop|dong|thanh toan|tra)(?:\s+\w+){0,6}\s+(?:tien|khoan|phi|coc|thue|von|trieu|nghin|k|dong|\d+)\b")
DECEPTION = re.compile(r"\b(?:tai khoan an toan|tai khoan kiem tra|doi soat de hoan tien|phi mo khoa|mo khoa giai ngan|giai ngan khoan vay|nhan (?:qua|giai|thuong)|giu suat|mua nhiem vu|hoan lai gap doi|giu bi mat|khong duoc bao|neu khong se bi bat|de tranh bi bat)\b")
PRESSURE = re.compile(r"\b(?:gap|ngay lap tuc|trong vong|sap bi khoa|neu khong|truoc khi het han)\b")
ACTION = re.compile(r"\b(?:bam|quet|nhap|tai|cai|xac minh|cap quyen|mo khoa|chuyen|nap|dong|nop|tra|thanh toan)\b")
TARGET = re.compile(r"\b(?:ma|otp|mat khau|thong tin|tai khoan|ung dung|duong dan|link|lien ket|tien|phi|coc|quyen)\b")
CONTEXT = re.compile(r"\b(?:buoi hop|lich hen|lich phong van|hoa don|theo hop dong|hoc phi|da chuyen|da thanh toan|khong thu phi|tren ung dung chinh thuc|khong can tai|thoi tiet|troi co mua|di hoc|xuong nhan hang|dang giao hang|truoc cong)\b")
EXPLANATION = re.compile(r"\b(?:toi|minh|em) (?:da )?gui\b.{0,30}\b(?:thong bao|tai lieu|cong van|huong dan)\b")


def classify(text: str, model_positive: bool) -> tuple[str, str]:
    clean = "".join(c for c in unicodedata.normalize("NFKC", text) if unicodedata.category(c) != "Cf")
    folded = fold(clean)
    advice = False
    actionable = False
    for clause in SPLIT.split(fold(clean.replace("\n", ". "))):
        if NEGATED.search(clause) or ADVICE_QUERY.search(clause) or EXPLANATION.search(clause):
            advice = True
            continue
        if SECRET.search(clause) and SHARE.search(clause):
            return "ALERT", "Tin nhắn yêu cầu cung cấp mã xác thực hoặc thông tin bí mật"
        if CONTROL.search(clause):
            return "ALERT", "Tin nhắn yêu cầu cấp quyền truy cập thiết bị"
        if MONEY_REQUEST.search(clause):
            if DECEPTION.search(clause):
                return "ALERT", "Yêu cầu chuyển tiền kèm lý do đáng ngờ"
            if DECEPTION.search(folded):
                return "REVIEW", "Yêu cầu chuyển tiền đi kèm một dấu hiệu cần đối chiếu"
            if PRESSURE.search(clause) and not CONTEXT.search(clause):
                actionable = True
        if ACTION.search(clause) and TARGET.search(clause) and not CONTEXT.search(clause):
            actionable = True
    if model_positive and (actionable or (len(folded.split()) >= 12 and not advice and not CONTEXT.search(folded))):
        return "REVIEW", "Nội dung có dấu hiệu giống tin rác hoặc lừa đảo, cần thêm bằng chứng"
    return "NO_ALERT", "Chưa thấy dấu hiệu rõ ràng trong nội dung này"
