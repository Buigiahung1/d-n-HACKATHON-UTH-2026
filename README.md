# SMS Guard

Ứng dụng Android Kotlin và Jetpack Compose của nhóm PhanTom UTH. Nhánh tích hợp
ghép khung tiếp nhận SMS của Tân với điều phối, model và SQLite của Kim.

APK đang lưu trong Git được build từ nhánh `duy-tân`, trước khi ghép
phần Kim. Để kiểm tra ca rủi ro, hãy build APK mới từ nhánh tích hợp. Xem
`kim-preview/tan-apk-verification-2026-12-12.md` để biết kết quả kiểm tra APK và
bảng nghiệm thu Android cần chạy.

## Build và cài thử

Cần JDK 17, Android SDK Platform 35 và SDK Build Tools 34.0.0. Cấu hình SDK bằng
Android Studio hoặc đặt `ANDROID_HOME`. Chạy các lệnh từ thư mục dự án trên PowerShell.

**SMS Guard Demo** mô phỏng đồng bộ và phân tích nội dung người dùng nhập. APK demo được
ký để cài thử và không khai báo quyền đọc, nhận SMS hoặc quyền thông báo. Mở
**Hộp thư đồng bộ → Bật đồng bộ mẫu → Giả lập tin mới** để trình diễn lọc tin mẫu.
Mở **Kiểm tra tin nhắn** từ hộp thư, dán nội dung và chạm **Kiểm tra** để xem kết quả
trong hội thoại. Nội dung được giữ trong bộ nhớ của phiên mở ứng dụng.

```powershell
.\gradlew.bat :app:assembleDemo
adb install -r app/build/outputs/apk/demo/app-demo.apk
```

Bản debug là **SMS Guard**. Bản **SMS Guard Test** chạy cùng luồng nhận SMS và thông
báo, dùng mã ứng dụng riêng `com.uth.smsguard.synctest`. Mỗi bản giữ hộp thư trong
kho riêng của app trên thiết bị đang dùng. Người thử bật riêng hai nguồn trong
**Hộp thư đồng bộ** sau khi cài.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:testSyncTestUnitTest :app:assembleDebug :app:assembleSyncTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/syncTest/app-syncTest.apk
```

Google Play Protect có thể chặn cài các APK có đồng bộ qua ứng dụng nhắn tin
vì quyền SMS và truy cập thông báo.

Trên Windows, chạy build từ đường dẫn không dấu nếu Android Gradle Plugin hoặc
AAPT2 báo lỗi khi mở thư mục dự án.

Màn hình nhập tay của bản chính và bản Test đi qua Điều phối của Kim, dùng bộ
model `group_cv_v1` với preprocessing `1.1.0` và ngưỡng `0.30`. Bản Demo nhập tay
vẫn dùng quy tắc mẫu. Có thể bật tự động trên ứng dụng và gửi một tin nhắn giả
lập đến Android Emulator sau khi build APK tích hợp.

```powershell
adb emu sms send 0900000000 "Ma thu: 246810. Vui long xac minh tai https://verify.example"
```

## Bot Zalo AntiScam UTH

Quản lý bot trong dashboard ở `zalo-integration/AntiScamUTH-Zalo`. Dùng Python có Torch CPU và NumPy, cài connector theo [hướng dẫn Zalo](zalo-integration/AntiScamUTH-Zalo/DEMO_ZALO.md) và chạy `python web_ui.py`. Sau khi nâng cấp từ bản demo, build lại cả `controlplane` và `cp-worker` theo README của dashboard nếu máy đang dùng binary cũ.

1. Đăng nhập dashboard, tạo bot Zalo và vào **Cài đặt AntiScam UTH** trong trang bot. Bật **Phân tích tin nhắn bằng AntiScam UTH** và **Bật/tắt AI trả lời**, rồi lưu.
2. Chọn **Bật & đăng nhập** → **Mã QR (Zalo cá nhân)**. Quét QR bằng Zalo trên điện thoại và xác nhận kết nối.
3. Dùng tài khoản Zalo thứ hai gửi tin kiểm thử vào chat riêng với bot. Cảnh báo được gửi vào chat đó và có thể xem trong **Hội thoại**. Dùng tài khoản Zalo dành riêng cho bot khi bật trả lời tự động.

Để mở dashboard từ thiết bị khác, triển khai frontend và backend dashboard cùng origin HTTPS và đặt `CONTROL_PLANE_PUBLIC_ORIGIN` bằng origin đó. Giữ cổng worker và thư mục phiên đăng nhập ở máy chủ. Cấu hình cùng origin ở các lối vào sau đây:

| Lối vào | Cấu hình |
| ------- | -------- |
| Android | Build với `-PuthZaloDashboardOrigin=https://bot.example.org`. Đăng nhập AntiScam UTH bằng tài khoản dashboard rồi vào **Cài đặt → Bot Zalo AntiScam UTH**. Hai màn hình dùng chung phiên. |
| iOS / PWA | Điền origin vào thẻ meta `uth-zalo-dashboard-origin` trong `ios/index.html` trước khi đóng gói. Bản iOS mở trang quản lý trong app, còn PWA điều hướng bằng trình duyệt. |
| Web Python | Đặt biến môi trường `UTH_ZALO_DASHBOARD_ORIGIN` trước khi chạy server. |

