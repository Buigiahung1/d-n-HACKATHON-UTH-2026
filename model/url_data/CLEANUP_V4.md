# Rà soát phiên bản URL sau khi chọn V4

Lệnh `predict_url.py` mặc định dùng V4. Cờ `--v4` cho cùng kết quả.
Đã bỏ nhánh chọn V1 ngầm trong CLI. Các cờ V2/V3 còn dùng cho đối chiếu
thí nghiệm có chỉ định phiên bản.

## Tệp đã dọn

| Tệp | Dung lượng | Căn cứ |
|---|---:|---|
| `processed/url-datasets.zip` | 8.718.117 byte | Cả 17 tệp trong ZIP có bản giống SHA-256 trong thư mục dữ liệu hoặc mã hiện có |
| `trained/url_v2/url-datasets-v2.zip` | 11.365.021 byte | Cả 5 tệp trong ZIP có bản giống SHA-256 trong thư mục hiện có |

Tổng dung lượng được giải phóng là 20.083.138 byte, khoảng 19,15 MiB.
Các khóa dữ liệu và script chạy bằng tệp đã giải nén.

## Tệp còn có chức năng

- `train_url.py`, `url_v2.py`, `url_v2_shape.py`, `url_v3.py` và
  `url_v3_data.py` cung cấp hàm, hằng số và nguồn dữ liệu cho V4.
- Các split và khóa V2/V3 phục vụ audit, tái lập train V4 và so sánh với bản Hưng.
- Trọng số, bảng kết quả và báo cáo thí nghiệm cũ phục vụ đối chứng và tái lập.
  Các ZIP model V1/V2/V3 chứa phiên bản `predict_url.py` lịch sử khác mã
  hiện tại, nên còn giá trị lưu trữ.
- Model SMS `group_cv_v1` đang có tham chiếu từ ứng dụng, web và cấu hình iOS.
  Phiên bản của SMS có vòng đời riêng với phiên bản model URL.

Việc rà soát tập trung vào thư mục URL của workspace hiện tại. Nguồn model Hưng
được cung cấp ở thư mục khác là tài liệu đối chiếu.

## Xác minh

Kiểm tra hash model V4, khóa split V4, toàn bộ 15 tệp processed và các split
V2/V3 mà V4 sử dụng. So sánh đầu ra CLI mặc định với `--v4` cho một tên miền
và một URL có đường dẫn. Báo cáo so sánh với Hưng vẫn nằm trong
`comparison_hung_v4/`.
