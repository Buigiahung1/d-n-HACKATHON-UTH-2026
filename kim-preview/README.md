# Kotlin cho luồng nhập tay của Kim

Mã nguồn contract và điều phối nằm trong `src/main/kotlin`. App Android nạp trực tiếp source set này. Các file trong `demo` phục vụ bản xem trước của Hào.

## Tích hợp Android hiện tại

`app` dùng `kim-preview/src/main/kotlin` làm source set. `SmsGuardApplication.kimServices` tạo SQLite, scorer từ asset, điều phối và hàng đợi SMS. Màn hình nhập tay gọi `AnalysisCoordinator`; SMS được ghi Job trước khi WorkManager phân tích. Bản tích hợp dùng SQLiteOpenHelper theo lựa chọn Room / SQLite của nhóm. Package `uth.antiscam` là package chung của contract, còn code phụ thuộc Android nằm dưới `com.uth.smsguard.kim`.

Pipeline train/đánh giá của Hưng nằm trong `model/` ở nhánh tích hợp. Bản
`test.csv` đã khóa chỉ được chép tạm vào `model/data/processed/` sau khi khớp
SHA-256 trong `split_manifest.json`; không đưa file test lên Git. Kết quả cuối
được lưu tại `model/group_cv_v1/test_evaluation.md`.

Bộ instrumentation Android hiện chạy cả đối chiếu model, năm kịch bản SQLite/Job
của Kim và migration hộp thư v1 của Tân. Trên máy có Android SDK, build và cài
hai APK test rồi chạy:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.uth.smsguard.test/com.uth.smsguard.analysis.ModelParityInstrumentation
```

Kết quả phải có `fixtures_passed=4`, `kim_storage_scenarios_passed=5` và
`inbox_migration_passed=true`. Việc nhận SMS/thông báo thật vẫn cần thử trên máy.

### API cho giao diện của Hào

Gọi qua `(application as SmsGuardApplication).kimServices` trong ViewModel. Các `Flow` dưới đây phát giá trị đầu tiên khi bắt đầu thu thập và phát lại khi SQLite thay đổi. Thu thập bằng `collectAsStateWithLifecycle()` trong Compose.

```kotlin
fun observeHistory(): Flow<List<CaseSummary>>
fun observeInbox(): Flow<List<InboxEntry>>
fun observeCase(caseId: String): Flow<CaseFile?>
fun observeJobs(): Flow<List<JobStatus>>
fun observeJob(eventKey: String): Flow<JobStatus?>
suspend fun markInboxSeen(caseId: String): Boolean
suspend fun retryFailedJob(eventKey: String): Boolean
suspend fun deleteCase(caseId: String): Boolean
suspend fun deleteAll()
```

`CaseSummary` và `InboxEntry` chỉ chứa nội dung cần thiết cho danh sách. Đọc `CaseFile` để mở chi tiết. `JobStatus` chứa trạng thái `QUEUED`, `RUNNING`, `RETRY`, `FAILED`, `DONE`, số lượt và `caseId` khi đã hoàn tất. `RiskFeedViewModel.kt` thu thập các luồng trong `viewModelScope`; `RiskFeed.kt` là màn mẫu quan sát ViewModel. Việc ghi dữ kiện mới vẫn đi qua `AnalysisCoordinator.submit()`.

File `app/src/main/assets/android_weights.json.gz` được lấy từ commit `ef054cef` của Hưng. `ModelTextPreprocessor` port spec `1.1.0`. `ModelAnalyzer` dùng xác suất model và các đoạn trích thực có trong bản đã che để tạo `AnalysisResult`. Khi model không tải hoặc không suy luận được, `RuleFallbackAnalyzer` trả kết quả với `engineVersion=rules-v1`.

Kiểm tra độc lập scorer và preprocessing trên bốn fixture đã khóa bằng `check-model-parity.ps1`. Cần JDK, trình biên dịch Kotlin và JAR `org.json` trong thư mục tạm. Các fixture đã khớp văn bản, xác suất trong sai số `0,0001` và nhãn tại ngưỡng `0,30`.

```powershell
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\kim-preview\check-model-parity.ps1 `
  -JdkBin 'C:\tools\jdk-21\bin' `
  -KotlinBin 'C:\tools\kotlinc\bin' `
  -JsonJar 'C:\tools\json-20240303.jar'
```