Android hiển thị mức rủi ro và thời điểm trả lời của các kết quả Zalo gần đây trong **Cảnh báo** và **Lịch sử** khi đăng nhập và kết nối máy chủ. Các mục này mở phần quản lý Zalo để xem hội thoại. Nội dung tin nhắn không được sao chép vào kho SMS/QR của điện thoại.

Để bật tự khôi phục, vào **Cài đặt → Email khôi phục** trên Android, thêm địa chỉ email và bấm liên kết xác minh gửi vào hộp thư. Quản trị viên cần cấu hình SMTP trong dashboard hoặc theo `.env.example` trước. Sau khi email đã được xác minh, nút **Quên mật khẩu?** gửi liên kết dùng một lần. Nếu tài khoản chưa có email đã xác minh, dùng chức năng đặt lại mật khẩu của quản trị viên. Với bản localhost, mở liên kết email trên chính máy chạy dashboard.

Để thử trên Android qua USB, chạy dashboard trên máy tính ở cổng `3001` và dùng APK debug chưa cấu hình HTTPS. Sau khi bật gỡ lỗi USB và xác nhận kết nối trên điện thoại, chạy `adb reverse tcp:3001 tcp:3001`. Dùng tài khoản đã tạo trên chính dashboard cổng `3001` để đăng nhập một lần trong app. Nút **Quên mật khẩu?** sử dụng quy trình đặt lại mật khẩu của dashboard. Để cấp phiên Zalo, quét QR bằng Zalo trên thiết bị khác khi mã đang hiển thị trong app, hoặc hiển thị cùng mã trong dashboard trên máy tính rồi dùng điện thoại quét.

## Hộp thư đồng bộ trên thiết bị Android

Trong SMS Guard hoặc SMS Guard Test, mở **Hộp thư đồng bộ → Đồng bộ → Bật đồng bộ SMS cũ**
và cấp quyền đọc SMS. Khi mở hoặc quay lại hộp thư, ứng dụng tự đọc toàn bộ SMS đến còn
trong hộp thư Android trên chính thiết bị, kể cả tin cá nhân, spam và tin cũ hơn 30 ngày.
Trong phần cài đặt đồng bộ, **Đồng bộ lại lịch sử** hiển thị số tin và ngày của tin cũ nhất
mà Android trả về. Chức năng hoạt động ngoại tuyến. Sau khi cập nhật từ bản lọc theo người
gửi, người dùng bật lại tính năng một lần để đồng ý với phạm vi đầy đủ.
Hộp thư có các bộ lọc **Tất cả**, **Cơ quan nhà nước** và **Nghi spam**. Chạm vào một tin để
xem nội dung đã che thông tin nhạy cảm, người gửi và ngày nhận. Nhãn **Nghi spam** dùng
mô hình trên máy và dấu hiệu quảng cáo. Nhãn **Cơ quan nhà nước** áp dụng cho thông báo
từ ứng dụng chính thức đã khai báo và SMS khớp bộ lọc VNeID hoặc BHXHVN.
Quyền đọc SMS phụ thuộc vào Android và trình cài đặt. SMS lưu bởi các bản trước khi có chức
năng nhập có thể xuất hiện thêm một bản sao ở lần đồng bộ đầu do khóa lưu khác nhau.
Để theo dõi tin mới, mở **Hộp thư đồng bộ → Đồng bộ** và bật từng nguồn.

