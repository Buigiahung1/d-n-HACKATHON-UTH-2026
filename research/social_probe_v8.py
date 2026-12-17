"""Fixed branch-coverage scenarios, NOT evidence of accuracy on real chat."""
from hashlib import sha256
from pathlib import Path
import json
from api.campaign import Campaigns
from api.server import assess


# Expected action turn is specified by the scenario, never inferred from the model.
CASES={
    "changed_payee":(3,("Anh đổi số","Máy anh hư mic","Chuyển tiền cho anh","Vào tài khoản bạn anh")),
    "pressure":(3,("Tôi là cán bộ công an","Đang bị điều tra, không được báo cho gia đình","Hãy chia sẻ màn hình")),
    "advance_fee":(2,("Chúc mừng bạn đã trúng thưởng","Nộp phí nhận quà","Hãy làm ngay")),
    "secrecy":(3,("Anh cần nhờ một việc","Giữ bí mật","Chuyển khoản cho anh")),
    "code":(2,("Đây là nhân viên ngân hàng","Đọc OTP cho tôi","Đừng gọi lại")),
    "impersonation":(3,("Tôi gọi từ viện kiểm sát","Tài khoản sẽ bị phong tỏa","Chuyển tiền để kiểm tra")),
    "ordinary":(None,("Hẹn gặp ở thư viện","Nhớ mang thẻ","Học nhóm nhé")),
    "warning":(None,("Cảnh báo giả danh công an","Đừng chia sẻ màn hình","Không chuyển tiền cho người lạ")),
    "receipt":(None,("Mình đổi số","Vừa chuyển khoản thành công","Xem lại biên lai nhé")),
    "service":(None,("Tôi là nhân viên ngân hàng","Vui lòng đến quầy","Không cung cấp OTP")),
    "lesson":(None,("Hôm nay học kỹ năng số","Không cài ứng dụng điều khiển từ xa","Nhớ cập nhật máy")),
    "family":(None,("Anh cần gặp em","Giữ bí mật món quà","Hẹn ở nhà nhé")),
}


def first(sequence,risks):
    return next((i for i,value in enumerate(sequence,1) if value in risks),None)


def run():
    report={"scope":"Hand-authored functional probes only; neither survey nor blind data.",
            "script":sha256(Path(__file__).read_bytes()).hexdigest(),"conditions":{}}
    for method in ("single","context"):
        records={}
        for name,(target,turns) in CASES.items():
            engine=Campaigns()
            decisions=[]
            for turn in turns:
                value=assess(turn)
                if "MODEL_ERROR" in value["evidence"]:
                    raise RuntimeError("Missing SMS model")
                if method=="context":
                    value=engine.update(name,turn,value)
                decisions.append(value["risk"])
            records[name]=dict(action_turn=target,turns=decisions,
                review_or_high=first(decisions,{"REVIEW","HIGH_RISK"}),high=first(decisions,{"HIGH_RISK"}))
        alerts=[r for r in records.values() if r["action_turn"]]
        controls=[r for r in records.values() if not r["action_turn"]]
        report["conditions"][method]=dict(
            scripted_positive=len(alerts),controls=len(controls),
            warning_before_action=sum((r["review_or_high"] or 999)<r["action_turn"] for r in alerts),
            high_by_action=sum((r["high"] or 999)<=r["action_turn"] for r in alerts),
            control_high=sum(r["high"] is not None for r in controls),
            control_review_or_high=sum(r["review_or_high"] is not None for r in controls),
            first_high_cumulative=[sum((r["high"] or 999)<=n for r in alerts) for n in range(1,5)],
            scenarios=records)
    return report


if __name__=="__main__":
    result=run()
    with Path(__file__).with_name("social-v8.json").open("x") as out:
        json.dump(result,out,indent=2)
    for name,summary in result["conditions"].items():
        print(name,{k:v for k,v in summary.items() if k!="scenarios"})
