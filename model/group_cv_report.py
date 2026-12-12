def table(headers, rows):
    def line(values):
        return "| " + " | ".join(f"{v:.4f}" if isinstance(v,float) else str(v) for v in values) + " |"
    return "\n".join([line(headers), line(["---"]*len(headers)), *(line(row) for row in rows)])


def render(d):
    s = d["statistics"]
    sections = ["# Anti-Scam SMS · đánh giá trước test",
        f"Seed {d['seed']}, {d['folds']} fold, {d['seconds']:.1f} giây đến khi lưu model. "
        f"Python {d['python']}, {d['versions']}. Spec {d['preprocessing']}. "
        f"Số cảnh báo khi fit = {len(d['warnings'])}.",
        table(["Tập","Dòng","Nhóm","Ham","Spam_or_scam","% nhãn 1","Trùng dư text","SHA-256"],
              [(name,r["rows"],r["groups"],r["rows"]-r["n1"],r["n1"],100*r["n1"]/r["rows"],r["duplicates"],r["sha256"]) for name,r in s.items()]),
        "Hash khớp manifest. Train và validation có 0 group_id, source_row, text và khóa so trùng chung. "
        "Audit đã lưu ghi 0 cặp Jaccard ≥ 0,80 giữa các tập và 10 dòng cách ly. "
        "Riêng test dùng thống kê có sẵn trong manifest của split này (444 dòng, 342 nhóm, 325 ham, 119 spam_or_scam, 26,80% nhãn 1, 63 dòng trùng dư).",
        "## Cross-validation trên train",
        "Mỗi fold giữ nguyên nhóm. Pipeline fit từ vựng, IDF và classifier trên phần train của fold. "
        "Điểm dưới đây là trung bình các fold với ngưỡng 0,50. SD là độ lệch chuẩn F1 giữa các fold.",
        table(["ID","n-gram","min_df","C","Trọng số","F1 fit","P CV","R CV","F1 CV","SD"],
              [(r["id"],f"{r['config']['min_n']}–5",r["config"]["min_df"],r["config"]["C"],r["config"]["class_weight"],
                r["fit_f1"],r["cv"]["precision"],r["cv"]["recall"],r["cv"]["f1"],r["std"]) for r in d["grid"]]),
        "## Chọn ngưỡng trên validation",
        "Ba cấu hình dẫn đầu theo F1 CV (hòa thì ưu tiên recall rồi ID). "
        "Tối đa hóa F2 trên validation để ưu tiên recall. Khi hòa, chọn ít FN, ít FP rồi F1 CV cao hơn.",
        table(["ID","Ngưỡng","FP","FN","Precision","Recall","F1","F2"],
              [[r[k] for k in ("id","threshold","fp","fn","precision","recall","f1","f2")] for r in d["validation_thresholds"]]),
        f"Khóa ID {d['selected_id']} ở ngưỡng {d['threshold']}. Baseline dùng ngưỡng gốc 0,50.",
        "## So sánh tại ngưỡng đã khóa",
        table(["Model","Tập","Nhãn 0","Nhãn 1","TN","FP","FN","TP","Precision","Recall","F1"],
              [(name,split,*(m[k] for k in ("n0","n1","tn","fp","fn","tp","precision","recall","f1")))
               for name,parts in d["metrics"].items() for split,m in parts.items()]),
        "OOF gộp dự đoán của từng fold giữ lại. Ma trận theo hàng nhãn thật 0/1 và cột dự đoán 0/1 là [[TN, FP], [FN, TP]]. "
        "Validation đại diện lấy source_row nhỏ nhất của từng group_id (238 mẫu).",
        "## Sai số và giới hạn",
        table(["Sai số","Dòng validation gốc","Chủ đề đã che","P(nhãn 1)"],
              [(r["kind"],r["row"],r["theme"],r["probability"]) for r in d["errors"]])]
    m=d["metrics"]["selected"]
    sections.extend([f"F1 train trừ OOF tại cùng ngưỡng bằng {m['train']['f1']-m['oof']['f1']:.4f}. "
        "Chênh lệch dương cho thấy điểm fit lạc quan khi gặp nhóm mới. Các cấu hình có cả F1 fit và CV thấp hơn gợi ý regularization quá mạnh ở ngưỡng khảo sát. "
        "Việc thử 27 cặp cấu hình/ngưỡng và dùng lại validation của baseline có thể làm điểm validation lạc quan. "
        "Tin cùng kịch bản được diễn đạt lại có thể nằm khác nhóm, còn nhóm lớn tạo trọng số lớn khi tính theo dòng. "
        "Nhãn 1 gộp tin rác với tin có dấu hiệu lừa đảo.",
        "## Tái tạo và bàn giao",
        "Chạy `python -B model/train_group_cv.py` từ gốc repo. Kim chạy `python -B model/evaluate_test.py` sau khi chốt. "
        "results.json lưu hash, cấu hình, ngưỡng, phiên bản và số liệu từng fold. "
        "Android cần port preprocess_message 1.1.0, lowercase, xử lý whitespace và character n-gram theo Unicode, "
        "từ vựng/IDF đã fit, sublinear TF, chuẩn L2, hệ số và intercept, sigmoid và phép so sánh ≥ ngưỡng. "
        "Kiểm thử parity text, vector, xác suất và nhãn với Python rồi đo dung lượng, RAM và độ trễ trên thiết bị."])
    return "\n\n".join(sections)+"\n"
