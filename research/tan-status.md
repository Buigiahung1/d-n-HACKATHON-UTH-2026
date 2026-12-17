## 17/12 · V8 · DONE giả lập, BLOCKED thiết bị thật
[Debug](../release/UTH-3.0-v8/AntiScamUTH-debug.apk) và [Demo](../release/UTH-3.0-v8/AntiScamUTH-demo.apk) che số mẫu; ký v2, cài và mở trên AVD API 35. Debug kiểm tra health qua ADB reverse tới Core. [Unit 23/23](../.gradle-local/v8-output/app/reports/tests/testDebugUnitTest/index.html), [lint](../.gradle-local/v8-output/app/reports/lint-results-debug.html) 0 lỗi, 4 GradleDependency. Không coi đây là nghiệm thu SIM hoặc phát hành.

## 17/12 · Android API 35 · DONE trên máy ảo
[APK V7](../release/UTH-3.0-v7/) đã kiểm chữ ký v2, cài trên UTH35. Gradle 23/23, HTTP JVM 8/8 ở mốc trước. Instrumentation 4 fixture chính + 4 fixture model + 5 tình huống lưu trữ, migration đạt. Sai số tối đa 8,33e−17, 4,49 ms trung bình, nạp 376,93 ms (giả lập). SMS offline, ADB reverse health, mở bộ chọn liên hệ và dialer, hủy chia sẻ, không gọi hoặc gửi tin. Debug dùng USB/Family; demo là SMS offline. Lint 0 lỗi, 5 cảnh báo dependency cần nâng toolchain đồng bộ. BLOCKED điện thoại/SIM và khóa production.

## 16/12 · Android Share media

- DONE (build): sau khi khai báo exported rõ trong manifest debug, Gradle offline 150 task thành công, lintDebug 0 lỗi/6 cảnh báo phiên bản dependency. [APK debug hỗ trợ chia sẻ](../release/android-share/AntiScamUTH-debug.apk) và demo đã xác thực chữ ký v2, release chưa ký; min SDK 26/target 35, [SHA-256](../release/android-share/SHA256SUMS.txt). Không ghi đè các bản phát hành trước.

- DONE (logic): 21/21 Gradle debug unit tests, trong đó 3 test mới kiểm tra quyền, scheme content, loại MIME, header và giới hạn 4.400.000 byte. Kiểm tra hồi quy HTTP JVM 8/8. Manifest hợp nhất có đúng 6 MIME media trong debug, không có trong demo/release (không có mạng USB). Không thêm quyền đọc kho tệp hay thư viện.
- IN_PROGRESS: Khi chia sẻ vào bản debug, sau đăng nhập chỉ hiển thị loại MIME khai báo và giới hạn; không hiện tên tệp/URI và không tự đọc nội dung. Nhập mật khẩu Judge rồi chọn “Đồng ý gửi qua USB” mới đọc và đối chiếu dữ liệu, chỉ chuyển qua loopback khi đạt. Hủy để bỏ. Không lưu tệp, không yêu cầu quyền lâu dài. Chưa có xem trước hình thu nhỏ/nghe thử. Header không thay kiểm tra decoder backend.
- BLOCKED nghiệm thu thiết bị: thử từ thư viện với PNG/JPEG, WAV/FLAC, hủy, thiếu quyền, tệp vượt giới hạn và mất kết nối. Xác nhận không có bản ghi backend trước đồng ý, khi hủy hay khi tệp không hợp lệ. Chưa có thiết bị ADB.

## 16/12 · Android HTTP/JVM + lint

