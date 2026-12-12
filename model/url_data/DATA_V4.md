# Đánh giá dữ liệu URL trước khi huấn luyện V4

**Đợt bổ sung tiếp theo đã đủ dữ liệu để train thử cho URL chỉ có tên miền.** Đã đối chiếu 234 địa chỉ từ 15 văn bản với các tập cũ. Có 40 địa chỉ trùng dữ liệu lịch sử, 16 bản trùng trong đợt thu thập và 18 địa chỉ thuộc miền validation/test. Phần phát triển còn 157 địa chỉ. Tập giữ riêng theo thời gian có 3 địa chỉ thuộc 3 tên miền.

| Dạng URL mới | Hợp lệ | Giả mạo theo nguồn | Quyết định |
|---|---:|---:|---|
| Chỉ tên miền | 61 | 85 | Đưa 146 mẫu vào train thử |
| Có đường dẫn hoặc truy vấn | 10 | 1 | Giữ để bổ sung ở đợt sau |

Trong 61 tên miền hợp lệ, 42 địa chỉ tra cứu điểm thi và 19 địa chỉ thuộc danh sách kênh chính thức của VPBank. Trong 85 ví dụ dương, 67 địa chỉ đến từ hai báo cáo NCSC. Các báo cáo xác nhận hành vi giả mạo theo nghiệp vụ của nguồn. Bằng chứng thu thập mật khẩu ở từng trang còn thiếu. Hai phụ lục được trích đúng cột địa chỉ qua số thứ tự liên tục (68 dòng tháng 6 và 31 dòng tháng 9), trước khi loại trùng. [Cục An toàn thông tin tháng 6](https://storage-vnportal.vnpt.vn/sme-hpg/401/2024/VANBAN/20240701_BCT_06_2024_V4.pdf) · [Cục An toàn thông tin tháng 9](https://cccc.org.vn/wp-content/uploads/2024/12/1728532986592-BC16-2024-CATT.pdf) · [Kênh chính thức VPBank](https://www.vpbank.com.vn/en/tin-tuc/tin-vpbank/2021/ds-cac-website-va-fanpage-do-vpbank-van-hanh-va-quan-ly)

Script `url_v4.py` kiểm tra quyết định và các hash, khóa train và tập giữ riêng rồi fit lại hai mô hình tuyến tính. Tập train mới có 82.751 dòng. Mỗi dòng mới giữ nguồn riêng trên đĩa. Khi fit, chúng dùng chung nhóm trọng số với PhishVN để một thông báo nhỏ không chiếm trọng số tương đương cả bộ dữ liệu. Phần hiệu chỉnh ngưỡng dùng cùng miền validation và quy trình của V3. Một địa chỉ hợp lệ và hai địa chỉ giả mạo trong tập giữ riêng chỉ cho phép kiểm tra từng trường hợp. So sánh mô hình dùng thêm các benchmark hồi quy đã khóa.

Đã khảo sát tập train PhreshPhish qua API lọc ngôn ngữ ở revision `eca603e0ecd4f698f8d4d226c088659e72681239`. API báo kết quả một phần, trả 3 dòng mỗi lớp. Các dòng này được lưu riêng. Phép ghép PhishTank với các host trong phần train Chống Lừa Đảo của PhishVN tìm thấy 1.174 dòng cùng host, tất cả trên sites.google.com. Cả hai phép khảo sát đều không đóng góp dòng nào vào train V4.

## Đợt đầu với 8 thông báo

## Kết quả đối chiếu

- Đã nối 10.017 dòng PhishVN trong train V3 với bản phát hành gốc bằng ID, kiểm tra lại URL chuẩn hóa, tên miền đăng ký và nhãn. Bảng bổ sung giữ nguồn cụ thể, mức tin cậy, ngày do nguồn công bố và ngày thu thập của bộ dữ liệu ở các cột riêng. Đã nhận diện 4.166 mẫu từ Tranco toàn cầu và 1.798 từ danh sách Tranco Việt Nam. Xếp hạng truy cập chỉ cung cấp bằng chứng gián tiếp cho nhãn hợp lệ. [PhishVN V5](https://data.mendeley.com/datasets/b97hxbxtpd/5)
- Đọc 8 thông báo chính thức, ghi 24 URL được chỉ đích danh là giả mạo và 9 địa chỉ được xác nhận là kênh chính thức. Nhãn phản ánh nội dung tại ngày công bố của từng thông báo. Các chỉ báo dương được lưu dưới dạng vô hiệu hóa liên kết trong bảng nguồn. [Công an tỉnh An Giang](https://congan.angiang.gov.vn/canh-bao-hanh-vi-gia-mao-cong-dich-vu-cong-quoc-gia-de-lua-dao) · [BIDV](https://bidv.com.vn/bidv/tin-tuc/tin-ve-bidv/name20) · [Hướng dẫn thanh toán dịch vụ công](https://ngocha.hanoi.gov.vn/cai-cach-hanh-chinh-chuyen-doi-so/huong-dan-thanh-toan-phi-le-phi-truc-tuyen-tren-cong-dich-vu-cong-quoc-gia-2802260612085851705.htm)
- Trong 33 địa chỉ, 7 đã có trong các tập trước, 1 thuộc tên miền của tập validation/test và 2 được giữ riêng theo thời gian. Phần phát triển còn 23 địa chỉ thuộc 21 tên miền. Có 14 mẫu phishing đến từ một cảnh báo năm 2022. Mẫu phishing duy nhất có đường dẫn trong phần phát triển thuộc cảnh báo BIDV năm 2018.

| Dạng URL | PhishVN trong train V3, hợp lệ / phishing | Nguồn bổ sung đủ điều kiện vào phần phát triển, hợp lệ / phishing |
|---|---:|---:|
| Chỉ tên miền | 8.027 / 1.978 | 2 / 18 |
| Có đường dẫn hoặc truy vấn | 3 / 9 | 2 / 1 |

## Điều kiện xét train

Giữ các địa chỉ từ thông báo công bố từ 01/10/2026 trở đi có miền mới để kiểm tra theo thời gian; cách ly miền và nhóm vụ việc của chúng khỏi phần phát triển. Sau khi đối chiếu còn hai địa chỉ phishing từ cùng một thông báo, không có mẫu hợp lệ để tính báo nhầm. Ngày công bố chỉ xác định thứ tự của phần bổ sung. Các nguồn cũ của V3 có nhiều dòng thiếu ngày nên toàn bộ thử nghiệm chưa thể được gọi là kiểm định theo thời gian.

Hàm huấn luyện chuyên biệt hiện tại của V3 cần ít nhất 50 mẫu mỗi lớp trong cùng nguồn và cùng dạng URL. Với số liệu trên, chạy lại nguyên quy trình sẽ loại nguồn mới ở cả hai mô hình con. Ngay cả khi gộp nguồn để đổi cách huấn luyện, tập giữ riêng vẫn thiếu lớp âm.

**Ưu tiên đợt tiếp theo.** Thu đường dẫn đăng nhập, xử lý thanh toán và tra cứu hợp lệ từ nhiều tổ chức, đồng thời thu URL phishing đầy đủ đã được xác nhận từ những vụ việc cùng kỳ. Giữ riêng kỳ sau với đủ hai lớp và nhiều vụ việc. Ghi URL chính xác, nguồn xác minh, thời điểm và nhóm vụ việc. Nếu thông báo chỉ nêu tên miền, giữ nguyên tên miền. Khi dữ liệu đạt điều kiện đầu vào, so bản train lại với V3 ở cùng tỷ lệ cảnh báo nhầm, tách riêng nhóm chỉ có tên miền và nhóm có đường dẫn.

Chạy lại kiểm tra ở gốc repo bằng `python -B model/url_data/audit_v4_intake.py`. Script ghi hai CSV và báo cáo JSON vào `model/url_data/processed/vn_v4_intake/`. Mã thoát 2 của Python biểu thị quyết định dừng trước train. Các trường bằng chứng phục vụ đối chiếu nguồn và chia tập.
