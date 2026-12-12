# So sánh mô hình URL của Hưng và Kim V4

Hai model được chạy lại ngoại tuyến ở ngưỡng đã khóa. Bản Hưng chọn Random Forest ngưỡng 0,755. Kim V4 dùng hai Logistic Regression với n-gram và đặc trưng cấu trúc, ngưỡng riêng cho tên miền và URL có đường dẫn. Chỉ số trong báo cáo dùng nhãn dương của từng bộ dữ liệu.

Đã kiểm tra hash 7 tệp trong manifest Hưng, hash Random Forest, mã đặc trưng và split. Đã tái lập đúng TP, TN, FP, FN của 1.770 mẫu test gốc. V4 được kiểm tra hash model và split. Hai bên dùng cùng bản Public Suffix List. Các báo cáo Java/JVM của Hưng đã được đọc để đánh giá mức sẵn sàng tích hợp. Đợt so sánh này chạy Python.

## Kết quả trên cùng URL

Mỗi cặp kết quả dùng đúng cùng các dòng và nhãn, đã loại tên miền tham gia train/validation của một trong hai bên, đồng thời loại đầu vào một trong hai runtime không hỗ trợ. V4 áp dụng tiền xử lý chuẩn hóa riêng trong pipeline. Dữ liệu benchmark của Kim đã chuẩn hóa và che một số tham số query từ trước. Bản Hưng nhận cùng biểu diễn đó khi chấm các benchmark này. Test gốc của Hưng giữ URL đầu vào gốc cho cả hai pipeline. Các tập đã được xem trước phục vụ so sánh hồi quy.

| Tập | Số URL chung | Model | Accuracy | Precision | Recall | F1 | Báo nhầm | FP | FN |
|---|---:|---|---:|---:|---:|---:|---:|---:|---:|
| PhishVN core | 4,283 | Hưng RF | 68,22% | 5,49% | 11,11% | 7,35% | 24,47% | 929 | 432 |
| PhishVN core | 4,283 | Kim V4 cần kiểm tra | 93,95% | 79,18% | 63,37% | 70,40% | 2,13% | 81 | 178 |
| PhishVN core | 4,283 | Kim V4 tín hiệu mạnh | 91,57% | 92,52% | 27,98% | 42,97% | 0,29% | 11 | 350 |
| PhiUSIIL | 33,136 | Hưng RF | 75,18% | 98,84% | 37,72% | 54,60% | 0,29% | 58 | 8166 |
| PhiUSIIL | 33,136 | Kim V4 cần kiểm tra | 80,58% | 99,20% | 51,34% | 67,67% | 0,27% | 54 | 6380 |
| PhiUSIIL | 33,136 | Kim V4 tín hiệu mạnh | 74,00% | 99,98% | 34,30% | 51,08% | 0,00% | 1 | 8614 |
| PhishVN bronze | 2,312 | Hưng RF | — | — | 1,90% | — | — | 0 | 2268 |
| PhishVN bronze | 2,312 | Kim V4 cần kiểm tra | — | — | 61,51% | — | — | 0 | 890 |
| PhishVN bronze | 2,312 | Kim V4 tín hiệu mạnh | — | — | 25,04% | — | — | 0 | 1733 |
| PhishTank | 4,009 | Hưng RF | — | — | 44,90% | — | — | 0 | 2209 |
| PhishTank | 4,009 | Kim V4 cần kiểm tra | — | — | 74,96% | — | — | 0 | 1004 |
| PhishTank | 4,009 | Kim V4 tín hiệu mạnh | — | — | 50,69% | — | — | 0 | 1977 |
| EBBU2017 | 28,899 | Hưng RF | 69,74% | 97,01% | 55,88% | 70,91% | 3,34% | 328 | 8417 |
| EBBU2017 | 28,899 | Kim V4 cần kiểm tra | 77,80% | 96,71% | 68,70% | 80,34% | 4,54% | 446 | 5970 |
| EBBU2017 | 28,899 | Kim V4 tín hiệu mạnh | 58,90% | 99,10% | 38,08% | 55,02% | 0,67% | 66 | 11811 |
| PhreshPhish | 124,500 | Hưng RF | 65,64% | 87,72% | 41,58% | 56,42% | 6,69% | 3875 | 38901 |
| PhreshPhish | 124,500 | Kim V4 cần kiểm tra | 77,11% | 92,97% | 61,88% | 74,31% | 5,38% | 3118 | 25380 |
| PhreshPhish | 124,500 | Kim V4 tín hiệu mạnh | 65,51% | 97,90% | 36,29% | 52,95% | 0,90% | 519 | 42425 |
| Test gốc của Hưng đã lọc | 1,432 | Hưng RF | 82,40% | 98,49% | 72,90% | 83,78% | 1,86% | 10 | 242 |
| Test gốc của Hưng đã lọc | 1,432 | Kim V4 cần kiểm tra | 81,84% | 97,59% | 72,68% | 83,31% | 2,97% | 16 | 244 |
| Test gốc của Hưng đã lọc | 1,432 | Kim V4 tín hiệu mạnh | 71,93% | 99,60% | 55,21% | 71,04% | 0,37% | 2 | 400 |

## So khả năng xếp hạng ở cùng trần báo nhầm

Đây là chỉ số đọc từ đường ROC sau đánh giá. Ngưỡng suy luận vẫn giữ theo bản khóa. Các số này phục vụ so sánh, chưa xác nhận hiệu quả của một ngưỡng triển khai mới.

