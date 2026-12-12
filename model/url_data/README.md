# Dữ liệu URL cho AntiScam UTH

## Phiên bản đang sử dụng

Model URL được chọn là **V4**. Lệnh dự đoán mặc định và cờ `--v4` đều dùng
`trained/url_v4/url_v4.joblib` với các ngưỡng trong model đã khóa.

```powershell
python -B model/url_data/predict_url.py "https://example.org/orders/42"
```

Các mô-đun V2/V3 chứa hàm dùng chung và quy trình tạo dữ liệu cho V4.
Các snapshot trong `trained/url_v2/` và `trained/url_v3/` còn phục vụ
huấn luyện lại, kiểm định trước train và so sánh. Báo cáo các phiên bản cũ
ghi lại kết quả thí nghiệm. Các cờ chọn V2/V3 dành cho việc đối chiếu.

`DATA_V4.md` ghi cách chuẩn bị dữ liệu V4. Bảng Excel so sánh với bản Hưng
nằm trong `comparison_hung_v4/`. Bản model Python V4 cần được xuất và
kiểm tra tương thích trước khi tích hợp vào ứng dụng Android.

Các bộ bàn giao dùng nhãn `0` cho URL hợp lệ và `1` cho phishing theo
nguồn. Dùng `url_text` làm đầu vào văn bản. Các cột `source`, `tier`,
`source_id`, `group_id`, `first_seen`, `split`, `scheme_observed` phục vụ
kiểm định và chia tập. `url` giữ phiên bản chuẩn hóa có giao thức để kiểm tra
cấu trúc. Giao thức được bổ sung cho các bản ghi chỉ có host, nên bản train
đầu tiên dùng `url_text` đã tách giao thức. Tính đặc trưng tại chỗ từ dữ liệu
đầu vào mà app thực sự nhận được.

## Chọn tập huấn luyện và đánh giá

| Tệp trong `processed/` | Cách dùng |
| --- | --- |
| `phishvn_core_{train,val,test}.csv.gz` | Benchmark Việt Nam chính. Lõi gold và silver làm sạch, giữ phân hoạch của tác giả. |
| `phishvn_temporal_{train,val,test}.csv.gz` | Benchmark theo ngày đã ghi. Train trước năm 2023, validation trong năm 2023, test từ 2024. Hàng không có ngày và biến thể xuất hiện muộn ở nhóm đã có trong một giai đoạn trước được loại. Ngày của mẫu hợp lệ có thể là ngày xác nhận của danh bạ, còn ngày của mẫu phishing là ngày phát hiện theo nguồn. |
| `phiusiil_{train,val,test}.csv.gz` | Thí nghiệm bổ sung quốc tế. Cột nhãn gốc đã đảo theo UCI. Các tên miền và khóa URL đã xuất hiện trong PhishVN được bỏ trước khi chia nhóm bằng hash. |
| `compphish_external_test.csv.gz` | Đối chứng ngoài nguồn, loại URL và nhóm tên miền đã gặp trong PhishVN và PhiUSIIL. |
| `urlphish_v2_external_test.csv.gz` | Đối chứng lệch lớp, loại giao nhau với PhishVN, PhiUSIIL và CompPhish. Mẫu nền từ danh bạ tổ chức nên báo kết quả riêng. |
| `phishtank_recent_positive_test.csv.gz` | Tập phishing được báo và xác minh từ 01/09/2026, đã tách khỏi các nguồn khác. Dùng đo recall và số bỏ sót. Để đo precision hoặc tỷ lệ báo nhầm, cần thêm mẫu hợp lệ cùng giai đoạn đã được kiểm tra. |
| `phishvn_bronze_test.csv.gz` | Kiểm tra độ bền trên mẫu tin cậy thấp hơn. Báo riêng với lõi. |
| `tranco_vn_candidates.csv.gz` | Ứng viên `.vn` chưa gán nhãn để xác minh thủ công. |
| `quarantine_conflicting_labels.csv.gz` | Các dòng xung đột nhãn trong từng nguồn, dùng để rà nhãn. |

Hai bộ `phishvn_core` và `phishvn_temporal` là hai thí nghiệm thay thế nhau
vì có thể chứa cùng mẫu. Mỗi thí nghiệm dùng đúng bộ train, validation và test
của nó. Nếu bổ sung PhiUSIIL, chỉ ghép split train với train, validation với
validation. Giữ riêng các bộ đối chứng khi chốt ngưỡng. `audit.json` chứa số
dòng, phân bố nhãn, giao nhau và hash đầu vào, đầu ra.

