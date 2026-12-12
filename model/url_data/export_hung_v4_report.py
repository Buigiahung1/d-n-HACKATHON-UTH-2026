"""Export the completed pairwise evaluation to a Vietnamese report and Excel workbook."""

import csv
from pathlib import Path

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill

from compare_hung_v4 import OUT
from url_v3_data import read_json

NAMES = {"phishvn_core_test": "PhishVN core", "phiusiil_test": "PhiUSIIL",
         "phishvn_bronze_test": "PhishVN bronze", "phishtank_recent_positive_test": "PhishTank",
         "ebbu": "EBBU2017", "phresh": "PhreshPhish", "hung_test": "Test gốc của Hưng đã lọc"}


def percent(value):
    return "—" if value is None else f"{100 * value:.2f}%".replace(".", ",")


def main():
    data = read_json(OUT / "comparison.json")
    lines = ["# So sánh mô hình URL của Hưng và Kim V4", "",
        "Hai model được chạy lại ngoại tuyến ở ngưỡng đã khóa. Bản Hưng chọn Random Forest "
        "ngưỡng 0,755. Kim V4 dùng hai Logistic Regression với n-gram và đặc trưng cấu trúc, "
        "ngưỡng riêng cho tên miền và URL có đường dẫn. Chỉ số trong báo cáo dùng nhãn dương của từng bộ dữ liệu.", "",
        "Đã kiểm tra hash 7 tệp trong manifest Hưng, hash Random Forest, mã đặc trưng và split. "
        "Đã tái lập đúng TP, TN, FP, FN của 1.770 mẫu test gốc. V4 được kiểm tra hash model và split. "
        "Hai bên dùng cùng bản Public Suffix List. Các báo cáo Java/JVM của Hưng đã được đọc để đánh giá "
        "mức sẵn sàng tích hợp. Đợt so sánh này chạy Python.", "",
        "## Kết quả trên cùng URL", "",
        "Mỗi cặp kết quả dùng đúng cùng các dòng và nhãn, đã loại tên miền tham gia train/validation "
        "của một trong hai bên, đồng thời loại đầu vào một trong hai runtime không hỗ trợ. "
        "V4 áp dụng tiền xử lý chuẩn hóa riêng trong pipeline. Dữ liệu benchmark của Kim đã chuẩn hóa "
        "và che một số tham số query từ trước. Bản Hưng nhận cùng biểu diễn đó khi chấm các benchmark này. "
        "Test gốc của Hưng giữ URL đầu vào gốc cho cả hai pipeline. Các tập đã được xem trước phục vụ so sánh hồi quy.", "",
        "| Tập | Số URL chung | Model | Accuracy | Precision | Recall | F1 | Báo nhầm | FP | FN |",
        "|---|---:|---|---:|---:|---:|---:|---:|---:|---:|"]
    workbook = Workbook()
    sheet = workbook.active
    sheet.title = "Cung du lieu"
    fields = ["Tập", "URL", "Model", "Accuracy", "Precision", "Recall", "F1", "FPR", "TP", "FP", "TN", "FN"]
    sheet.append(fields)
    labels = {"hung_rf": "Hưng RF", "kim_v4_review": "Kim V4 cần kiểm tra", "kim_v4_strong": "Kim V4 tín hiệu mạnh"}
    for name, cohort in data["cohorts"].items():
        for model, result in cohort["metrics"].items():
            numbers = [result[k] for k in ("accuracy", "precision", "recall", "f1", "fpr")]
            sheet.append([NAMES[name], result["rows"], labels[model], *numbers,
                          *[result[k] for k in ("tp", "fp", "tn", "fn")]])
            lines.append(f"| {NAMES[name]} | {result['rows']:,} | {labels[model]} | "
                         + " | ".join(percent(x) for x in numbers) + f" | {result['fp']} | {result['fn']} |")
    exclusions = workbook.create_sheet("Loc du lieu")
    exclusions.append(["Tập", "Ban đầu", "Loại miền phát triển", "Runtime không hỗ trợ", "Chung", "Tên miền"])
    for name, cohort in data["cohorts"].items():
        exclusions.append([NAMES[name], cohort["original_rows"], cohort["excluded_dev_domain"],
                           sum(cohort["runtime_abstentions"].values()), cohort["shared_rows"], cohort["domains"]])
    roc = workbook.create_sheet("Cung tran bao nham")
    roc.append(["Tập", "Model", "Recall tại FPR ≤ 1%", "Recall tại FPR ≤ 3%", "Recall tại FPR ≤ 5%"])
    lines.extend(["", "## So khả năng xếp hạng ở cùng trần báo nhầm", "",
                  "Đây là chỉ số đọc từ đường ROC sau đánh giá. Ngưỡng suy luận vẫn giữ theo bản khóa. "
                  "Các số này phục vụ so sánh, chưa xác nhận hiệu quả của một ngưỡng triển khai mới.", "",
                  "| Tập | Model | Recall tại FPR ≤ 1% | Recall tại FPR ≤ 3% | Recall tại FPR ≤ 5% |",
                  "|---|---|---:|---:|---:|"])
    for name, cohort in data["cohorts"].items():
        for model in ("hung_rf", "kim_v4_review"):
            m = cohort["metrics"][model].get("diagnostic_recall_at_fpr")
            if m:
                values = [m[str(x)] for x in (.01, .03, .05)]
                roc.append([NAMES[name], labels[model], *values])
                lines.append("| " + " | ".join([NAMES[name], labels[model], *map(percent, values)]) + " |")
    findings = [
        "Trên PhishVN đã lọc còn 4.283 URL, V4 có recall 63,37% và FPR 2,13%; Hưng có recall 11,11% và FPR 24,47%. V4 phù hợp hơn với phân phối tên miền Việt Nam trong bộ benchmark này.",
        "Trên PhreshPhish đã lọc còn 124.500 URL, V4 có recall 61,88%, F1 74,31% và FPR 5,38%. Hưng lần lượt đạt 41,58%, 56,42% và 6,69%. V4 vừa bắt được nhiều hơn vừa giảm báo nhầm trong phép so này.",
        "Trên EBBU2017 còn 28.899 URL, V4 tăng recall 55,88% lên 68,70%, F1 70,91% lên 80,34%, đồng thời FPR tăng 3,34% lên 4,54%. Ở cùng trần FPR 3%, recall V4 61,27% so với Hưng 54,57%.",
        "Trên 1.432 URL test Hưng còn lại sau lọc giao miền, bản Hưng nhỉnh hơn ở ngưỡng triển khai: accuracy 82,40% so với 81,84%, recall 72,90% so với 72,68%, FPR 1,86% so với 2,97%. Do đó kết quả có phụ thuộc nguồn.",
        "Trên PhishTank còn 4.009 URL, V4 phát hiện 74,96% so với Hưng 44,90%. Tập này chỉ có URL dương.",
        "Khuyến nghị chọn V4 làm ứng viên chất lượng nhận diện để thử tích hợp, dùng hạ tầng và kiểm tra Android sẵn có của Hưng. Cần xuất đặc trưng/vectorizer/trọng số của V4 tương thích Android và kiểm tra đối chiếu trước khi thay model trong app. Các benchmark trên phục vụ hồi quy, cần thêm test Việt Nam mới có đủ hai nhãn."
    ]
    lines.extend(["", "## Nhận định từ kết quả chạy lại", "", *["- " + s for s in findings]])
    conclusions = workbook.create_sheet("Nhan dinh")
    conclusions.append(["Kết quả và đề xuất"])
    for finding in findings:
        conclusions.append([finding])
    for cell in conclusions["A"]:
        cell.alignment = Alignment(wrap_text=True, vertical="top")
    for row in range(2, len(findings) + 2):
        conclusions.row_dimensions[row].height = 105
    lines.extend(["", "## Khác biệt trong huấn luyện và triển khai", "",
        "| Nội dung | Hưng | Kim V4 |", "|---|---|---|",
        "| Train | 7.941 URL Hannousse–Yahiouche, dữ liệu tháng 5/2020 | 82.751 URL từ nhiều nguồn, có 146 ví dụ tên miền Việt Nam bổ sung |",
        "| Validation | 1.701 URL, tách theo miền | 47.102 URL từ nhiều nguồn, tách theo miền |",
        "| Chọn model | 9 cấu hình, 3-fold group CV, F2 validation với FPR ≤ 3% | Kế thừa cấu hình tuyến tính V3, ngưỡng theo dạng URL và nguồn |",
        "| Ngưỡng | 0,755 | Host review 0,572897; full review 0,879869; có thêm mức strong |",
        "| Tích hợp | Có asset Android và các báo cáo đối chiếu Python–Java/JVM | Có model Python và CLI; cần xuất model và đối chiếu Android trước tích hợp |",
        "| Chứng cứ thiết bị | Manifest ghi APK/thiết bị chưa xác minh | Đợt này chấm Python |",
        "", "## Cách hiểu và giới hạn", "",
        "Kết quả test gốc của Hưng (accuracy 85,08%, recall 72,43%) và kết quả PhishVN V4 "
        "(accuracy 93,99%, recall 63,37%) đo trên hai tập khác nhau. Bảng chung phía trên mới là "
        "căn cứ trực tiếp. Tập PhishVN chủ yếu chứa tên miền, nên cần xem kết quả PhreshPhish và "
        "EBBU2017 để đánh giá URL có đường dẫn. Nhãn của các nguồn có độ tin cậy và phạm vi khác nhau.",
        "", "Các dòng của test Hưng bị loại do miền giao với train/validation của Kim được ghi trong Excel. "
        "Một phần test gốc Hưng có thể tương đồng nguồn hoặc mẫu với dữ liệu Kim đã dùng. "
        "Tách miền giảm rò rỉ trực tiếp nhưng chiến dịch dùng nhiều miền có thể còn giao nhau.",
        "", "PhishTank và PhishVN bronze chỉ có mẫu dương. Tỷ lệ phát hiện trên đó chưa đo được "
        "precision hoặc báo nhầm. Các benchmark đã được xem qua nhiều vòng của dự án, nên cần một "
        "tập Việt Nam mới có đủ hai nhãn để quyết định vận hành.",
        "", "Bản Hưng có lợi thế sẵn asset và mã suy luận Android. Lựa chọn model cho tích hợp cần "
        "dựa vào bảng cùng dữ liệu và mức cảnh báo mong muốn. Mức strong của Kim thường giảm báo nhầm "
        "và tăng bỏ sót. Điểm model là tín hiệu hỗ trợ phân tích URL.",
        "", "Tệp comparison.json giữ hash, số dòng loại, báo cáo gốc hai bên và kết quả chạy lại. "
        "comparison.csv xuất số thập phân để phân tích tiếp. Tệp Excel trình bày các tỷ lệ dưới dạng phần trăm."])
    original = workbook.create_sheet("Ket qua goc")
    original.append(["Model", "Tập", "URL", "Accuracy", "Precision", "Recall", "F1", "FPR"])
    hm = data["hung_original_test_reproduced"]
    original.append(["Hưng RF", "Hannousse–Yahiouche test", hm["rows"],
                     *[hm[k] for k in ("accuracy", "precision", "recall", "f1", "fpr")]])
    for name, versions in data["kim_published_evaluation"].items():
        m = versions["v4"]["review"]
        original.append(["Kim V4 review", name, m["rows"],
                         *[m[k] for k in ("accuracy", "precision", "recall", "f1", "fpr")]])
    for ws in workbook:
        ws.freeze_panes = "A2"
        ws.auto_filter.ref = ws.dimensions
        for cell in ws[1]:
            cell.font = Font(color="FFFFFF", bold=True)
            cell.fill = PatternFill("solid", fgColor="17496B")
        for col in ws.columns:
            ws.column_dimensions[col[0].column_letter].width = min(38, max(13, max(len(str(c.value or "")) for c in col) + 2))
        percent_columns = {"Cung du lieu": range(4,9), "Cung tran bao nham": range(3,6), "Ket qua goc": range(4,9)}.get(ws.title, [])
        for row in ws.iter_rows(min_row=2):
            for c in row:
                if c.column in percent_columns:
                    c.number_format = "0.00%"
    conclusions.column_dimensions["A"].width = 110
    workbook.save(OUT / "SO_SANH_HUNG_V4.xlsx")
    (OUT / "SO_SANH_HUNG_V4.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
