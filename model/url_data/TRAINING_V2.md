# Huấn luyện và kiểm định model URL v2

## Rà lỗi và chuẩn bị dữ liệu

Trong tập PhishTank gần đây, v1 bỏ sót 1.999 link dạng host và 1.732 link có
đường dẫn hoặc truy vấn. Trên CompPhish, v1 báo nhầm 193 trong 884 link hợp lệ
có đường dẫn hoặc truy vấn. Vì vậy thí nghiệm v2 bổ sung dữ liệu đầy đủ cả
tên miền lẫn đường dẫn và đo riêng báo nhầm trên nhóm URL đó.

- Kiểm tra SHA-256 và số dòng của các đầu vào. Nguồn phát triển gồm PhishVN
  core, CompPhish V4 và URL-Phish V2. Hai nguồn sau từng được dùng để chấm
  v1, nên trong v2 chúng chỉ góp dữ liệu train và validation.
- Giữ split gốc cho PhishVN core. Chia CompPhish và URL-Phish theo khóa của
  tên miền đăng ký. Giới hạn 16 mẫu mỗi tên miền mỗi lớp trong mỗi nguồn
  train, giới hạn 12.500 mẫu mỗi lớp mỗi nguồn và cân bằng trọng số theo
  nguồn/lớp. Tập train có 37.719 URL gồm 25.256 hợp lệ, 12.463 phishing và
  3.470 URL hợp lệ có đường dẫn hoặc truy vấn.
- Dùng metadata split test của PhreshPhish, bỏ dòng xung đột, trùng hoặc
  không hợp lệ và loại các nhóm tên miền đã xuất hiện trong tập phát triển
  hoặc các tập hồi quy. Loại 37.269 dòng do trùng nhóm. Giữ 129.059 URL test,
  gồm 60.498 hợp lệ và 68.561 phishing, ghi nhận từ 08/09 đến 16/12/2025.
  Chỉ có 18 mẫu được gắn ngôn ngữ trang tiếng Việt trong tập này.
- Khóa 37.719 URL train, 22.232 URL validation và 129.059 URL test trước khi
  fit. Tập PhishTank 2026 của v1 được giữ để đo hồi quy. Tập này có lớp
  phishing, nên chỉ dùng để đo recall.

Ba tệp CSV nén và `split_lock.json` nằm trong `trained/url_v2/`. Nhãn từ
nguồn được giữ nguyên khi hợp nhất. Các URL được chuẩn hóa và phân tích
ngoại tuyến. Không mở các địa chỉ có trong dữ liệu.

## Huấn luyện

V2 so sánh Logistic Regression trên n-gram tên miền và URL đầy đủ có thêm
đặc trưng cấu trúc, HistGradientBoosting trên đặc trưng cấu trúc và tổ hợp
hai điểm số. Ngưỡng dùng để chọn cấu hình cho phép tối đa 5% báo nhầm trên
validation của từng nguồn. Logistic Regression được chọn với recall trung
bình theo nguồn 84,51% trên validation và ngưỡng 0,5433043676. Điểm số là
điểm mô hình, chưa được hiệu chỉnh thành xác suất lừa đảo ngoài thực tế.

Biến thể tiếp theo huấn luyện riêng hai model cho URL chỉ có host và URL
có đường dẫn hoặc truy vấn. Hai mức ngưỡng thí nghiệm tương ứng ngân sách
5% và 1% báo nhầm trên các nhóm validation có đủ mẫu âm. Các mức này
được tính từ validation. Kết quả trên PhreshPhish của biến thể là đánh giá
hồi cứu vì tập này đã được xem khi phân tích v2.

## Kết quả sau khi khóa ngưỡng

