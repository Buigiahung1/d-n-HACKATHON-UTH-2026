# AntiScam UTH trên iPhone

App SwiftUI dùng lõi Kotlin trong `shared/` cho kiểm tra nội dung và QR đã
xác nhận, lưu hồ sơ, chống trùng và tổng hợp rủi ro. Model đóng gói ngoại tuyến
từ `model/group_cv_v1/android_weights.json.gz`. Vision chỉ đọc ảnh người dùng
chọn. Hồ sơ iOS giữ dữ kiện đã che trên điện thoại, khóa HMAC nằm trong Keychain.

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
trong bundle. Xcode truyền `-PiosBuild=true` cho Gradle, dùng Kotlin 2.4.21
cho Xcode 26.4 và tải project Gradle chỉ gồm module `shared`. Lệnh Android
dùng Gradle và Kotlin 2.0.21 như cấu hình của app hiện tại.

## Nghiệm thu trên iPhone

1. Dán tin nhắn thử, bấm **Kiểm tra nội dung**, xem mức rủi ro và bước xác minh.
   Đóng rồi mở lại app. Hồ sơ đã lưu phải hiện trong **Lịch sử**.
2. Chọn ảnh QR có liên kết HTTP. Lịch sử chỉ có thêm hồ sơ sau khi bấm
   **Xác nhận kiểm tra QR**. Kết quả cần có cảnh báo HTTP và app không mở link.
3. Mở hồ sơ cũ, chọn **Bổ sung dữ kiện**, xác nhận QR. Lặp lại với cùng ảnh,
   kiểm tra không có dữ kiện trùng. Thử ảnh hỏng, ảnh trống và ảnh có hai mã.
4. Thử chia sẻ hướng dẫn và xóa từng hồ sơ, rồi thử xóa toàn bộ. Lặp lại
   kiểm tra nội dung khi tắt mạng với ảnh đã có sẵn trên thiết bị.

Phạm vi bản iOS này gồm nhập thủ công, QR từ ảnh và hồ sơ cục bộ. Lọc SMS
qua Message Filter Extension và phát hành TestFlight là các mốc tiếp theo.
