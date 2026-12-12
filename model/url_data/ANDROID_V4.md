# Model URL V4 trên Android

Model được xuất bằng `python -B model/url_data/export_android_v4.py`.
Exporter xác minh SHA-256 của model joblib trước khi ghi
`app/src/main/assets/url_v4.json.gz.bin`. Asset chứa vocabulary, IDF,
trọng số Logistic Regression, scale đặc trưng và hai ngưỡng của mỗi dạng URL.
Android suy luận ngoại tuyến bằng `AndroidUrlV4`.

Luồng kiểm tra thủ công và QR liên kết sau xác nhận dùng URL V4. Khi nội
dung chứa nhiều liên kết, từng liên kết được chấm và lấy mức cảnh báo cao
nhất. Nội dung văn bản kèm URL vẫn được phân tích SMS để giữ cảnh báo
yêu cầu OTP hoặc chuyển tiền. QR thanh toán và các định dạng khác dùng
quy tắc QR hiện có. Luồng nhận SMS tự động dùng model SMS đang có.

Coordinator cung cấp nội dung đầu vào tạm thời cho bước phân tích URL.
Dữ kiện và trích dẫn tín hiệu lưu trong hồ sơ dùng nội dung đã che.
Hai ngưỡng V4 ánh xạ sang cần kiểm tra và tín hiệu mạnh. Điểm thấp hiển
thị chưa phát hiện dấu hiệu vượt ngưỡng. URL lỗi, host Unicode chưa được
đối chiếu tương thích và đầu vào ngoài phạm vi parser trả chưa đủ căn cứ.
Tên miền IDN dạng ASCII punycode được hỗ trợ.

106 fixture Python đối chiếu điểm và cả hai quyết định ngưỡng với Kotlin.
Bộ instrumentation có thêm kiểm tra lưu hồ sơ qua coordinator, xác minh
điểm từ URL đầu vào và kiểm tra che giá trị OTP trước khi lưu.

Đã cập nhật qua USB trên thiết bị 59c44c9e, mã gói
`com.uth.smsguard.uth2026.qrfix`, bằng cài đè giữ dữ liệu.
Instrumentation trên thiết bị trả `url_v4_fixtures_passed=106`,
`url_v4_manual_flow_passed=true`, 4 fixture SMS khớp, 5 kịch bản
lưu trữ qua, migration hộp thư và phiên tài khoản qua. Kiểm tra QR qua các
trường hợp liên kết, thanh toán, bổ sung hồ sơ, trùng nội dung, ảnh lỗi,
nhiều mã, văn bản và Wi-Fi. 22 unit test Android và kiểm tra lõi hồ sơ
JVM đều qua. Ứng dụng mở lại thành công sau cập nhật.