## Chạy kiểm tra trên Windows

Có thể dùng [JDK 21](https://learn.microsoft.com/en-us/java/openjdk/download) và [trình biên dịch Kotlin dòng lệnh](https://kotlinlang.org/docs/command-line.html). Sau khi thêm hai thư mục `bin` vào `PATH`, mở PowerShell mới và chạy từ thư mục gốc của repo.

```powershell
java -version
kotlinc -version
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\kim-preview\test-preview.ps1
```

Với bản ZIP giải nén, có thể truyền trực tiếp hai thư mục `bin` vào lệnh.

```powershell
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\kim-preview\test-preview.ps1 -JdkBin 'C:\tools\jdk-21\bin' -KotlinBin 'C:\tools\kotlinc\bin'
```

Khi đạt, terminal in `All kim-preview checks passed.` Bài kiểm tra JVM chạy bốn mẫu rủi ro, đọc lại hồ sơ, từ chối đầu vào rỗng, bổ sung dữ kiện, dán trùng và giữ kết quả cũ khi revision đã thay đổi. Bài kiểm tra cũng xác nhận dữ liệu ngoài bộ mẫu được che và hai nguồn SMS, QR chưa nhận xử lý. APK, Room, BroadcastReceiver, WorkManager và model thật sẽ được kiểm tra sau khi nối vào app.

## Nối màn hình của Hào

Giữ một instance `DemoAnalysis` cho cả màn hình kiểm tra và chi tiết. Hàm sau có thể gọi từ coroutine của ViewModel.

```kotlin
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.demo.DemoAnalysis
import uth.antiscam.demo.DemoSamples

suspend fun openSample(demo: DemoAnalysis) {
    when (val result = demo.coordinator.submit(SubmitRequest(Source.MANUAL, DemoSamples.HIGH))) {
        is SubmitResult.Completed -> {
            val caseFile = demo.repository.getCase(result.caseId)
            // Đưa caseFile vào trạng thái màn hình chi tiết.
        }
        is SubmitResult.Rejected -> {
            // Đưa result.error vào trạng thái lỗi của màn hình.
        }
        is SubmitResult.Queued -> Unit // Dành cho SMS khi có hàng đợi bền vững.
    }
}
```

| Đầu vào | Kết quả mẫu |
|---|---|
| `DemoSamples.HIGH` | `high`, có đoạn trích và hướng dẫn xác minh |
| `DemoSamples.CAUTION` | `caution` |
| `DemoSamples.NO_SIGNAL` | `no_signal` |
| `DemoSamples.INSUFFICIENT` | `insufficient` |
| `DemoSamples.EMPTY` | `Rejected(EMPTY_PAYLOAD)` |

Để bổ sung dữ kiện, truyền `caseId` và `expectedRevision` của hồ sơ đang mở vào `SubmitRequest`. Khi có bản cập nhật song song, Điều phối dùng bản hiện tại để tổng hợp. Dán trùng trong cùng hồ sơ giữ nguyên revision. Nếu thử nội dung ngoài bộ mẫu, demo che toàn bộ và trả `insufficient`. Kho dữ liệu demo chỉ tồn tại trong bộ nhớ.

## Nối các module thật

- Hưng triển khai `Analyzer` và phép chuẩn hóa/che qua `TextPreprocessor`. `AnalysisCoordinator` gọi analyzer với đúng bản đã che dùng để lưu. Hàm tạo HMAC của bản tích hợp cần dùng khóa riêng của bản cài.
- Kim thay `InMemoryCaseRepository` bằng Room. `updateCase()` cần đọc và ghi trong cùng transaction. Khi nối SMS, chỉ trả `Queued` sau khi ghi Job bền vững. Phiên bản này trả `UNSUPPORTED_SOURCE` cho SMS và QR.
- Hào dùng `Risk.code` để ánh xạ bốn giá trị rủi ro và xử lý `SubmitResult.Rejected` ở trạng thái lỗi của màn hình.
