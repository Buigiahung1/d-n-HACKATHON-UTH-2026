# Anti-Scam SMS · đánh giá trước test

Seed 42, 5 fold, 256.1 giây đến khi lưu model. Python 3.13.7, {'scikit-learn': '1.7.2', 'numpy': '2.2.3', 'scipy': '1.15.2', 'joblib': '1.5.2'}. Spec 1.1.0. Số cảnh báo khi fit = 0.

| Tập | Dòng | Nhóm | Ham | Spam_or_scam | % nhãn 1 | Trùng dư text | SHA-256 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| train | 2090 | 1429 | 1534 | 556 | 26.6029 | 346 | 9461a23fbc7de1b5392b1456706caabfd3cee652b57dc01293f305ac2b5848b5 |
| validation | 447 | 238 | 328 | 119 | 26.6219 | 112 | 6fb9419875ebbc1f56b571921809ccef2808095ba1e01edb048a2985d994d574 |

Hash khớp manifest. Train và validation có 0 group_id, source_row, text và khóa so trùng chung. Audit đã lưu ghi 0 cặp Jaccard ≥ 0,80 giữa các tập và 10 dòng cách ly. Riêng test dùng thống kê có sẵn trong manifest của split này (444 dòng, 342 nhóm, 325 ham, 119 spam_or_scam, 26,80% nhãn 1, 63 dòng trùng dư).

## Cross-validation trên train

Mỗi fold giữ nguyên nhóm. Pipeline fit từ vựng, IDF và classifier trên phần train của fold. Điểm dưới đây là trung bình các fold với ngưỡng 0,50. SD là độ lệch chuẩn F1 giữa các fold.

| ID | n-gram | min_df | C | Trọng số | F1 fit | P CV | R CV | F1 CV | SD |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 24 | 2–5 | 3 | 10 | balanced | 0.9966 | 0.9315 | 0.9731 | 0.9515 | 0.0114 |
| 18 | 2–5 | 2 | 10 | balanced | 0.9971 | 0.9314 | 0.9712 | 0.9505 | 0.0130 |
| 12 | 3–5 | 3 | 10 | balanced | 0.9966 | 0.9280 | 0.9696 | 0.9479 | 0.0122 |
| 6 | 3–5 | 2 | 10 | balanced | 0.9971 | 0.9248 | 0.9696 | 0.9463 | 0.0125 |
| 11 | 3–5 | 3 | 10 | None | 0.9973 | 0.9557 | 0.9136 | 0.9334 | 0.0200 |
| 5 | 3–5 | 2 | 10 | None | 0.9975 | 0.9526 | 0.9138 | 0.9317 | 0.0200 |
| 17 | 2–5 | 2 | 10 | None | 0.9975 | 0.9529 | 0.8991 | 0.9246 | 0.0251 |
| 23 | 2–5 | 3 | 10 | None | 0.9964 | 0.9528 | 0.8989 | 0.9244 | 0.0272 |
| 22 | 2–5 | 3 | 1 | balanced | 0.9568 | 0.8765 | 0.9731 | 0.9214 | 0.0241 |
| 10 | 3–5 | 3 | 1 | balanced | 0.9577 | 0.8779 | 0.9713 | 0.9213 | 0.0245 |
| 16 | 2–5 | 2 | 1 | balanced | 0.9544 | 0.8737 | 0.9731 | 0.9198 | 0.0236 |
| 4 | 3–5 | 2 | 1 | balanced | 0.9552 | 0.8746 | 0.9694 | 0.9187 | 0.0231 |
| 9 | 3–5 | 3 | 1 | None | 0.9749 | 0.9530 | 0.8095 | 0.8745 | 0.0353 |
| 21 | 2–5 | 3 | 1 | None | 0.9761 | 0.9490 | 0.8110 | 0.8741 | 0.0324 |
| 15 | 2–5 | 2 | 1 | None | 0.9761 | 0.9527 | 0.8072 | 0.8734 | 0.0361 |
| 3 | 3–5 | 2 | 1 | None | 0.9756 | 0.9544 | 0.8023 | 0.8712 | 0.0336 |
| 8 | 3–5 | 3 | 0.1000 | balanced | 0.8735 | 0.7723 | 0.9554 | 0.8526 | 0.0287 |
| 20 | 2–5 | 3 | 0.1000 | balanced | 0.8693 | 0.7706 | 0.9500 | 0.8492 | 0.0299 |
| 2 | 3–5 | 2 | 0.1000 | balanced | 0.8661 | 0.7671 | 0.9518 | 0.8480 | 0.0293 |
| 14 | 2–5 | 2 | 0.1000 | balanced | 0.8609 | 0.7621 | 0.9482 | 0.8434 | 0.0301 |
| 19 | 2–5 | 3 | 0.1000 | None | 0.2627 | 1.0000 | 0.0741 | 0.1371 | 0.0401 |
| 7 | 3–5 | 3 | 0.1000 | None | 0.2427 | 1.0000 | 0.0686 | 0.1278 | 0.0331 |
| 13 | 2–5 | 2 | 0.1000 | None | 0.2302 | 1.0000 | 0.0612 | 0.1149 | 0.0275 |
| 1 | 3–5 | 2 | 0.1000 | None | 0.2001 | 1.0000 | 0.0577 | 0.1088 | 0.0226 |