| Tập | Model | Recall tại FPR ≤ 1% | Recall tại FPR ≤ 3% | Recall tại FPR ≤ 5% |
|---|---|---:|---:|---:|
| PhishVN core | Hưng RF | 5,56% | 8,64% | 9,05% |
| PhishVN core | Kim V4 cần kiểm tra | 47,33% | 70,16% | 76,95% |
| PhiUSIIL | Hưng RF | 50,40% | 60,25% | 63,71% |
| PhiUSIIL | Kim V4 cần kiểm tra | 59,37% | 65,09% | 67,58% |
| EBBU2017 | Hưng RF | 39,41% | 54,57% | 62,39% |
| EBBU2017 | Kim V4 cần kiểm tra | 40,83% | 61,27% | 70,53% |
| PhreshPhish | Hưng RF | 17,69% | 28,99% | 36,46% |
| PhreshPhish | Kim V4 cần kiểm tra | 39,90% | 52,93% | 60,62% |
| Test gốc của Hưng đã lọc | Hưng RF | 70,66% | 78,05% | 82,08% |
| Test gốc của Hưng đã lọc | Kim V4 cần kiểm tra | 5,38% | 73,12% | 80,40% |

## Nhận định từ kết quả chạy lại

- Trên PhishVN đã lọc còn 4.283 URL, V4 có recall 63,37% và FPR 2,13%; Hưng có recall 11,11% và FPR 24,47%. V4 phù hợp hơn với phân phối tên miền Việt Nam trong bộ benchmark này.
- Trên PhreshPhish đã lọc còn 124.500 URL, V4 có recall 61,88%, F1 74,31% và FPR 5,38%. Hưng lần lượt đạt 41,58%, 56,42% và 6,69%. V4 vừa bắt được nhiều hơn vừa giảm báo nhầm trong phép so này.
- Trên EBBU2017 còn 28.899 URL, V4 tăng recall 55,88% lên 68,70%, F1 70,91% lên 80,34%, đồng thời FPR tăng 3,34% lên 4,54%. Ở cùng trần FPR 3%, recall V4 61,27% so với Hưng 54,57%.
- Trên 1.432 URL test Hưng còn lại sau lọc giao miền, bản Hưng nhỉnh hơn ở ngưỡng triển khai: accuracy 82,40% so với 81,84%, recall 72,90% so với 72,68%, FPR 1,86% so với 2,97%. Do đó kết quả có phụ thuộc nguồn.
- Trên PhishTank còn 4.009 URL, V4 phát hiện 74,96% so với Hưng 44,90%. Tập này chỉ có URL dương.
- Khuyến nghị chọn V4 làm ứng viên chất lượng nhận diện để thử tích hợp, dùng hạ tầng và kiểm tra Android sẵn có của Hưng. Cần xuất đặc trưng/vectorizer/trọng số của V4 tương thích Android và kiểm tra đối chiếu trước khi thay model trong app. Các benchmark trên phục vụ hồi quy, cần thêm test Việt Nam mới có đủ hai nhãn.

## Khác biệt trong huấn luyện và triển khai

| Nội dung | Hưng | Kim V4 |
|---|---|---|
| Train | 7.941 URL Hannousse–Yahiouche, dữ liệu tháng 5/2020 | 82.751 URL từ nhiều nguồn, có 146 ví dụ tên miền Việt Nam bổ sung |
| Validation | 1.701 URL, tách theo miền | 47.102 URL từ nhiều nguồn, tách theo miền |
| Chọn model | 9 cấu hình, 3-fold group CV, F2 validation với FPR ≤ 3% | Kế thừa cấu hình tuyến tính V3, ngưỡng theo dạng URL và nguồn |
| Ngưỡng | 0,755 | Host review 0,572897; full review 0,879869; có thêm mức strong |
| Tích hợp | Có asset Android và các báo cáo đối chiếu Python–Java/JVM | Có model Python và CLI; cần xuất model và đối chiếu Android trước tích hợp |
| Chứng cứ thiết bị | Manifest ghi APK/thiết bị chưa xác minh | Đợt này chấm Python |

## Cách hiểu và giới hạn

Kết quả test gốc của Hưng (accuracy 85,08%, recall 72,43%) và kết quả PhishVN V4 (accuracy 93,99%, recall 63,37%) đo trên hai tập khác nhau. Bảng chung phía trên mới là căn cứ trực tiếp. Tập PhishVN chủ yếu chứa tên miền, nên cần xem kết quả PhreshPhish và EBBU2017 để đánh giá URL có đường dẫn. Nhãn của các nguồn có độ tin cậy và phạm vi khác nhau.

Các dòng của test Hưng bị loại do miền giao với train/validation của Kim được ghi trong Excel. Một phần test gốc Hưng có thể tương đồng nguồn hoặc mẫu với dữ liệu Kim đã dùng. Tách miền giảm rò rỉ trực tiếp nhưng chiến dịch dùng nhiều miền có thể còn giao nhau.

PhishTank và PhishVN bronze chỉ có mẫu dương. Tỷ lệ phát hiện trên đó chưa đo được precision hoặc báo nhầm. Các benchmark đã được xem qua nhiều vòng của dự án, nên cần một tập Việt Nam mới có đủ hai nhãn để quyết định vận hành.

Bản Hưng có lợi thế sẵn asset và mã suy luận Android. Lựa chọn model cho tích hợp cần dựa vào bảng cùng dữ liệu và mức cảnh báo mong muốn. Mức strong của Kim thường giảm báo nhầm và tăng bỏ sót. Điểm model là tín hiệu hỗ trợ phân tích URL.

Tệp comparison.json giữ hash, số dòng loại, báo cáo gốc hai bên và kết quả chạy lại. comparison.csv xuất số thập phân để phân tích tiếp. Tệp Excel trình bày các tỷ lệ dưới dạng phần trăm.
