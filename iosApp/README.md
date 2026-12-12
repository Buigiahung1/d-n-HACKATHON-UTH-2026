# AntiScam UTH trên iPhone

App SwiftUI dùng giao diện dựa trên bản Android của Tân và các ảnh thiết kế của
Hào. Bốn tab chính là **Kiểm tra**, **Cảnh báo**, **Lịch sử** và **Cài đặt**.
App mở vào **Đăng nhập**, có thể chuyển sang **Đăng ký** và đăng xuất từ
**Cài đặt**. Đây là luồng tài khoản mẫu ngoại tuyến như bản Android. Phiên
kết thúc khi đóng hẳn app và dữ liệu biểu mẫu không được lưu.
Lõi Kotlin trong `shared/` xử lý nội dung, QR đã xác nhận và hồ sơ. Model đóng
gói ngoại tuyến từ `model/group_cv_v1/android_weights.json.gz`. Vision đọc ảnh
người dùng chọn hoặc chụp. Hồ sơ iOS giữ dữ kiện đã che trên điện thoại, khóa
HMAC nằm trong Keychain.

## Build trên macOS

1. Cài Xcode 26.4 và JDK 17. Mở Xcode một lần để hoàn tất cài đặt công cụ và
   tải iOS Simulator. Bản iOS nhắm iOS 17 trở lên.
2. Mở `iosApp/AntiScam.xcodeproj` và chọn scheme **AntiScam**. Chọn iPhone
   Simulator rồi bấm **Run**. Xcode tự gọi Gradle để tạo framework `Shared`
   và giải nén model vào app bundle.
3. Khi thử iPhone thật, chọn **Signing & Capabilities → Team**, dùng Bundle ID
   mà nhóm có quyền ký và chọn iPhone làm đích chạy.

Có thể build bản Simulator từ thư mục gốc bằng lệnh:

```bash
xcodebuild -project iosApp/AntiScam.xcodeproj -scheme AntiScam \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

Workflow **Build iOS** chạy cùng lệnh trên runner macOS và đối chiếu model
trong bundle. Khi push nhánh `feature/ios-kmp`, workflow còn xuất
`AntiScam-UTH.ipa` chưa ký vào artifact **AntiScam-UTH-iPhone**.
Xcode truyền `-PiosBuild=true` cho Gradle, dùng Kotlin 2.4.21
cho Xcode 26.4 và tải project Gradle chỉ gồm module `shared`. Lệnh Android
dùng Gradle và Kotlin 2.0.21 như cấu hình của app hiện tại.

## Nghiệm thu trên iPhone

Trước khi kiểm tra nội dung, mở app và chọn **Tạo tài khoản**. Nhập email
thử, kiểm tra trường hợp hai mật khẩu khác nhau rồi sửa lại và bấm **Đăng ký**.
Màn hình phải quay về **Đăng nhập** và giữ email đã nhập. Sau khi đăng nhập,
kiểm tra **Cài đặt → Đăng xuất** và đăng nhập lại để xem hồ sơ đã lưu.

1. Dán tin nhắn thử, bấm **Kiểm tra nội dung**, xem mức rủi ro và bước xác minh.
   Đóng rồi mở lại app. Hồ sơ đã lưu phải hiện trong **Lịch sử**.
2. Chọn ảnh QR có liên kết HTTP. Lịch sử chỉ có thêm hồ sơ sau khi bấm
   **Xác nhận kiểm tra QR**. Kết quả cần có cảnh báo HTTP và app không mở link.
3. Mở hồ sơ cũ và chọn **Bổ sung dữ kiện**. Sao chép một tin nhắn thử trong
   app Tin nhắn, quay lại và chọn **Dán nội dung**. Thử hủy trước khi cho phép,
   rồi dán và bấm **Lưu dữ kiện**. Kiểm tra số dữ kiện tăng trong cùng hồ sơ.
   Lặp lại với cùng nội dung để kiểm tra thông báo trùng, rồi thử thêm QR
   và kiểm tra cách báo lỗi với ảnh hỏng, ảnh trống hoặc ảnh có hai mã.
4. Thử chia sẻ hướng dẫn và xóa từng hồ sơ, rồi thử xóa toàn bộ. Lặp lại
   kiểm tra nội dung khi tắt mạng với ảnh đã có sẵn trên thiết bị.

Phạm vi bản iOS này gồm tin nhắn được người dùng sao chép, QR và hồ sơ cục bộ.
iOS không cấp quyền đọc toàn bộ hộp thư cho AntiScam UTH. Message Filter
Extension có thể lọc SMS/MMS mới từ người gửi lạ nếu người dùng bật trong
Cài đặt, tách biệt với hồ sơ của ứng dụng.
