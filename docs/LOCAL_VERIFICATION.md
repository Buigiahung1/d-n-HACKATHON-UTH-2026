# Vérification R4 locale / kiểm thử cục bộ

## Assets kiểm thử không đóng gói

Sau khi có quyền sử dụng bộ assets cục bộ, chạy từ root clone:

```powershell
.\gradlew.bat :app:testDebugUnitTest '-Puth.testAssets=E:/AntiScamUTH/zalo-app/src/main/assets'
```

Thay đường dẫn theo máy. Thuộc tính chỉ truyền tới JVM test, không thêm assets vào APK/AAB, không cần JAVA_TOOL_OPTIONS. Các đầu vào được khai báo với Gradle để thay đổi assets làm mất hiệu lực cache test. Không bỏ hoặc vô hiệu hóa test nếu thiếu tệp.

Clone công khai vẫn dùng rules nếu không có assets đóng gói. Test với thư mục riêng không chứng minh inference từ APK, không chứng minh giấy phép phân phối. Giữ nguyên model hiện tại; không tạo trọng số giả để test xanh.

## Ký và phát hành — còn thiếu

Chủ dự án dùng Android Studio → Build → Generate Signed App Bundle or APK, chọn module app và khóa release do mình quản lý. Nhập mật khẩu trực tiếp trên máy, không trong chat, Git hay dòng lệnh được ghi log. Không dùng debug key cho bản phân phối. Nếu chưa có khóa, quyết định quyền sở hữu/backup khóa trước khi tạo; agent không tạo thay.

Sau khi ký: kiểm bằng apksigner verify --verbose --print-certs cho APK và jarsigner -verify cho AAB. So chứng thư với bản đang cài trước install -r. Khác chứng thư hoặc versionCode thấp hơn thì dừng; không gỡ app/clear data. Khóa upload Play không nhất thiết là khóa app signing của APK do Play phát hành.

Chưa đủ quyền phân phối assets, chưa có đánh giá Zalo độc lập, chưa nghiệm thu nền/khóa/reboot. Không công bố Release/Play chỉ vì build hoặc unit test đạt.
