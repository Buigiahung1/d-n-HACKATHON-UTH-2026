# Cài đặt và kiểm thử bảo mật R4

## Cài bản tự build

Từ thư mục clone, hoàn thành [bước build](../README.md#5-build-và-kiểm-thử). Dùng JDK 17, thêm platform-tools và build-tools/35.0.0 của SDK vào PATH. Không tải APK từ người lạ. Các lệnh PowerShell dưới đây dùng AVD riêng, đổi ID theo adb devices.

~~~powershell
adb devices
$id = "emulator-5554"
$apk = "zalo-app/build/outputs/apk/debug/app-debug.apk"
Get-FileHash $apk -Algorithm SHA256
apksigner verify --verbose --print-certs $apk
adb -s $id shell pm path com.uth.smsguard.zaloprotect.field.debug
~~~

Nếu chưa cài, dùng lệnh cài bên dưới. Nếu đã có, chỉ cập nhật khi đã xác minh đúng ứng dụng, cùng chứng thư, versionCode không thấp hơn và không làm mất bộ model nội bộ. Dừng nếu khác khóa; không gỡ hoặc xóa dữ liệu để ép cập nhật.

~~~powershell
adb -s $id install -r $apk
adb -s $id shell am start -W -n com.uth.smsguard.zaloprotect.field.debug/com.uth.smsguard.MainActivity
~~~

Đăng ký bí danh thử và mật khẩu riêng trên máy. Mở SMS → Kiểm tra nguy cơ với tin giả, không cần quyền hộp thư. Muốn kiểm tra Zalo tự động, bật bảo vệ, cấp quyền đọc thông báo và quyền phát cảnh báo. Chỉ thử trên máy của mình, không cấp quyền nhạy cảm cho APK chưa kiểm chứng.

## Quy trình kiểm thử bảo mật

| Kiểm tra | Cách thử trên môi trường riêng | Điều kiện đạt |
|---|---|---|
| Phiên | Đăng nhập sai, đúng, mở lại, đăng xuất rồi chia sẻ văn bản | Sai bị từ chối; sau đăng xuất phải đăng nhập lại, bảo vệ tắt |
| Dữ liệu đầu vào | SEND, PROCESS_TEXT, dán SMS với chữ số giả; sửa tin, chuyển tab | Che số, kết quả cũ biến mất, không mở URL hoặc URI trong tin |
| Nguồn thông báo | Chạy DeviceCheck với thông báo giả khác gói, trùng, thiếu tên | Không xử lý nguồn khác, không phát lặp, không suy danh tính |
| Quyền | Từ chối quyền SMS, tắt quyền listener rồi thử lại | Dán vẫn dùng được; không đồng bộ khi thiếu quyền; giao diện báo mất quyền |
| Lưu trữ và log | Dùng chuỗi đánh dấu giả, kiểm log riêng tiến trình, dữ liệu ứng dụng và tệp xuất trên AVD | Không có nội dung/tên/mật khẩu trong log và báo cáo; không lưu tin thô |
| Mạng | Tắt cập nhật tin, ngắt mạng và kiểm tra lại; quan sát lưu lượng ứng dụng khi kết nối | Phân tích tại máy; không chuyển văn bản ra ngoài, tin tức cần đồng ý |
| Bản phát hành | So manifest debug/release, kiểm chữ ký và danh sách tệp Git | Release không có quyền đọc SMS. Không có khóa, bí mật, tin cá nhân hoặc model hạn chế |

Đây là quy trình cần kiểm tra, không phải chứng nhận đã đạt. Ghi commit, biến thể, API/ABI, số ca và lỗi; không ghi tin, tên, số máy hay thông tin đăng nhập. Trước khi đưa lên Git chạy git diff --cached --check và rà từng tệp. Xem [chính sách SMS](SMS_POLICY.md).

## Instrumentation có model — chỉ trên AVD dùng cho kiểm thử

Đóng gói đủ năm tài nguyên có quyền sử dụng theo README trước khi build. Thiết lập AVD ranchu/goldfish, cấp quyền thông báo và listener cho bản debug. Không dùng máy cá nhân: runner có thể tạo tài khoản thử và thay đổi trạng thái bảo vệ.

~~~powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb -s $id install -r $apk
adb -s $id install -r zalo-app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $id shell am instrument -w -e synthetic true com.uth.smsguard.zaloprotect.field.debug.test/qa.uth.DeviceCheck
~~~

Yêu cầu result=PASS và INSTRUMENTATION_CODE: -1, không chỉ dựa vào mã thoát adb. Ca giả không thay thế kiểm thử Zalo thật. Đối chiếu số nhận, đọc, xét, gửi hệ thống khi app mở/nền/khóa và sau khởi động lại. Tách trường hợp không có thông báo khỏi lỗi phân loại.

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