- **SMS mới ở nền** được phần Kim ghi Job và phân tích rủi ro. Hộp thư đồng bộ
  chỉ thêm tin mới khớp tên gửi `VNeID` hoặc `BHXHVN` và loại đường dẫn sai miền.
  Bản sao SMS trong hộp thư này hiển thị nhãn **Chưa xác thực nguồn**.
  [Định danh VNeID](https://conganthanhhoa.gov.vn/tin-tuc-su-kien/tin-an-ninh-trat-tu/tin-antt-trong-tinh/huong-dan-cong-dan-nhan-biet-cau-truc-tin-nhan-sms-kich-hoat-tai-khoan-dinh-danh-dien-tu-su-dung-ung-dung-cong-dan-so-qu.html)
  [Định danh BHXHVN](https://mst.gov.vn/cuc-attt-tiep-tuc-canh-bao-tin-nhan-mao-danh-quy-bao-hiem-that-nghiep-197151174.htm)
- **Thông báo ứng dụng** nhận thông báo mới từ gói VNeID và VssID khi Android
  ghi nhận ứng dụng nguồn được cài qua Google Play. Hộp thư bỏ qua thông báo
  tổng hợp của nhóm để tránh nhân đôi. Android không cung cấp lại thông báo cũ đã xóa.
  [VNeID trên Google Play](https://play.google.com/store/apps/details?gl=vn&hl=vi&id=com.vnid)
  [VssID trên Google Play](https://play.google.com/store/apps/details?hl=vi&id=com.bhxhapp)
- **Dữ liệu** lưu trong cơ sở dữ liệu riêng của app tối đa 30 ngày kể từ lúc ghi bản sao. Nội dung bảo
  mật, đường dẫn và một số số định danh được che trước khi lưu. Tùy chọn
  **Xóa hộp thư đồng bộ** xóa bản sao trong SMS Guard và tắt đồng bộ SMS cũ.

Google Play Protect có thể chặn APK đồng bộ khi cài qua ứng dụng nhắn tin vì bản
này sử dụng quyền SMS và quyền truy cập thông báo.
[Hướng dẫn của Google Play Protect](https://developers.google.com/android/play-protect/warning-dev-guidance#app_blocked_to_protect_your_device)

Ở Việt Nam, iOS không cung cấp cho SMS Guard quyền nhận SMS và đọc thông báo từ VNeID
hoặc VssID tương đương Android. API lọc SMS giới hạn dữ liệu trong phần mở rộng và API
thông báo trả về thông báo của chính ứng dụng.
[Lọc SMS trên iOS](https://developer.apple.com/documentation/identitylookup/sms-and-mms-message-filtering)
[Thông báo đã nhận trên iOS](https://developer.apple.com/documentation/usernotifications/unusernotificationcenter/getdeliverednotifications%28completionhandler%3A%29)

## Hợp đồng tiếp nhận SMS và điều phối

- `SmsGuardApplication.createSmsIngestion()` trả về `KimServices`. Receiver gọi
  `recordJob(event)` trên luồng nền và chỉ hoàn tất broadcast sau khi hàm trả về.
  Hàm này ghi Job bền vững trước khi xếp lịch WorkManager.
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
2. Gửi tin nhiều mảnh và hai OTP giả trong cùng giây.
   Đối chiếu nội dung đã ghép, timestamp nguồn và hai Job riêng. Giao lại cùng
   một sự kiện để kiểm tra khóa và số lượt phân tích.
3. Gửi SMS mức `high` khi app mở hoặc ở nền, mỗi trường hợp thử cả khi bật và
   tắt thông báo. Cả bốn ca phải có hồ sơ và Inbox. Hai ca được phép mới hiện
   thông báo Android. Chạm để kiểm tra đúng `case_id`, rồi xóa để thử hủy thông báo.
4. Ghi mẫu máy, phiên bản Android, trạng thái quyền, loại bản build, SMS thật
   hay giả lập và kết quả thực tế. Dùng APK được build từ nhánh tích hợp để
   kiểm tra phần Điều phối và hồ sơ.

## Kết quả build đã xác minh

- Gradle 8.7 và JDK 17 đã build ba bản `debug`, `syncTest` và `demo` từ bản sao dự án
  ở đường dẫn không dấu trên Windows.
- Bản chính và bản Test đều đạt 18 kiểm thử JVM. Hai APK đã được xác minh chữ ký
  và manifest có mã ứng dụng riêng. Cả hai hỗ trợ Android 8.0 trở lên.
- APK demo tại `app/build/outputs/apk/demo/app-demo.apk` đã được xác minh chữ ký v2
  và kiểm tra manifest. Bản này mở `DemoActivity` và không đăng ký bộ nhận SMS.
- ADB chưa phát hiện thiết bị kết nối để nghiệm thu việc nhận tin trực tiếp.

## Đối chiếu model Android

Bundle gzip được giữ nguyên byte trong asset `android_weights.json.gz.bin`.
Đuôi `.bin` giữ AAPT khỏi tự giải nén tệp khi đóng gói.

APK instrumentation đọc bốn fixture của Python và so văn bản sau chuẩn hóa,
nhãn, cùng xác suất với dung sai tuyệt đối `1e-9`. Kết quả cũng ghi thời gian
tải, thời gian suy luận trung bình trên fixture và chênh lệch Java heap.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.uth.smsguard.test/com.uth.smsguard.analysis.ModelParityInstrumentation
```
