"""Short-lived, per-session evidence codes. Never retain conversation text."""
import re
import time
from threading import Lock

from api.server import normalize_intent


SIGNALS = {
    "CONTACT_CHANGE": r"doi so|so moi|mat dien thoai",
    "AVOID_VERIFY": r"hu mic|hong mic|khong goi duoc|dung goi|khong the goi",
    "URGENCY": r"gap|khan cap|ngay lap tuc",
    "SECRECY": r"giu bi mat|dung noi voi ai|khong duoc ke|(?:dung|khong duoc) (?:bao|noi|lien he) (?:cho |voi )?(?:gia dinh|nguoi than|ai)",
    "AUTHORITY_CLAIM": r"(?:toi|minh|anh|chi|em|day) (?:la|ben|goi tu) (?:can bo |nhan vien )?(?:cong an|ngan hang|vien kiem sat|toa an|co quan thue)",
    "COERCION": r"(?:dang|se|sap) bi (?:bat|dieu tra|khoi to|khoa tai khoan)|(?:phong toa|khoa) tai khoan (?:ngay|trong)",
    "REMOTE_ACCESS": r"chia se man hinh|(?:cai|tai|bat|cho phep) (?:phan mem |ung dung )?dieu khien tu xa",
    "PRIZE_CLAIM": r"(?:ban|anh|chi|em) (?:da )?(?:trung thuong|nhan duoc giai thuong)",
    "ADVANCE_FEE": r"(?:nop|dong|chuyen) (?:truoc )?(?:tien )?phi (?:de )?(?:nhan qua|nhan thuong|giai ngan|rut tien)",
    "NEW_PAYEE": r"(?:tai khoan|stk) (?:cua )?(?:ban|nguoi khac|moi|dong nghiep)",
    "TRANSFER": r"ck|chuyen (?:gap|khoan|tien|vao|cho|\d+)",
}


def context_signals(body):
    """Extract only codes from a turn; never retain source text or transcriptions."""
    current = set()
    for clause in re.split(r"[,;.!?\n]|\bnhung\b", normalize_intent(body)):
        if re.search(r"\b(?:khong|ko|dung|tuyet doi khong)\b.{0,24}\b(?:chia se|cho phep|bat|cai|tai|nop|dong|doc|cung cap)\b",clause):
            continue
        if re.search(r"\b(?:da|vua) (?:nop|dong|cai|chia se)\b",clause):
            continue
        if re.search(r"\b(?:canh bao|khong nen|(?:khong|ko|chua) (?:he )?(?:doi so|co so moi|mat dien thoai)|(?:da|vua) (?:chuyen|ck)|thanh cong|hoan tat)\b", clause):
            continue
        if re.search(r"\b(?:dung|khong|ko)\b.{0,22}\b(?:chuyen|ck|gui tien)\b", clause):
            continue
        for code,pattern in SIGNALS.items():
            if re.search(r"\b(?:" + pattern + r")\b", clause):
                current.add(code)
    return current


def add_context_evidence(result, body):
    current = context_signals(body)
    result["evidence"] = sorted(current.union(result["evidence"]))
    return current


def apply_callback(result, callback):
    """A user's report can add caution, never attest identity or lower risk."""
    if callback == "unknown":
        return
    result["evidence"].append("CALLBACK_"+callback.upper())
    if callback == "match":
        result["action"] += " Kết quả gọi lại do bạn cung cấp, không phải xác thực của hệ thống."
        return
    if callback == "mismatch" and "TRANSFER" in result["evidence"]:
        result["risk"] = "HIGH_RISK"
    elif result["risk"] == "LOW_RISK":
        result["risk"] = "REVIEW"
    result["action"] = "Tạm dừng giao dịch. Xác minh qua một kênh độc lập khác. "+result["action"]


class Campaigns:
    def __init__(self, clock=time.monotonic):
        self.clock = clock
        self.entries = {}
        self.lock = Lock()

    def clear(self, key):
        with self.lock:
            self.entries.pop(key, None)

    def update(self, key, body, result):
        current = add_context_evidence(result, body)
        return self._append(key, current, result)

    def snapshot(self, key):
        # Identity of this immutable-by-convention entry marks the turn
        # preceding a slow media job. Never apply a late result after clear.
        with self.lock:
            now = self.clock()
            self._prune(key, now)
            return self.entries.setdefault(key, (now + 300, []))

    def merge_media(self, key, pending, result):
        evidence = set(result["evidence"])
        current = evidence.intersection(SIGNALS)
        if not current or evidence.intersection({"WARNING", "RECEIPT"}):
            return result
        return self._append(key, current, result, pending)

    def _prune(self, key, now):
        self.entries = {k:v for k,v in self.entries.items() if v[0] > now}
        if len(self.entries) >= 4096 and key not in self.entries:
            raise ValueError("Context capacity")

    def _append(self, key, current, result, pending=None):
        with self.lock:
            now = self.clock()
            self._prune(key, now)
            if pending is not None and self.entries.get(key) is not pending:
                return result
            previous = self.entries.get(key, (0, []))[1]
            turns = (previous + [current])[-6:]
            self.entries[key] = now + 300, turns
        flags = set().union(*turns)
        pressure = {"AUTHORITY_CLAIM","COERCION","SECRECY","AVOID_VERIFY","URGENCY"}
        sensitive = {"REMOTE_ACCESS","ADVANCE_FEE"}
        payment_cues = {"CONTACT_CHANGE","AVOID_VERIFY","NEW_PAYEE","SECRECY",
                        "AUTHORITY_CLAIM","COERCION","PRIZE_CLAIM"}
        # Escalate only for a relevant new turn. An old request must not turn
        # an unrelated message into a fresh demand.
        if current & sensitive and flags & (pressure | {"PRIZE_CLAIM","CONTACT_CHANGE"}):
            result.update(risk="HIGH_RISK",evidence=sorted(flags.union(result["evidence"])),
                          action="Dừng thao tác. Không cấp quyền điều khiển hay nộp phí. Kiểm tra qua số chính thức.")
        elif current & (payment_cues | {"TRANSFER"}) and "TRANSFER" in flags and flags & payment_cues:
            result.update(risk="HIGH_RISK", evidence=sorted(flags.union(result["evidence"])),
                          action="Dừng chuyển tiền. Gọi lại số đã lưu từ trước để xác minh người nhận.")
        elif current and (current & sensitive or len(flags & pressure)>=2) and result["risk"]!="HIGH_RISK":
            result.update(risk="REVIEW",evidence=sorted(flags.union(result["evidence"])),
                          action="Có dấu hiệu gây sức ép hoặc đề nghị nhạy cảm. Tạm dừng và xác minh độc lập.")
        return result