## Chọn ngưỡng trên validation

Ba cấu hình dẫn đầu theo F1 CV (hòa thì ưu tiên recall rồi ID). Tối đa hóa F2 trên validation để ưu tiên recall. Khi hòa, chọn ít FN, ít FP rồi F1 CV cao hơn.

| ID | Ngưỡng | FP | FN | Precision | Recall | F1 | F2 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 24 | 0.2000 | 24 | 1 | 0.8310 | 0.9916 | 0.9042 | 0.9547 |
| 24 | 0.2500 | 18 | 1 | 0.8676 | 0.9916 | 0.9255 | 0.9641 |
| 24 | 0.3000 | 12 | 2 | 0.9070 | 0.9832 | 0.9435 | 0.9669 |
| 24 | 0.3500 | 11 | 4 | 0.9127 | 0.9664 | 0.9388 | 0.9551 |
| 24 | 0.4000 | 10 | 8 | 0.9174 | 0.9328 | 0.9250 | 0.9296 |
| 24 | 0.4500 | 5 | 8 | 0.9569 | 0.9328 | 0.9447 | 0.9375 |
| 24 | 0.5000 | 5 | 10 | 0.9561 | 0.9160 | 0.9356 | 0.9237 |
| 24 | 0.5500 | 5 | 11 | 0.9558 | 0.9076 | 0.9310 | 0.9168 |
| 24 | 0.6000 | 4 | 11 | 0.9643 | 0.9076 | 0.9351 | 0.9184 |
| 18 | 0.2000 | 27 | 1 | 0.8138 | 0.9916 | 0.8939 | 0.9501 |
| 18 | 0.2500 | 18 | 1 | 0.8676 | 0.9916 | 0.9255 | 0.9641 |
| 18 | 0.3000 | 12 | 2 | 0.9070 | 0.9832 | 0.9435 | 0.9669 |
| 18 | 0.3500 | 11 | 3 | 0.9134 | 0.9748 | 0.9431 | 0.9619 |
| 18 | 0.4000 | 9 | 5 | 0.9268 | 0.9580 | 0.9421 | 0.9516 |
| 18 | 0.4500 | 5 | 9 | 0.9565 | 0.9244 | 0.9402 | 0.9306 |
| 18 | 0.5000 | 5 | 10 | 0.9561 | 0.9160 | 0.9356 | 0.9237 |
| 18 | 0.5500 | 5 | 11 | 0.9558 | 0.9076 | 0.9310 | 0.9168 |
| 18 | 0.6000 | 5 | 12 | 0.9554 | 0.8992 | 0.9264 | 0.9099 |
| 12 | 0.2000 | 28 | 1 | 0.8082 | 0.9916 | 0.8906 | 0.9486 |
| 12 | 0.2500 | 19 | 1 | 0.8613 | 0.9916 | 0.9219 | 0.9625 |
| 12 | 0.3000 | 12 | 1 | 0.9077 | 0.9916 | 0.9478 | 0.9736 |
| 12 | 0.3500 | 11 | 2 | 0.9141 | 0.9832 | 0.9474 | 0.9685 |
| 12 | 0.4000 | 10 | 3 | 0.9206 | 0.9748 | 0.9469 | 0.9635 |
| 12 | 0.4500 | 8 | 5 | 0.9344 | 0.9580 | 0.9461 | 0.9532 |
| 12 | 0.5000 | 5 | 11 | 0.9558 | 0.9076 | 0.9310 | 0.9168 |
| 12 | 0.5500 | 5 | 11 | 0.9558 | 0.9076 | 0.9310 | 0.9168 |
| 12 | 0.6000 | 4 | 11 | 0.9643 | 0.9076 | 0.9351 | 0.9184 |

