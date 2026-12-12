# AntiScamUTH Zalo LocalAI V2 — báo cáo thực nghiệm

## Phạm vi
Các mô hình được huấn luyện thực sự trên CPU; không gọi Gemini. Không đánh giá bot Zalo thật, không train PhoBERT, không thay model V1. Không kết luận an toàn từ điểm thấp.
## PhishVN v3.1.1
- 53.116 dòng gốc; 34.119 bronze, 86 trùng theo tác giả trong tập lõi URL, 4 dòng social được loại; còn 18.907.
- Fit 10.408, development 2.603, validation chính thức 1.585, test chính thức 4.311. SHA-256 kiểm chứng các split và bảng duplicate; không có domain group crossing theo PSL đi kèm. Kiểm toán cấu trúc trên các split trước huấn luyện. Không sử dụng điểm test để chọn model.
- Chỉ dùng URL string; không dùng HTTPS, nguồn, tier, label, timestamp, rank, status hoặc scenario làm feature.
- Chọn char TF-IDF LR trên development; các ứng viên khác là lexical LR, HistGB và trung bình 3 điểm. Chọn ngưỡng cao 0,50 và ngưỡng review 0,31 trước khi đo official val/test.

| Tập | Accuracy | Precision | Recall | F1 | FPR | PR-AUC | TP/FP/FN/TN |
|---|---:|---:|---:|---:|---:|---:|---|
| Development, high | 93.78% | 76.56% | 87.04% | 81.46% | 4.97% | 91.12% | 356/109/53/2085 |
| Official validation, high | 91.48% | 12.24% | 75.00% | 21.05% | 8.26% | 23.48% | 18/129/6/1432 |
| Official test, high | 92.11% | 70.62% | 51.44% | 59.52% | 2.72% | 66.47% | 250/104/236/3721 |
| Official test, review+high | 91.05% | 58.14% | 73.46% | 64.91% | 6.72% | 66.47% | 357/257/129/3568 |

Recall test cao chỉ 51,44%, ở mức review+high 73,46%; không đạt 95%. 3.467 mẫu âm tính của test thiếu ngày sự kiện. Không gọi đây là đánh giá theo thời gian hoàn toàn, không tuyên bố mô hình URL đủ cho production. Bootstrap theo domain (500 lần) cho recall high 46,89–56,21% (95% CI).

## Text
| Nguồn | Fit | Dev | Known val | CNN epoch chọn |
|---|---:|---:|---:|---:|
| sms | 1354 | 339 | 447 | 10 |
| scenario | 1153 | 391 | 219 | 3 |

| Tập | Model | Accuracy | Macro-F1 |
|---|---|---:|---:|
| sms / development | lr | 96.17% | 95.29% |
| sms / development | cnn | 96.76% | 95.97% |
| sms / development | mean | 96.46% | 95.61% |
| sms / known_validation | lr | 95.75% | 94.49% |
| sms / known_validation | cnn | 94.18% | 92.16% |
| sms / known_validation | mean | 96.20% | 94.98% |
| scenario / development | lr | 97.70% | 97.56% |
| scenario / development | cnn | 98.47% | 98.48% |
| scenario / development | mean | 98.47% | 98.48% |
| scenario / known_validation | lr | 97.26% | 97.47% |
| scenario / known_validation | cnn | 97.26% | 96.72% |
| scenario / known_validation | mean | 97.72% | 97.41% |
| scenario / official_test | lr | 99.55% | 99.46% |
| scenario / official_test | cnn | 100.00% | 100.00% |
| scenario / official_test | mean | 100.00% | 100.00% |

SMS loại 392 dòng trùng chuẩn hóa trong train đã lọc; VNPhish loại 5 nhóm train gần trùng với known validation trước fit. Chọn LR C và checkpoint CNN trên grouped development. SMS test V1 không đọc. Known validation đã được sử dụng trước đây, không phải test độc lập. VNPhish official test 220 mẫu mô phỏng, macro-F1 CNN 100%; hậu kiểm phát hiện 1 cặp gần trùng fit/test, 1 cặp known validation/test. Loại 2 nhóm (40 mẫu) khỏi phân tích độ nhạy; 180 mẫu còn lại CNN 100%. Không coi 100% này là bằng chứng tổng quát hóa thực tế, nguồn mô phỏng và generator bias vẫn còn. Fit–dev gap và learning curves được lưu, không khẳng định đã loại bỏ overfit.

## Tăng cường tiếng Việt không dấu — thí nghiệm sau baseline
| Nguồn | Baseline LR known val không dấu | LR bổ sung known val không dấu | LR bổ sung known val nguyên bản |
|---|---:|---:|---:|
| sms | 86.39% | 95.37% | 95.95% |
| scenario | 64.74% | 97.81% | 97.81% |

Chỉ tăng cường fit; chọn dùng tín hiệu bổ sung trên dev, không mở official test cho model bổ sung. Không đánh đồng kết quả này với baseline test. Dùng cho review, không cho tự động gửi.

## Kiểm thử và tốc độ
18/18 unit/integration fixtures PASS (HTTP localhost thật, không Zalo). Unicode NFD/khoảng trắng: dự đoán baseline trên known validation giữ nguyên; không dấu làm suy giảm trước augmentation. Benchmark 100 lần trên 5 fixture: mean 1.424 ms, p95 2.005 ms, CPU warm, không mạng/API/Zalo. Không coi fixture test là đánh giá accuracy.

## Giới hạn bắt buộc khi vấn đáp
- Không có dữ liệu Zalo thực tế được gán nhãn kép; SMS nhãn gộp; VNPhish mô phỏng.
- URL score không phải xác suất lừa đảo được hiệu chuẩn; không thăm website, không check redirect hoặc reputation trực tiếp; không phân loại tệp malware.
- Hậu kiểm near-duplicate VNPhish có phát hiện; chưa chứng minh toàn bộ corpus tuyệt đối không leakage. URL group disjoint không đảm bảo campaign disjoint.
- Kiểm thử chống biến đổi định dạng không phải chứng minh chống bypass tuyệt đối. Quy tắc ngôn ngữ và phát hiện link chưa bao phủ hết; CNN cắt ở 384 ký tự; trường hợp dài có cờ review.
- Không tự động trả lời/từ chối thay chủ tài khoản; API chỉ đề xuất. Chưa thử Windows hoặc Zalo live, chưa train PhoBERT, chưa có prospective holdout.
- Lần train CNN đầu gặp lỗi weights-only do kiểu numpy scalar trong metadata; đã sửa sang Python str, chạy lại và kiểm chứng nạp an toàn, không dùng weights_only=False.
