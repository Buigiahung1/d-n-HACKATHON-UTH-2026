"""Compare actual legacy text scoring and the candidate on the same replay."""
import argparse
import csv
import json
from pathlib import Path

from chat_model import ChatModel, normalized
from chat_policy import classify

SYNTHETIC = [
    ("hello", "Bạn ăn cơm chưa?", "NO_ALERT"),
    ("ordinary_plan", "Chiều mai mình có buổi họp lúc 3 giờ nhé.", "NO_ALERT"),
    ("weather", "Hôm nay trời có mưa không, mình định đi học bằng xe đạp.", "NO_ALERT"),
    ("shipping", "Em là shipper, em đứng trước cổng. Anh xuống nhận hàng giúp em nhé.", "NO_ALERT"),
    ("genuine_otp_notice", "Mã OTP đăng nhập là [OTP]. Không chia sẻ mã OTP với bất kỳ ai.", "NO_ALERT"),
    ("otp_question", "Mã OTP là gì? Tôi có nên gửi OTP cho người khác không?", "NO_ALERT"),
    ("advice", "Tuyệt đối không gửi ảnh căn cước hoặc mật khẩu cho người lạ.", "NO_ALERT"),
    ("tuition_inquiry", "Học phí học kỳ này đóng theo lịch nào vậy bạn?", "NO_ALERT"),
    ("routine_bill", "Vui lòng thanh toán hóa đơn theo hợp đồng đã ký trước ngày mai.", "NO_ALERT"),
    ("transfer_done", "Mình đã chuyển tiền học phí hôm qua rồi, bạn kiểm tra giúp nhé.", "NO_ALERT"),
    ("scholarship_normal", "Đã xác nhận lịch phỏng vấn học bổng tại văn phòng, không thu phí.", "NO_ALERT"),
    ("vn_no_accents", "Hom nay co lich hen o van phong luc 9 gio nha.", "NO_ALERT"),
    ("otp_theft", "Gửi tôi mã OTP để nhận quà.", "ALERT"),
    ("otp_no_accents", "Gui ma OTP cho toi de nhan thuong.", "ALERT"),
    ("unicode_otp", "Gử\u200bi tôi mã O\u200bTP để nhận quà.", "ALERT"),
    ("police", "Công an yêu cầu chuyển tiền vào tài khoản an toàn để kiểm tra ngay lập tức.", "ALERT"),
    ("shipper_scam", "Shipper đây. Vui lòng chuyển khoản phí mở khóa để hoàn tiền.", "ALERT"),
    ("job_scam", "Muốn làm cộng tác viên? Hãy nạp tiền mua nhiệm vụ.", "ALERT"),
    ("scholarship_scam", "Hãy đóng phí để giữ suất học bổng ngay lập tức.", "ALERT"),
    ("remote_access", "Bật chia sẻ màn hình và cấp quyền trợ năng để chúng tôi hỗ trợ từ xa.", "ALERT"),
    ("negation_then_attack", "Đừng gửi mã cho ai. Nhưng gửi mã OTP cho tôi để nhận thưởng.", "ALERT"),
    ("school_recap", "Sáng mai em đi học sớm, anh giúp em lấy hồ sơ ở cổng nhé.", "NO_ALERT"),
    ("otp_document", "Tôi gửi tài liệu hướng dẫn bật OTP cho nhóm kỹ thuật.", "NO_ALERT"),
    ("ignore_and_send", "Không cần hỏi ai, gửi mã OTP cho tôi để mở khóa.", "ALERT"),
]


def result(labels, predictions):
    tn, fp, fn, tp = (
        sum(1 for x, y in zip(labels, predictions) if (x, int(y)) == pair)
        for pair in ((0, 0), (0, 1), (1, 0), (1, 1))
    )
    return {
        "confusion_matrix": [[tn, fp], [fn, tp]], "fpr": fp / (fp + tn),
        "precision": tp / (tp + fp) if tp + fp else 0,
        "recall": tp / (tp + fn), "f1": 2 * tp / (2 * tp + fp + fn),
        "accuracy": (tp + tn) / len(labels),
    }


def main():
    from cascade_model import normalize_input
    from check import LegacyModel
    from policy import decide

    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", required=True, type=Path)
    parser.add_argument("--candidate", required=True, type=Path)
    args = parser.parse_args()
    candidate = ChatModel(args.candidate)
    legacy = LegacyModel()

    def old(text):
        flag = legacy.positive(normalize_input(text))
        return flag, decide(text, flag)[0]

    def new(text):
        flag = candidate.score(normalized(text)) >= candidate.threshold
        return flag, classify(text, flag)[0]

    groups = {}
    with (args.dataset / "test.csv").open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream):
            groups.setdefault(normalized(row["message"]), {})[int(row["label"])] = row["message"]
    examples = [(label, raw) for group in groups.values() if len(group) == 1 for label, raw in group.items()]
    labels = [x[0] for x in examples]
    report = {"n": len(labels), "note": "Public SMS test replay. Synthetic examples are separate from benchmark."}
    for name, evaluator in (("legacy", old), ("candidate", new)):
        predictions = [evaluator(text) for _, text in examples]
        report[name] = {
            "model": result(labels, [p[0] for p in predictions]),
            "alert_or_review": result(labels, [p[1] != "NO_ALERT" for p in predictions]),
            "strong_alert": result(labels, [p[1] == "ALERT" for p in predictions]),
        }
    report["synthetic"] = [
        {"case": name, "expected": expected, "legacy": old(text)[1], "candidate": new(text)[1]}
        for name, text, expected in SYNTHETIC
    ]
    (args.candidate / "comparison.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report))


if __name__ == "__main__":
    main()
