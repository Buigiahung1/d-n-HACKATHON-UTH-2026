# Kiểm định mô hình URL V3 của AntiScam UTH

## Dữ liệu và cách so sánh

Mục tiêu là giảm báo nhầm trên URL hợp lệ có đường dẫn và giữ khả năng tìm phishing khi gặp tên miền mới. Mốc so sánh là biến thể V2 phân theo dạng URL (`--shape`), có hai mức cảnh báo. Tất cả phép đo dùng chuỗi URL ngoại tuyến.

1. Giữ train, validation và các tập hồi quy đã khóa của V2. Kiểm tra SHA-256 của 15 tệp nguồn đã xử lý, các split V2 và bản danh sách hậu tố tên miền. Thêm PhishFusion và PhishStorm vào nguồn phát triển. Giữ riêng EBBU2017 để kiểm định. Cả ba tệp dùng nhãn 1 cho phishing và 0 cho URL hợp lệ. Phiên bản nguồn là commit `d9491b06bee3713bcb7f3f8185bd65ba4141cf90`. [Mô tả và xuất xứ dữ liệu](https://github.com/aI-area/PhishDetecting/blob/d9491b06bee3713bcb7f3f8185bd65ba4141cf90/dataset/README.md)
2. Chuẩn hóa URL theo quy trình V2. Trong hai nguồn huấn luyện mới, loại 4.040 dòng không phân tích được, 1.323 dòng trùng khóa URL và 66.366 dòng có tên miền đã xuất hiện trong các tập cũ. Có 0 dòng xung đột nhãn theo khóa URL trong hai nguồn mới. Áp dụng cùng giới hạn train của V2 cho mỗi nguồn, tối đa 16 URL mỗi cặp tên miền/lớp và 12.500 URL mỗi lớp. Train có 82.605 dòng và validation có 47.102 dòng. Train có 23.353 mẫu hợp lệ và 29.660 mẫu phishing dạng đường dẫn/truy vấn.
3. EBBU2017 có 73.575 dòng nguồn. Loại 42 dòng không hợp lệ, 22.145 dòng trùng và 19.122 dòng có tên miền đã xuất hiện trong các nguồn khác. Còn 32.266 URL thuộc 17.115 tên miền đăng ký, gồm 12.058 hợp lệ và 20.208 phishing. Đây là tập kiểm tra ngoài mới với dự án. PhreshPhish và các tập đã dùng để phân tích V2 là kiểm tra hồi quy. PhreshPhish giữ nguyên toàn bộ 129.059 dòng.
4. Huấn luyện riêng cho hai dạng URL, cân trọng số theo nguồn và lớp trong mỗi dạng. Nguồn cần tối thiểu 50 mẫu mỗi lớp ở dạng tương ứng để fit. Mô hình host dùng 28.640 dòng, mô hình đường dẫn/truy vấn dùng 53.001 dòng. Trong từng dạng, thử Logistic Regression trên n-gram và đặc trưng cấu trúc cùng hai tỷ trọng kết hợp với cây boosting. Validation tách tiếp theo tên miền để hiệu chỉnh ngưỡng và chọn cấu hình. Chọn Logistic Regression đơn thuần ở cả hai dạng. Ngưỡng được khóa trước khi chấm test.

| Dạng | Mức cần kiểm tra | Mức tín hiệu mạnh |
|---|---:|---:|
| Chỉ tên miền | 0,578014 | 0,913283 |
| Có đường dẫn hoặc tham số | 0,879869 | 0,986894 |

Điểm mô hình dùng để xếp hạng rủi ro. Mục tiêu báo nhầm 5% và 1% áp dụng trên phần hiệu chỉnh của từng nguồn có ít nhất 50 mẫu âm. Tỷ lệ quan sát trên nguồn khác có thể vượt mục tiêu. Chỉ số recall tại cùng mức FPR trong `metrics.json` đọc từ đường ROC sau đánh giá, dùng để so khả năng xếp hạng. Các ngưỡng chạy thực tế nằm trong `model_lock.json`.

## Kết quả tại ngưỡng đã khóa

Các cặp số trong bảng theo thứ tự V2 theo dạng URL → V3, tại mức “cần kiểm tra”. Recall là tỷ lệ phishing phát hiện được. Tỷ lệ báo nhầm lấy mẫu số là toàn bộ URL hợp lệ của từng tập.

| Tập | Số URL | Recall | Báo nhầm | F1 |
|---|---:|---:|---:|---:|
| EBBU2017, nguồn kiểm định mới | 32.266 | 59,47% → 68,39% | 12,03% → 4,10% | 71,37% → 80,07% |
| PhreshPhish, hồi quy | 129.059 | 60,22% → 61,75% | 11,27% → 5,21% | 70,78% → 74,25% |
| PhishVN core, hồi quy | 4.309 | 59,05% → 58,85% | 2,14% → 2,07% | 67,13% → 67,22% |
| PhiUSIIL, hồi quy | 33.423 | 50,81% → 50,74% | 0,25% → 0,24% | 67,22% → 67,15% |
| PhishVN bronze, chỉ có nhãn dương | 2.313 | 60,22% → 59,27% | — | — |
| PhishTank gần đây, chỉ có nhãn dương | 4.014 | 76,78% → 74,99% | — | — |

Trên EBBU2017, V3 có 13.821 dương tính đúng, 494 dương tính giả, 6.387 âm tính giả và 11.564 âm tính đúng. Precision đạt 96,55%, accuracy đạt 78,67%. Khi so đường ROC cùng trần báo nhầm 5%, recall tăng từ 41,47% lên 71,90% trên EBBU2017 và từ 51,23% lên 61,02% trên PhreshPhish. Trên PhishVN core, hai phiên bản cùng đạt 75,93% ở điểm so sánh này.

Ở mức “tín hiệu mạnh”, recall trên EBBU2017 tăng từ 9,38% lên 37,87%, báo nhầm tăng từ 0,31% lên 0,57%. Trên PhreshPhish, recall tăng từ 27,17% lên 35,39%, báo nhầm tăng từ 0,48% lên 0,85%. Trong 53.063 URL hợp lệ có đường dẫn/truy vấn của PhreshPhish, mức “cần kiểm tra” giảm báo nhầm từ 6.365 còn 2.714.

Trên EBBU2017, lấy mẫu lại theo cụm tên miền 600 lần cho khoảng 95% của mức tăng recall từ 7,90 đến 9,96 điểm phần trăm và mức giảm báo nhầm từ 7,01 đến 9,32 điểm. Trong nhóm có đường dẫn/truy vấn, V3 phát hiện thêm 1.804 URL phishing và giảm 954 cảnh báo nhầm. Trong nhóm chỉ có tên miền, V3 phát hiện ít hơn 1 URL phishing và giảm 2 cảnh báo nhầm.

**Phạm vi sử dụng.** Kết quả ủng hộ thử V3 như một tín hiệu hỗ trợ khi kiểm tra URL có đường dẫn. Ở mức “cần kiểm tra”, V3 vẫn bỏ sót 200/486 URL phishing PhishVN core và 1.004/4.014 URL phishing PhishTank. Tập EBBU2017 thiếu ngày quan sát từng dòng. Tách tên miền xử lý được trùng miền, còn một chiến dịch có thể dùng nhiều miền. Hiện chưa có kiểm định tương lai hai nhãn đại diện cho người dùng Việt Nam. Ưu tiên lấy URL có nhãn và thời điểm xác minh từ cùng kỳ cho cả hai lớp, gom cả cụm chiến dịch khi có bằng chứng, khóa kỳ kiểm định sau cùng rồi đo lại trước khi bật cảnh báo tự động.

## Chạy tại thư mục gốc của dự án

```powershell
python -B model/url_data/predict_url.py --v3 "https://example.org/orders/42"
python -B model/url_data/url_v3.py evaluate
python -B model/url_data/url_v3_errors.py
```

Trong bản giải nén gói mô hình, chạy `python -m pip install -r requirements-train.txt` rồi `python -B predict_url.py --v3 "https://example.org/orders/42"`. Các trạng thái gồm `below_threshold` (chưa phát hiện dấu hiệu vượt ngưỡng), `needs_review` (cần kiểm tra), `strong_signal` (tín hiệu mạnh) và `unusable_input` (đầu vào không phân tích được).

Để tái lập train ở một bản sao dự án có dữ liệu V2, đặt ba CSV từ commit nguồn trong `model/url_data/raw/` với tên `transfer_phishfusion.csv`, `transfer_phishstorm.csv` và `transfer_ebbu2017.csv`. Chạy từ gốc của bản sao với thư mục `model/url_data/trained/url_v3/` mới. Quy trình lần lượt là `python -B model/url_data/url_v3_data.py`, `python -B model/url_data/url_v3.py fit`, rồi hai lệnh đánh giá ở trên. Các script tự kiểm tra hash và từ chối ghi đè các khóa train/split đã tạo. Gói suy luận chứa model, mã, danh sách hậu tố và báo cáo.
