# SMS Guard

Ứng dụng Android Kotlin và Jetpack Compose của nhóm PhanTom UTH. Nhánh
`feature/android-sms` cung cấp khung app, quyền Android, tiếp nhận SMS và thông báo hệ thống.

## Build và cài thử

Cần JDK 17, Android SDK Platform 35 và SDK Build Tools 34.0.0. Cấu hình SDK bằng
Android Studio hoặc đặt `ANDROID_HOME`. Chạy các lệnh sau từ thư mục dự án trên PowerShell.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.uth.smsguard/.MainActivity
```

Trên Windows, chạy build từ đường dẫn không dấu nếu Android Gradle Plugin hoặc
AAPT2 báo lỗi khi mở thư mục dự án.

Phần nhập thủ công chạy ngay bằng bộ quy tắc mẫu. Sau khi nối Điều phối, có thể bật
tự động trên ứng dụng và gửi một tin nhắn giả lập đến Android Emulator.

```powershell
adb emu sms send 0900000000 "Ma thu: 246810. Vui long xac minh tai https://verify.example"
```

## Bàn giao cho Kim

- Nối `SmsGuardApplication.createSmsIngestion()` với `SmsIngestion`. Tạo adapter
  nhẹ ở điểm khởi động app và gọi đoạn ghi Job ngắn của Điều phối trong
  `recordJob(event)`. Receiver gọi trên luồng nền và chỉ hoàn tất broadcast sau
  khi hàm trả về. Adapter phải đợi ghi Job thành công hoặc tìm thấy Job đã có.
- `SmsEvent` giữ nguyên nội dung, người gửi và timestamp của mảnh đầu tiên theo
  đúng thứ tự. `SmsMetadata` có subscription ID, chỉ số khe SIM, format và mã
  ghép nếu lấy được. Dùng subscription ID trước, rồi đến chỉ số khe nếu thiếu
  subscription. Với 3GPP2, lấy thứ tự từ Android và để trống mã ghép.
- Dùng dữ kiện gốc trong bộ nhớ để tính khóa sự kiện trước khi che. Chỉ lưu dữ
  kiện đã che trong Job và chỉ truyền mã Job sang Worker.
- Sau khi commit mục Inbox cho SMS mức `high`, gọi
  `notificationHelper.postCommittedHighRiskSms(caseId)`. Giá trị `false` nghĩa
  là đang bị chặn tại thời điểm gửi. Khi xóa hồ sơ gọi `cancel(caseId)`, khi
  xóa toàn bộ gọi `cancelAllSmsAlerts()` sau khi chặn các lượt gửi cũ.

Sự kiện mô phỏng dưới đây dùng để đối chiếu hợp đồng.

```kotlin
SmsEvent(
    body = "Mã thử: 246810",
    sender = "BANK-DEMO",
    timestampMillis = 1_765_000_000_000L,
    metadata = SmsMetadata(
        subscriptionId = 2,
        simSlotIndex = 1,
        format = "3gpp",
        concatReference = 73,
        concatReferenceBits = 8,
        segmentCount = 2,
    ),
)
```

## Bàn giao cho Hào

- Quan sát `MainActivity.permissionController.state`. Trạng thái được đọc lại
  khi app trở về foreground và sau mỗi yêu cầu quyền. Bốn giá trị gồm
  `OFF`, `SMS_PERMISSION_REQUIRED`, `NOTIFICATIONS_LIMITED` và `ACTIVE`.
- Hiện giải thích trước, sau đó gọi `setAutoEnabled(true)` và
  `requestSmsPermission()`. Có thể gọi `openAppSettings()` nếu Android đã
  ngừng hiện hộp thoại quyền. Quyền thông báo có luồng riêng qua
  `requestNotificationPermission()` và `openNotificationSettings()`.
- Quan sát `MainActivity.notificationCaseId` để mở màn hình hồ sơ tương ứng.
  Sau khi xử lý, gọi `consumeNotificationCase(caseId)`. Màn hình khung hiện mã
  được nhận để kiểm tra việc chuyển hướng trước khi có phần giao diện hồ sơ.

## Kiểm tra trên Android

1. Cài mới và nhập tay khi tự động đang tắt. Bật tự động, từ chối quyền SMS,
   cấp lại rồi thu hồi trong Cài đặt. Quay lại app và kiểm tra trạng thái cùng ô nhập tay.
2. Sau khi nối Điều phối, gửi tin nhiều mảnh và hai OTP giả trong cùng giây.
   Đối chiếu nội dung đã ghép, timestamp nguồn và hai Job riêng. Giao lại cùng
   một sự kiện để kiểm tra khóa và số lượt phân tích.
3. Gửi SMS mức `high` khi app mở hoặc ở nền, mỗi trường hợp thử cả khi bật và
   tắt thông báo. Cả bốn ca phải có hồ sơ và Inbox. Hai ca được phép mới hiện
   thông báo Android. Chạm để kiểm tra đúng `case_id`, rồi xóa để thử hủy thông báo.
4. Ghi mẫu máy, phiên bản Android, trạng thái quyền, loại bản build, SMS thật
   hay giả lập và kết quả thực tế. Bản khung chờ Điều phối của Kim và điều hướng
   hồ sơ của Hào để chạy các bước tích hợp.

## Kết quả build đã xác minh

- Gradle 8.7 và JDK 17 đã chạy thành công `:app:testDebugUnitTest :app:assembleDebug`
  từ bản sao dự án ở đường dẫn không dấu trên Windows.
- 13 kiểm thử JVM đạt. APK debug được xác minh chữ ký v2, có điểm khởi động
  `com.uth.smsguard.MainActivity` và hỗ trợ Android 8.0 trở lên.
- APK đặt tại `app/build/outputs/apk/debug/app-debug.apk`. ADB chưa thấy thiết bị
  hoặc máy ảo kết nối, nên chưa chạy checklist trên Android.
