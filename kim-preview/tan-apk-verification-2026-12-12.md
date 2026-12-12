# Kiểm tra APK của Tân, ngày 12/12/2026

Nguồn: `origin/duy-tân` tại commit `31e2649`. Nhánh này rẽ từ `da28f5c`;
nhánh tích hợp của Kim trước lần ghép ở commit `e6345b6`.
Lần kiểm tra lại sau khi cập nhật toàn bộ nhánh GitHub vẫn thấy `duy-tân` ở
`31e2649`; chưa có APK mới trên nhánh này. GitHub cũng không có tag hoặc Release
cho repository này tại thời điểm kiểm tra.

## Kết quả trên APK Tân đã tải lên

| Bản | SHA-256 | Có điều phối/SQLite/Worker của Kim? | Có asset model? |
|---|---|---|---|
| `app-debug.apk` | `1cabe5bab3bab67aed7b79ad28477edda691d2358b4b27af99c0a30acea61d05` | Không | Có |
| `app-syncTest.apk` | `47e0100d2ad640572ca34c2dad5f625630fdcfefa5011318ee480d6c25520fdf` | Không | Có |
| `app-demo.apk` | `567d572f08fa00806fe7542a0cb9be45303a22a58ce86a8a2cfcb0a401a48adf` | Không; bản demo | Có |

Script `inspect-apk.py` mở APK ngay trong Git, kiểm tra DEX và asset mà không cài đặt.
Asset `android_weights.json.gz.bin` trong APK debug khớp byte với asset Hưng/Kim
`app/src/main/assets/android_weights.json.gz`. DEX của debug và syncTest có
`ModelSmsAnalyzer` và `OfficialInboxStore`, nhưng không có `KimServices`,
`SqliteCaseRepository`, `SmsAnalysisWorker`, `RiskFeed`. Vì vậy các APK này
không thể dùng để nghiệm thu luồng lưu ca và cảnh báo của Kim.

## Mã nguồn đã ghép để Tân build lại

- Giữ màn nhập tay của Kim: gửi qua `AnalysisCoordinator`, lưu hồ sơ và dùng
  model `group_cv_v1` có kết quả rủi ro bốn mức.
- Receiver ghi Job cho mọi SMS đã ghép mảnh khi người dùng bật nhận SMS. Chỉ
  ghi thêm vào **Hộp thư đồng bộ** nếu nội dung thuộc VNeID/BHXHVN và qua bộ
  lọc nguồn của Tân. Trước lần ghép, receiver trên nhánh Tân bỏ qua mọi tên gửi
  khác nên SMS lừa đảo từ nguồn khác không tạo Job.
- Giữ tính năng đồng bộ SMS cũ, thay đổi giao diện và kiểm tra model của Tân.

APK đang được lưu trong Git là bản build từ nhánh Tân trước khi ghép. Tân cần
build `debug` và `syncTest` mới từ commit tích hợp sau khi nhận mã nguồn. Chỉ
dùng APK mới đó cho bảng nghiệm thu bên dưới.
Sau khi build, chạy kiểm tra APK cục bộ; lệnh phải trả mã thoát `0`:

```powershell
python -B kim-preview/inspect-apk.py --apk app/build/outputs/apk/debug/app-debug.apk --require-kim
```

APK cũ trả lỗi `APK does not contain Kim's complete integration`.

## Sửa mã nguồn sau lần kiểm tra lại

- Tách luồng nhập SMS cũ khỏi executor của `SmsReceiver`. Một lần nhập 30 ngày
  SMS có thể kéo dài, khiến broadcast nhận tin mới phải đợi phía sau. Thao tác
  xóa hộp thư được xếp cùng luồng nhập để không bị nhập lại sau khi xóa.
- Xếp thứ tự gửi/hủy cảnh báo với xóa hồ sơ, tránh thông báo xuất hiện lại sau
  khi người dùng đã xóa hồ sơ hoặc toàn bộ dữ liệu.
- Chỉ nạp asset model khi thực sự phân tích, tránh công việc này trong lúc
  khởi tạo dịch vụ nhận SMS.

## Bảng nghiệm thu P0 trên Android

Hiện chưa chạy các ca thiết bị: môi trường này không có `adb`, JDK/Gradle trong
`PATH`, Android SDK hoặc thiết bị Android kết nối. Mỗi ô sau đang **chờ APK tích
hợp và thiết bị**; không coi kết quả kiểm tra tĩnh là kết quả chạy trên Android.
Trong bảng, **Inbox** là hộp cảnh báo rủi ro của Kim (`RiskFeed`), không phải
Hộp thư đồng bộ nguồn chính thức của Tân.

| Ca | Thao tác | Kết quả cần thấy |
|---|---|---|
| 1 | SMS mức `high`, app mở, thông báo bật | Một Job, một hồ sơ, một Inbox và một thông báo mở đúng `caseId` |
| 2 | SMS mức `high`, app ở nền, thông báo bật | Tương tự ca 1 |
| 3 | SMS mức `high`, app mở, thông báo tắt | Job, hồ sơ, Inbox vẫn có; không hiện thông báo Android |
| 4 | SMS mức `high`, app ở nền, thông báo tắt | Tương tự ca 3 |
| 5 | Giao lại cùng một sự kiện SMS | Không thêm Job/hồ sơ/Inbox |
| 6 | Hai SMS có OTP khác nhau trong cùng giây | Hai Job và hai hồ sơ riêng |
| 7 | Mở Inbox, đánh dấu đã xem rồi xóa hồ sơ | Trạng thái đã xem đổi; hồ sơ, Inbox và thông báo liên quan bị xóa |
| 8 | Cho một Job thất bại, thử lại | Thấy `FAILED`, thao tác thử lại đưa Job tới `DONE` hoặc báo lỗi có thể quan sát |
| 9 | Dán cùng dữ kiện hai lần và bổ sung dữ kiện vào hồ sơ | Không nhân bản dữ kiện; revision chỉ tăng khi có dữ kiện mới |
| 10 | So điểm/nhãn model với fixture Hưng | Kết quả instrumentation khớp fixture; xác nhận phân loại `high`/`caution`/`no_signal`/`insufficient` trên hồ sơ |

Tân build và cài bản tích hợp trên máy có Android SDK:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleSyncTest :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.uth.smsguard.test/com.uth.smsguard.analysis.ModelParityInstrumentation
```

Ghi rõ commit build, mã máy, phiên bản Android, trạng thái quyền, nguồn SMS thật
hay giả lập và kết quả từng ca. Chỉ dùng `adb emu sms send` khi thử trên emulator;
đối với thiết bị thật, dùng SMS thật hoặc quy trình thử phù hợp của Tân.