| Tập và cấu hình | Precision | Recall | F1 | URL hợp lệ bị báo nhầm |
| --- | ---: | ---: | ---: | ---: |
| PhreshPhish, v1 | 54,24% | 16,50% | 25,30% | 15,77% |
| PhreshPhish, v2 | 70,65% | 77,80% | 74,05% | 36,63% |
| PhreshPhish, biến thể theo dạng URL, mức cần kiểm tra | 85,83% | 60,22% | 70,78% | 11,27% |
| PhreshPhish, biến thể theo dạng URL, mức tín hiệu mạnh | 98,47% | 27,17% | 42,59% | 0,48% |
| PhishVN core, v2 | 78,24% | 58,44% | 66,90% | 2,07% |
| PhishVN core, biến thể theo dạng URL, mức cần kiểm tra | 77,78% | 59,05% | 67,13% | 2,14% |
| PhishTank 2026, v2 | — | 85,10% | — | — |
| PhishTank 2026, biến thể theo dạng URL, mức cần kiểm tra | — | 76,77% | — | — |
| PhishTank 2026, biến thể theo dạng URL, mức tín hiệu mạnh | — | 42,87% | — | — |

Trên 53.063 URL hợp lệ PhreshPhish có đường dẫn hoặc truy vấn, v2 báo nhầm
21.806 mẫu, còn biến thể theo dạng URL ở mức cần kiểm tra báo nhầm 6.365
mẫu. Mức tín hiệu mạnh báo nhầm 289/60.498 URL hợp lệ trên toàn tập, đồng
thời bỏ sót 49.930/68.561 mẫu phishing ở chính mức này. Hai mức phục vụ
thử nghiệm cách trình bày tín hiệu, vì trường hợp dưới ngưỡng có thể vẫn
cần được xem xét. PhishTank 2026 chỉ có phishing nên không dùng để đo
tỷ lệ báo nhầm. Precision đo trên tỷ lệ lớp của từng tập.

Giữ v2 và biến thể để nghiên cứu ngoại tuyến. Trước khi dùng làm cảnh báo
tự động, cần một tập mới chưa xem, có URL hợp lệ và phishing Việt Nam
cùng giai đoạn, và một ngân sách báo nhầm đã thống nhất. File `metrics.json`
ghi kết quả v1/v2. File `shape_metrics.json` ghi 2 mức của biến thể.

## Chạy tại workspace

```powershell
python -m pip install -r model/url_data/requirements-train.txt
python -B model/url_data/url_v2.py prepare --output model/url_data/trained/new-v2
python -B model/url_data/url_v2.py fit --output model/url_data/trained/new-v2
python -B model/url_data/url_v2.py evaluate --output model/url_data/trained/new-v2
python -B model/url_data/url_v2_shape.py fit --output model/url_data/trained/new-v2
python -B model/url_data/url_v2_shape.py evaluate --output model/url_data/trained/new-v2
python -B model/url_data/predict_url.py --v2
python -B model/url_data/predict_url.py --shape
```

Tệp Joblib chỉ nạp từ nguồn tin cậy. Điểm dưới ngưỡng là chưa có tín hiệu
theo cấu hình đang chạy.

## Xuất xứ

- [PhishVN V5](https://data.mendeley.com/datasets/b97hxbxtpd/5), Thái Nguyễn Vũ, CC BY 4.0.
- [CompPhish V4](https://data.mendeley.com/datasets/fmbs4kp9wz/4), Richa Goenka, CC BY 4.0.
- [URL-Phish V2](https://data.mendeley.com/datasets/65z9twcx3r/2), Linh Dam Minh và Hung Tran Cong, CC BY 4.0.
- [PhreshPhish](https://huggingface.co/datasets/phreshphish/phreshphish), Thomas Dalton và cộng sự, CC BY 4.0 cho nghiên cứu chống phishing. [Bản chiếu metadata](https://github.com/aI-area/PhishDetecting/tree/d9491b06bee3713bcb7f3f8185bd65ba4141cf90/dataset/PhreshPhish) khóa tại commit `d9491b06bee3713bcb7f3f8185bd65ba4141cf90`, nguồn gốc `eca603e0ecd4f698f8d4d226c088659e72681239`. Chép tệp `test_url_metadata.csv.gz` từ bản chiếu vào `raw/phresh_test_url_metadata.csv.gz` để tái tạo.
- [PhishTank](https://data.dev.phishtank.com/developer_info.php), bản chụp đã khóa trong gói v1.
