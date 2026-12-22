# Vérification R4 locale / kiểm thử cục bộ

## Assets kiểm thử không đóng gói

Sau khi có quyền sử dụng bộ assets cục bộ, chạy từ root clone:

```powershell
.\gradlew.bat :app:testDebugUnitTest '-Puth.testAssets=E:/AntiScamUTH/zalo-app/src/main/assets'
```

Thay đường dẫn theo máy. Thuộc tính chỉ truyền tới JVM test, không thêm assets vào APK/AAB, không cần JAVA_TOOL_OPTIONS. Các đầu vào được khai báo với Gradle để thay đổi assets làm mất hiệu lực cache test. Không bỏ hoặc vô hiệu hóa test nếu thiếu tệp.

Clone công khai vẫn dùng rules nếu không có assets đóng gói. Test với thư mục riêng không chứng minh inference từ APK, không chứng minh giấy phép phân phối. Giữ nguyên model hiện tại; không tạo trọng số giả để test xanh.

## Instrumentation — chỉ trên AVD riêng

Dùng APK debug nội bộ đã chứa model được phép dùng để kiểm thử và APK instrumentation cùng chứng thư debug. Kiểm tra chứng thư bằng `apksigner` trước khi cài; không gỡ bản cũ hoặc xóa dữ liệu. Trên AVD sạch, bài test tạo phiên qua luồng đăng ký bí danh giả rồi đăng xuất; không thay phiên đang hoạt động. Không cài APK instrumentation lên máy cá nhân.

```powershell
# Thay emulator-5588 bằng ID AVD riêng từ adb devices.
adb -s emulator-5588 shell am instrument -w com.uth.smsguard.zaloprotect.field.debug.test/qa.uth.DeviceCheck
```

Để chạy thêm luồng callback Zalo mô phỏng, cấp quyền truy cập thông báo trên AVD, tắt nút bảo vệ Zalo trong app trước khi chạy, và cấp quyền đăng thông báo trên Android 13 trở lên. Thêm `-e synthetic true` sau `-w`. Kiểm tra `INSTRUMENTATION_RESULT: result=PASS` và `INSTRUMENTATION_CODE: -1`; mã thoát của `adb` một mình không chứng minh test qua. Ca mô phỏng không thay thế nghiệm thu Zalo thật trên điện thoại.

## Ký và phát hành — còn thiếu

Chủ dự án dùng Android Studio → Build → Generate Signed App Bundle or APK, chọn module app và khóa release do mình quản lý. Nhập mật khẩu trực tiếp trên máy, không trong chat, Git hay dòng lệnh được ghi log. Không dùng debug key cho bản phân phối. Nếu chưa có khóa, quyết định quyền sở hữu/backup khóa trước khi tạo; agent không tạo thay.

Sau khi ký: kiểm bằng apksigner verify --verbose --print-certs cho APK và jarsigner -verify cho AAB. So chứng thư với bản đang cài trước install -r. Khác chứng thư hoặc versionCode thấp hơn thì dừng; không gỡ app/clear data. Khóa upload Play không nhất thiết là khóa app signing của APK do Play phát hành.

Chưa đủ quyền phân phối assets, chưa có đánh giá Zalo độc lập, chưa nghiệm thu nền/khóa/reboot. Không công bố Release/Play chỉ vì build hoặc unit test đạt.