- DONE: Gradle offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDemo :app:assembleRelease, 150 tác vụ (63 chạy, 87 up-to-date), 18/18 test. Đặt ANDROID_HOME và ANDROID_SDK_ROOT tới tools/android-sdk, GRADLE_USER_HOME tới .gradle-local, ANDROID_USER_HOME tới .gradle-local/android; loại dấu nháy thừa trong PATH của tiến trình và dùng -Pkotlin.compiler.execution.strategy=in-process. Lint 0 lỗi, 11 → 6 cảnh báo (chỉ GradleDependency, không đổi dependency). Đã giới hạn sao lưu/chuyển thiết bị, thêm icon, giảm kích thước vector QR, bỏ drawable trùng AndroidX không dùng.
- DONE: [APK mới + SHA-256](../release/android-http/SHA256SUMS.txt) tách bản cũ. Debug và demo xác minh chữ ký v2 thành công, release chưa ký; aapt xác nhận min 26 target 35. Dùng [debug](../release/android-http/AntiScamUTH-debug.apk) cho USB; không phân phối như production.
- DONE: [fixture HTTP](../app/src/test/android_http_fixture.py) chạy bằng .venv/Scripts/python.exe -B app/src/test/android_http_fixture.py, 8/8 kiểm tra HTTP JVM dùng đúng DemoTransport của app với api.secure trên loopback cổng động, DB tạm. Mật khẩu sai, phiên Judge hợp lệ, SMS UTF-8, chặn quản trị/retain, logout và thu hồi phiên. Không dùng 8091. Không thay thế kiểm thử Compose hay mạng Android.
- BLOCKED: adb devices không có thiết bị. Chưa kiểm thử camera, OTP/SMS thực, mạng USB/Android, chữ ký phát hành hay kết nối LAN.

## 16/12 · Android SDK 35
DONE: Google CLI cài Platform 35, platform-tools 37.0.3, build-tools 34/35, command-line tools 24 tại tools/android-sdk. JDK 17.0.21.1, Gradle 8.7, AGP 8.6.1. Khai báo camera/telephony không bắt buộc; bỏ dấu nháy thừa trong PATH chỉ ở tiến trình build. Build offline 150 task thành công, 18/18 unit, lintDebug 0 lỗi 11 cảnh báo. APK debug và demo ký debug, apksigner v2 OK, aapt min 26 target 35. [SHA-256](../release/SHA256SUMS.txt). Chưa ký production, chưa có thiết bị. Mốc thiếu SDK bên dưới đã cũ.

# Tân · 16/12/2026

## SDK follow-up
- DONE: `./research/android-jvm.ps1` passed 18/18 JUnit tests (inbox sources, SMS assembly, GSM headers, permissions) and 6/6 Java checks using Gradle 8.7 cached Kotlin 1.9.22 + JUnit 4.13.2 and JDK 17.0.21. No SDK, network or mock Android stubs needed. This does not compile Compose.
- BLOCKED: `./research/android-sdk.ps1 -CheckOnly` confirmed no command-line tools, platform 35, adb, build tools 34 or SDK license at E:/AndroidSDK. Permission to download the official Google package and write outside the workspace was declined. No license accepted. Bootstrap now targets E:/AndroidSDK, keeps caches on E, requests interactive license review, runs unit/lint/debug/release and lists hashes after a successful build. Installation branch untested; no APK path or release signature can be claimed.

- DONE (JVM only): local family payment/contact change hints and HTTP(S) lexical indicators without opening URLs. Six assertions passed on JDK 17, including benign text and no reflected digits. Reproduce from root: `javac -encoding UTF-8 -d .gradle-local/.tmp app/src/main/java/com/uth/smsguard/OfflineAdvice.java app/src/test/java/com/uth/smsguard/OfflineAdviceCheck.java`, then `java -cp .gradle-local/.tmp com.uth.smsguard.OfflineAdviceCheck`.
- IN_PROGRESS: UI hints in large text and independent contact picker via system Contacts (no read permission, no automatic calls); debug USB login uses Judge password, memory-only session and logout per request. Static check confirms no token/Bearer prompt and both login/logout routes. Verify on trusted USB demo only: adb reverse tcp:8091 tcp:8091, select WAV manually, confirm voice/content distinction, deny bad password, unplug and confirm offline hints. No LAN plaintext fallback.
- BLOCKED: Gradle 8.7 offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug failed before compilation: SDK location not found. ANDROID_HOME unset; SDK 35 absent from E:/AndroidSDK, project SDK and default local SDK. JDK 17.0.21 present. Requires official SDK licenses, platform 35/build tools and device. No APK generated. After setup repeat tasks, require test/lint pass and actual device checks before acceptance.
- PENDING: media share, local OCR, large-text mode across screens, device SMS/QR/permissions, trusted LAN transport. Do not infer identity from the message or voice score.