Trong PhiUSIIL đã làm sạch, cả 134.807 URL nhãn hợp lệ đều chỉ có host và
không có đường dẫn hoặc truy vấn, còn 27.685 URL phishing có đường dẫn hoặc
truy vấn. Khi dùng PhiUSIIL để tăng dữ liệu, nên chạy một thí nghiệm dùng
chỉ host để kiểm soát sai lệch này. Đo riêng mô hình URL đầy đủ trên mẫu hợp
lệ đã xác minh có đường dẫn và truy vấn.

Tập PhishTank mới chỉ gồm một lớp. Các mẫu Tranco chưa được coi là âm tính.
Ngày của tập temporal là ngày có sẵn theo nguồn, nên chỉ dùng nó để đo độ
bền theo mốc dữ liệu đã ghi. Tên miền tách biệt không đảm bảo các mẫu đến từ
những chiến dịch tách biệt. Một URL có thể được gán nhãn khác nhau giữa các
nguồn hoặc thay đổi trạng thái theo thời điểm. Báo cáo có đếm những trường
hợp trùng URL trái nhãn giữa nguồn. Khi gặp giao nhau, bộ bàn giao loại mẫu
khỏi tập bổ sung hoặc đối chứng theo thứ tự ưu tiên trong bảng.

Chuẩn hóa chuyển tên miền Unicode sang ASCII theo IDNA, chuẩn hóa cổng mặc
định và mã phần trăm, bỏ thông tin đăng nhập trong URL và fragment, che giá
trị của các tên tham số nhạy cảm thông dụng. Khóa loại trùng bỏ giao thức
và tiền tố `www.` nhưng vẫn giữ đường dẫn và truy vấn. Tên miền đăng ký được
tính từ Public Suffix List, gồm phần private. Quy trình thực hiện ngoại
tuyến. Các tệp vẫn có thể chứa URL nguy hiểm và định danh trong đường dẫn
hoặc tham số chưa nhận biết. Mở bằng công cụ đọc dữ liệu thuần văn bản và
giữ dữ liệu nguồn ngoài Git.

## Nguồn và chạy lại

Đặt đúng tệp nguồn trong `raw/`. Tệp gốc và dữ liệu sinh ra được bỏ qua khi
staging Git. Để tái lập các con số đã báo, dùng các tệp có SHA-256 khớp với
`input_sha256` trong `processed/audit.json`, vì feed và danh sách cập nhật
theo thời gian.

| Tệp cục bộ | Nguồn |
| --- | --- |
| `phishvn.zip` | Thái Nguyễn Vũ, PhishVN V5, `PhishVN_v3.1.1_open.zip`, CC BY 4.0. Kiểm tra hash nội bộ do tác giả công bố trước khi dùng. [Mendeley Data](https://data.mendeley.com/datasets/b97hxbxtpd/5) |
| `phiusiil.zip` | Arvind Prasad và Shalini Chandra, bộ PhiUSIIL UCI 967, CC BY 4.0. [UCI](https://archive.ics.uci.edu/dataset/967/phiusil-phishing-url-dataset) |
| `compphish.xlsx` | Richa Goenka, `Mapping_File.xlsx` của CompPhish V4, CC BY 4.0. [Mendeley Data](https://data.mendeley.com/datasets/fmbs4kp9wz/4) |
| `urlphish.csv` | Linh Dam Minh và Hung Tran Cong, `Dataset.csv` của URL-Phish V2, CC BY 4.0. [Mendeley Data](https://data.mendeley.com/datasets/65z9twcx3r/2) |
| `phishtank_primary.csv.gz` và `phishtank.csv.gz` | Bản `online-valid.csv.gz` từ máy chủ chính và máy chủ dev của PhishTank. Bản dev được giữ để ghi nhận lần đối chiếu nguồn. [PhishTank](https://data.dev.phishtank.com/developer_info.php) |
| `tranco.csv` và `tranco.json` | Danh sách CSV 1 triệu tên miền và metadata API của Tranco, list ID `5635N`. [Tranco](https://tranco-list.eu/) |
| `public_suffix_list.dat` | Mozilla Public Suffix List, snapshot phiên bản `2026-12-11_12-59-20_UTC`. [Public Suffix List](https://publicsuffix.org/list/) |

```powershell
python -m pip install -r model/url_data/requirements.txt
python -B model/url_data/prepare.py
```

`--raw` và `--output` cho phép kiểm tra lại dữ liệu trong thư mục riêng.
