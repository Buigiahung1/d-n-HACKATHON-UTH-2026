# Báo cáo huấn luyện URL v1

Model chính là Logistic Regression dùng TF–IDF n-gram ký tự 3–5 trên tên máy
chủ, huấn luyện với 13.013 URL PhishVN core. Ngưỡng cảnh báo khóa ở
`0.5911023706`. Đây là điểm của mô hình phân loại, chưa được hiệu chỉnh
thành xác suất lừa đảo ngoài thực tế.

## Quy trình

1. Đối chiếu SHA-256 của 15 tệp với manifest. PhishVN core và temporal được
   xử lý như hai thí nghiệm độc lập vì chúng chia sẻ nguồn.
2. So sánh Logistic Regression trên host, Logistic Regression trên URL
   đầy đủ đã bỏ giao thức và HistGradientBoosting trên đặc trưng cấu trúc.
   Riêng thí nghiệm core có thêm Logistic Regression trộn PhiUSIIL train
   với mức đóng góp danh nghĩa 30% trước khi cân bằng nhãn. Dùng validation
   tương ứng với từng thí nghiệm. Ngân sách báo nhầm 5% trên validation là
   ngưỡng thử nghiệm, không phải cam kết trên dữ liệu thực tế.
3. Chọn theo recall cao nhất trong phạm vi ngân sách. Nếu bằng nhau, ưu tiên
   báo nhầm thấp rồi AP cao. Ghi checksum model, ngưỡng và phiên bản công cụ
   vào `lock.json`. Nạp lại artifact để đối chiếu kết quả suy luận mẫu.
4. Chạy test trong lệnh riêng sau khi khóa. Kiểm tra nhóm tên miền giữa test
   với train và validation của model đang được đánh giá. Tranco chưa gán
   nhãn và mẫu cách ly chỉ được kiểm tra hash, không dùng huấn luyện.

## Chọn cấu hình trên validation PhishVN core

Validation có 24 phishing và 1.561 URL hợp lệ.

| Cấu hình | Phát hiện đúng | Báo nhầm | Recall | FPR | AP |
| --- | ---: | ---: | ---: | ---: | ---: |
| Logistic Regression trên host | 18 | 59 | 75,00% | 3,78% | 0,3752 |
| Logistic Regression trên URL | 18 | 62 | 75,00% | 3,97% | 0,3569 |
| HistGradientBoosting trên đặc trưng cấu trúc | 16 | 54 | 66,67% | 3,46% | 0,2414 |
| Logistic Regression trên host kèm PhiUSIIL | 17 | 48 | 70,83% | 3,07% | 0,3044 |

## Test tại ngưỡng đã khóa

| Tập | Số mẫu | Precision | Recall | F1 | FPR | AP | ROC-AUC |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| PhishVN core | 4.309 | 76,58% | 42,39% | 54,57% | 1,65% | 0,6874 | 0,9508 |
| PhiUSIIL | 33.423 | 44,65% | 25,05% | 32,09% | 20,58% | 0,4178 | 0,4428 |
| CompPhish V4 | 11.510 | 25,31% | 6,61% | 10,48% | 18,57% | 0,4005 | 0,3825 |
| URL-Phish V2 | 92.342 | 5,84% | 11,59% | 7,76% | 17,51% | 0,0735 | 0,3688 |
| PhishTank mới | 4.014 | — | 7,05% | — | — | — | — |
| PhishVN bronze | 2.313 | — | 55,43% | — | — | — | — |

PhishTank và bronze chỉ có lớp dương, do đó bảng chỉ báo recall. PhishVN
core có 206 phát hiện đúng, 280 bỏ sót, 63 báo nhầm và 3.760 âm tính đúng.
PhishTank mới có 283 phát hiện đúng và 3.731 bỏ sót. Trong tập CompPhish,
193/884 URL hợp lệ có đường dẫn hoặc truy vấn bị gắn cờ. Con số tương ứng
trong URL-Phish V2 là 3.691/18.646.

Thí nghiệm temporal chọn Logistic Regression trên URL với ngưỡng
`0.3797692138`. Trên 580 dòng temporal test, precision là 98,91%, recall
96,53%, F1 97,71%, FPR 1,95% và AP 0,9948. Kết quả áp dụng cho phân hoạch
lõi có ngày của PhishVN. Test này không đại diện cho các nguồn bên ngoài
và không dùng để xếp hạng hai model giữa hai phân hoạch.

Số liệu hiện tại phù hợp để dùng làm baseline nghiên cứu. Model chính có
tỷ lệ bỏ sót cao trên phishing mới và tỷ lệ báo nhầm tăng khi đổi nguồn.
Đợt sau nên bổ sung URL Việt Nam mới ở cả hai lớp, đồng thời dành một cửa
sổ thời gian mới để kiểm chứng sau khi sửa. Các tập test đã xem ở đợt này
được giữ làm mốc hồi quy.

## Chạy tại workspace

```powershell
python -m pip install -r model/url_data/requirements-train.txt
python -B model/url_data/train_url.py fit --output model/url_data/trained/new-run
python -B model/url_data/train_url.py evaluate --output model/url_data/trained/new-run
python -B model/url_data/predict_url.py https://example.org/
```

Bản bàn giao có thể chấm điểm ngoại tuyến bằng `python -B predict_url.py`
sau khi cài `requirements-train.txt`. Tệp Joblib cần được nạp từ nguồn tin cậy.
Kết quả `below_threshold` chỉ biểu thị điểm dưới ngưỡng cảnh báo.
