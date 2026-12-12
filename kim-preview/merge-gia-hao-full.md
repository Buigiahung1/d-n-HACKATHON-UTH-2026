# Kiểm tra hợp nhất gia-hao-full vào tong-hop

Đích local ban đầu là `b6db659`. Đã hợp nhất thêm
`origin/tong-hop` tại `8b589af` để đưa các phần API/Zalo và QR
đang có trên remote vào đích, sau đó merge `origin/gia-hao-full`
tại `dce7855`.

Trong khi kiểm tra, remote cập nhật thêm `fc4c7df`. Đã ghép tiếp
commit này, gồm xóa từng tin đồng bộ, ghi nhớ tin đã xóa để tránh nhập lại,
trạng thái đồng bộ và hướng dẫn sử dụng. Các lựa chọn mẫu số điện thoại
và tin nhắn thông thường vẫn có trên màn chọn mẫu.

## Các phần đã đối chiếu khi giải quyết xung đột

- Giữ module `shared` phục vụ Android và iOS, dùng cùng kiểu dữ liệu QR,
  bộ phân tích và quy trình lưu hồ sơ.
- Giao diện QR có chọn ảnh và camera trực tiếp của gia-hao-full. Ảnh đi
  qua decoder kiểm tra nhiều mã. Nội dung hiển thị dùng bản preview.
  Nút xác nhận gửi vào coordinator, tạo hồ sơ và mở kết quả.
- Giữ khôi phục phiên tài khoản local, đăng ký/đăng nhập/đăng xuất.
  Luồng mở hồ sơ qua thông báo tiếp tục hoạt động qua notification route.
- Giữ phân tích thủ công, bổ sung dữ kiện, lịch sử, chia sẻ cảnh báo,
  hàng chờ SMS, đồng bộ hộp thư và các phần API/web/Zalo.
- Hợp nhất hai nhóm kiểm tra instrumentation, gồm hồ sơ/QR và phiên tài khoản.
  Dùng ZXing 3.5.4 cùng thư viện ảnh Coil của nhánh giao diện.

## Kiểm tra đã chạy

- Gradle `:app:testDebugUnitTest` — 22 test, không có lỗi.
- Gradle `:app:compileDebugAndroidTestKotlin` — thành công.
- Module shared biên dịch JVM thành công.
- `kim-preview/test-preview.ps1` — qua các kiểm tra hồ sơ, chống trùng,
  thêm dữ kiện đồng thời, che dữ liệu và QR xác nhận.
- `kim-preview/check-model-parity.ps1` — 4 fixture khớp điểm SMS Android.
- API phân tích SMS khớp 4 fixture, sai số dưới 1e-6.
- Python unittest của tiền xử lý SMS — 6 test qua.
- JavaScript iOS web và web_python qua kiểm tra cú pháp Node.
- Gradle `:app:assembleDebug` — thành công. APK được tạo lại tại
  `app/build/outputs/apk/debug/app-debug.apk`.
- `inspect-apk.py --require-kim` — ZIP hợp lệ, trọng số SMS khớp nguồn,
  có các lớp dịch vụ hồ sơ, hàng chờ và hộp thư của Kim.

APK được tạo lại sau lần ghép commit cập nhật cuối cùng.
Dung lượng cuối là 15.223.939 byte, SHA-256
`2e5e5f189b25817f084208f6bbdb0fd080dfdfaf8babde2d85c40af06f34f1f0`.

Gradle chạy trên Windows với tùy chọn dòng lệnh
`-Pandroid.overridePathCheck=true` cho đường dẫn tiếng Việt.
Các kiểm tra instrumentation cần emulator hoặc điện thoại để thực thi.
Build Xcode cần được xác minh trên macOS.

Màn hình kết nối Zalo của nhánh giao diện có nút quét đang ở trạng thái
chờ nối API. Mã backend Zalo và API hiện có được đưa vào merge.