Khóa ID 12 ở ngưỡng 0.3. Baseline dùng ngưỡng gốc 0,50.

## So sánh tại ngưỡng đã khóa

| Model | Tập | Nhãn 0 | Nhãn 1 | TN | FP | FN | TP | Precision | Recall | F1 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| selected | train | 1534 | 556 | 1519 | 15 | 0 | 556 | 0.9737 | 1.0000 | 0.9867 |
| selected | validation | 328 | 119 | 316 | 12 | 1 | 118 | 0.9077 | 0.9916 | 0.9478 |
| selected | representative | 157 | 81 | 148 | 9 | 1 | 80 | 0.8989 | 0.9877 | 0.9412 |
| selected | oof | 1534 | 556 | 1443 | 91 | 6 | 550 | 0.8580 | 0.9892 | 0.9190 |
| baseline | train | 1534 | 556 | 1486 | 48 | 4 | 552 | 0.9200 | 0.9928 | 0.9550 |
| baseline | validation | 328 | 119 | 323 | 5 | 6 | 113 | 0.9576 | 0.9496 | 0.9536 |
| baseline | representative | 157 | 81 | 152 | 5 | 4 | 77 | 0.9390 | 0.9506 | 0.9448 |

OOF gộp dự đoán của từng fold giữ lại. Ma trận theo hàng nhãn thật 0/1 và cột dự đoán 0/1 là [[TN, FP], [FN, TP]]. Validation đại diện lấy source_row nhỏ nhất của từng group_id (238 mẫu).

## Sai số và giới hạn

| Sai số | Dòng validation gốc | Chủ đề đã che | P(nhãn 1) |
| --- | --- | --- | --- |
| FP | 204 | đã ẩn nội dung | 0.3150 |
| FP | 277 | ngân hàng | 0.8620 |
| FP | 742 | đã ẩn nội dung | 0.7942 |
| FP | 800 | đã ẩn nội dung | 0.6207 |
| FP | 1626 | tin có mã | 0.8058 |
| FP | 1630 | đã ẩn nội dung | 0.4613 |
| FP | 1631 | đã ẩn nội dung | 0.4613 |
| FP | 1632 | đã ẩn nội dung | 0.4613 |
| FP | 1686 | tin có mã | 0.4042 |
| FP | 1689 | đã ẩn nội dung | 0.3588 |
| FP | 1710 | đã ẩn nội dung | 0.4100 |
| FP | 2181 | đã ẩn nội dung | 0.5747 |
| FN | 2228 | khảo sát | 0.1108 |

F1 train trừ OOF tại cùng ngưỡng bằng 0.0677. Chênh lệch dương cho thấy điểm fit lạc quan khi gặp nhóm mới. Các cấu hình có cả F1 fit và CV thấp hơn gợi ý regularization quá mạnh ở ngưỡng khảo sát. Việc thử 27 cặp cấu hình/ngưỡng và dùng lại validation của baseline có thể làm điểm validation lạc quan. Tin cùng kịch bản được diễn đạt lại có thể nằm khác nhóm, còn nhóm lớn tạo trọng số lớn khi tính theo dòng. Nhãn 1 gộp tin rác với tin có dấu hiệu lừa đảo.

## Tái tạo và bàn giao

Chạy `python -B model/train_group_cv.py` từ gốc repo. Kim chạy `python -B model/evaluate_test.py` sau khi chốt. results.json lưu hash, cấu hình, ngưỡng, phiên bản và số liệu từng fold. Android cần port preprocess_message 1.1.0, lowercase, xử lý whitespace và character n-gram theo Unicode, từ vựng/IDF đã fit, sublinear TF, chuẩn L2, hệ số và intercept, sigmoid và phép so sánh ≥ ngưỡng. Kiểm thử parity text, vector, xác suất và nhãn với Python rồi đo dung lượng, RAM và độ trễ trên thiết bị.
