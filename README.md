# AntiScam UTH · Android Zalo S6 và UX7

**Bản mới trên nhánh này:** [Zalo S6 — hướng dẫn, kiến trúc và phần cần hoàn thiện](android-zalo-s6/README.md) · [APK debug cài song song](android-zalo-s6/downloads/AntiScamUTH-Zalo-S6.step6-debug.apk) · [SHA-256](android-zalo-s6/downloads/SHA256SUMS.txt).

S6 bảo vệ Zalo cục bộ, không cần tài khoản hay máy chủ. H0 mặc định tắt và chỉ gợi ý xác minh khi bật thử. Đã kiểm tra trên AVD; chưa nghiệm thu luồng Zalo thật trên Vivo.

---

## AntiScam UTH 3.0 · Android UX7 (bản tích hợp trước)


**PhanTom UTH · IT Got Talent · Bảng A, Nhóm 1 — An ninh mạng**

AntiScam UTH giúp người dùng kiểm tra tin nhắn, đường dẫn và yêu cầu chuyển tiền đáng ngờ trước khi hành động. Ứng dụng chính là **Android native viết bằng Kotlin và Jetpack Compose**. Ví dụ, một lời hẹn gặp không cần bật cảnh báo. Nếu có người xin OTP hoặc thúc chuyển tiền sang tài khoản mới và yêu cầu không gọi lại, ứng dụng có thể khuyến nghị dừng giao dịch và xác minh qua số đã lưu.

**[Tải APK UX7 cho Android](https://github.com/Buigiahung1/d-n-HACKATHON-UTH-2026/raw/refs/heads/hung/antiscam-uth-ux7/downloads/AntiScamUTH-UX7.apk)** · [Xem tệp APK](downloads/AntiScamUTH-UX7.apk) · [20 chức năng](FEATURE_MATRIX.md) · [Kết quả UX7](research/vivo-ux/UX7.md) · [Hướng dẫn cho lập trình viên](#build-android)

> Đây là bản thử nghiệm, không phải bản phát hành trên Google Play. Không sử dụng kết quả để kết tội cá nhân, xác minh danh tính hoặc quyết định chuyển tiền. Không nhập OTP thật, mật khẩu ngân hàng, thông tin thẻ hay dữ liệu riêng tư vào bản trình diễn.

## 1. Cài đặt trên điện thoại

**Yêu cầu:** Android 8.0 trở lên. Không cần cài Python, Android Studio hay đăng nhập để dùng kiểm tra cơ bản trên máy.

1. Trên điện thoại, mở liên kết **Tải APK UX7** ở trên. Nếu GitHub mở trang xem tệp, chọn **Download raw file**. Nếu kho riêng tư, cần tài khoản GitHub đã được cấp quyền.
2. Vào **Tệp → Tải xuống** và mở `AntiScamUTH-UX7.apk`. Chỉ cài khi tin cậy nguồn. Nếu Android hỏi, cho phép đúng ứng dụng đang mở APK cài đặt từ nguồn này, sau đó thu hồi quyền. Không tắt Play Protect hoặc vượt chính sách quản lý thiết bị.
3. Chọn **Cài đặt** hoặc **Cập nhật** → **Mở** → **Bắt đầu kiểm tra**. Nếu chỉ cần kiểm tra thủ công, dán nội dung đã xóa thông tin riêng tư vào **Kiểm tra nhanh**.
4. Muốn lọc SMS tự động: chạm **Bật bảo vệ SMS** → đồng ý quyền nhận SMS → cho phép thông báo. Kiểm tra nút **Thử thông báo SMS**. Đây là thử kênh hiển thị, không gửi SMS.
5. Muốn lọc Zalo: chọn **Bảo vệ Zalo** → **Bật lọc Zalo trên máy** → cấp quyền truy cập thông báo cho AntiScam UTH trong Android. Trở lại ứng dụng, kiểm tra trạng thái. Cần Zalo cài từ Google Play và thông báo có phần xem trước.
6. Tắt tính năng nào không dùng. Quyền truy cập thông báo là quyền rộng của Android; cân nhắc trước khi cấp. Bộ lọc Zalo xử lý phần chữ của thông báo mới, không đăng nhập vào tài khoản Zalo và không quét lịch sử trò chuyện.

**Đối chiếu bản tải:** SHA-256 của APK thử đã cài trên Vivo V2116:

```text
3486AB02682FD364555355539CF1590ADBB641A3DF6A5AD098930E2A7DCB4ABD
```

Trên Windows, mở PowerShell trong thư mục chứa APK và chạy `Get-FileHash .\AntiScamUTH-UX7.apk -Algorithm SHA256`. Không cài nếu hash không khớp. APK tự build có thể có chữ ký và hash khác.

## 2. Dùng và kiểm tra nhanh

| Tab | Người dùng có thể làm gì? |
|---|---|
| Kiểm tra | Kiểm tra SMS, URL, QR, hỏi trợ lý cục bộ. Khi có máy chủ: hội thoại, OCR, giọng nói, video, tệp và APK. |
| Cảnh báo | Xem cảnh báo SMS, tình trạng bộ lọc Zalo, bản tin phòng tránh và cách ứng cứu. |
| Lịch sử | Xem hồ sơ cục bộ; mở Mini SOC theo quyền để theo dõi tình trạng, bằng chứng và xuất PDF. |
| Cài đặt | Quản lý quyền riêng tư, cách nhận thông báo, tài khoản, kết nối và tình trạng máy chủ. |

**Thử không cần gửi tin thật:** nhập riêng “Mai gặp ở thư viện nhé” và “Gửi giúp mình mã OTP ngay” ở Kiểm tra nhanh. So sánh kết quả và lời khuyên. Trong **Hỏi trợ lý trên máy**, thử lần lượt “Anh đổi số rồi” và “Chuyển khoản gấp”. Chọn bắt đầu lại khi chuyển sang người nhắn khác. Trợ lý dùng mô hình SMS và luật, không phải chatbot đa năng.

**Thử đường nhận thật:** chỉ dùng hai thiết bị có sự đồng ý, rời màn hình chat Zalo trên máy nhận, gửi câu thử vô hại từ máy khác. Không gửi mã thật. Tin thông thường có thể chỉ làm tăng bộ đếm. Chỉ mức nguy cơ cao mới yêu cầu Android phát cảnh báo. Tin quảng cáo không mặc nhiên là lừa đảo.

| Hiện tượng | Việc cần kiểm tra |
|---|---|
| Không cài được hoặc Android báo xung đột | Kiểm tra phiên bản Android, nguồn tải, chữ ký và dung lượng. Không gỡ bản cũ nếu chưa bảo toàn dữ liệu. |
| SMS không có cảnh báo | Kiểm tra thẻ bảo vệ, quyền nhận SMS, quyền thông báo, kênh SMS và chế độ chỉ xem trong app. |
| Lọc Zalo đã bật nhưng bộ đếm không tăng | Kiểm tra truy cập thông báo, bản cài Google Play, đúng hồ sơ Android, cài đặt xem trước và cuộc trò chuyện có bị tắt thông báo không. |
| Có hồ sơ nhưng không nghe tiếng | Kiểm tra Không làm phiền, âm lượng, kênh cảnh báo, giới hạn chạy nền và pin của hãng. |
| Báo ZaloBot chưa sẵn sàng | Bot riêng chưa cấu hình. Không cần bot để lọc Zalo cá nhân. |
| Không đăng nhập được | Kiểm tra máy chủ và USB trước. Chọn đúng vai trò. Mã bản thi không dùng được với máy chủ thường hoặc Core. |

Xem [cách đọc từng bộ đếm](research/vivo-ux/UX7.md). Không có mạng, SMS và phân tích văn bản cục bộ vẫn có thể hoạt động. Zalo cần mạng để nhận tin mới; bản tin cần mạng để làm mới.

## 3. Kiến trúc và giới hạn

```text
SMS Android / thông báo Zalo → lọc đầu vào → luật + mô hình cục bộ khi cần
                             → tổng hợp nguy cơ → cảnh báo / hồ sơ SMS
Người dùng chủ động chọn phân tích nâng cao → API xác thực → AI local
                             → Risk Fusion → Mini SOC → bằng chứng / PDF
ZaloBot riêng → backend được cấu hình → xử lý tin gửi cho bot
```

- **Trên máy:** [Android](app/src/main), [logic dùng chung](kim-preview/src/main/kotlin), model SMS nhỏ đóng gói trong APK. WorkManager xử lý SMS nền. Listener Zalo chỉ ghép tín hiệu khi có khóa hội thoại phù hợp. Bộ đếm tạm không lưu nội dung hay tên người gửi. Hồ sơ SMS là luồng riêng, có che thông tin; không coi việc che là ẩn danh tuyệt đối.
- **Máy chủ:** [API Python](api), xác thực phiên và phân quyền, kho SQLite tách theo vai trò, xử lý ngữ cảnh, QR/OCR, âm thanh, video và tệp. [Tích hợp Zalo và Go](zalo-integration) nằm riêng. Web chỉ hỗ trợ quản trị/kiểm thử.
- **Quyền:** người dùng cá nhân dùng tài khoản do quản trị cấp. Giám khảo có kho trình diễn riêng, không có quyền quản trị. Admin/Judge không kiểm tra hay trừ số dư và không phải nhập API key trong app. Giới hạn chống lạm dụng và thời hạn đăng nhập vẫn có hiệu lực.
- **AI:** luồng mặc định chạy local. Điểm audio/video không xác nhận người thật. Kiểm tra khung hình lặp không thay thế liveness chủ động. YARA/ClamAV không phát hiện dấu hiệu cũng không chứng minh tệp an toàn.

<a id="build-android"></a>
## 4. Build Android từ mã nguồn

Windows, Git, JDK 17, Android SDK Platform 35, Build Tools 35.0.0 và Platform Tools. Có thể mở thư mục gốc bằng Android Studio. Dùng Gradle Wrapper của dự án; lần đầu cần mạng để tải dependency chưa có. Ví dụ PowerShell, thay đường dẫn SDK cho đúng máy:

```powershell
git clone --single-branch --branch hung/antiscam-uth-ux7 https://github.com/Buigiahung1/d-n-HACKATHON-UTH-2026.git AntiScamUTH
Set-Location AntiScamUTH
$env:ANDROID_HOME = 'E:\AndroidSDK'
$env:GRADLE_USER_HOME = "$PWD\.gradle-local"
.\gradlew.bat -I research/android-v11-vivo.init.gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Kết quả ở `.gradle-local/v11-vivo/app/outputs/apk/debug/app-debug.apk`. [Cấu hình Vivo](research/android-v11-vivo.init.gradle) sử dụng mã ứng dụng `com.uth.smsguard.uth2026.vivotest`. Không có khóa ký riêng trong Git. Nếu tự build bằng khóa khác, nên thử trên máy ảo sạch.

Cài qua USB nếu đã bật gỡ lỗi USB và xác nhận máy tính tin cậy trên điện thoại:

```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb devices
& $adb -d install -r ".\downloads\AntiScamUTH-UX7.apk"
```

Để cài bản vừa tự build, thay đường dẫn cuối bằng đường dẫn kết quả Gradle. Sau thử nghiệm, tắt gỡ lỗi USB khi không còn cần thiết.

## 5. Máy chủ: chọn đúng chế độ

### Core — kiểm thử tối giản trên máy tính

Dùng Python 3.11 trên Windows. Các lệnh chạy từ thư mục gốc. Đây là phương án kiểm tra nhẹ, **không phải FULL**.

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --only-binary=:all: -r requirements-core.txt
.\.venv\Scripts\python.exe -B -m research.portable --check
.\.venv\Scripts\python.exe -B -m research.portable
```

Đặt hai mật khẩu khác nhau, mỗi mật khẩu từ 12 ký tự. Mở địa chỉ loopback do chương trình in ra trên PC. Không công khai cổng. Dừng bằng Ctrl+C. Đây không phải máy chủ dùng PIN thi.

### FULL — Android kết nối máy tính có đủ tài nguyên

**Clone Git chưa đủ để chạy FULL.** Nhánh này không chứa dataset, môi trường Python, SDK, trọng số lớn, ClamAV, cơ sở dữ liệu chữ ký hay kho cá nhân. Không dùng mô hình tải không rõ nguồn gốc. Tham khảo [danh mục V8 làm mốc](MODEL_MANIFEST.json), [kiểm tra module hiện hành](api/capabilities.py) và [trình chạy FULL](research/android_full.py).

1. Dùng môi trường Python 3.11 x64 riêng. Kiểm tra [danh sách phụ thuộc Windows](research/requirements-win311.lock), cài bằng `.\.venv\Scripts\python.exe -m pip install -r research/requirements-win311.lock`. Các thư viện native và model phải được chuẩn bị riêng.
2. Khôi phục từ nguồn được phép: Whisper vào `research/audio-cache/whisper/`, DeepfakeGuard V2 vào `research/audio-cache/video-guard-v2/deepfakeguard_v2.onnx`, OCR vào `research/audio-cache/vie.traineddata`. Đặt ClamAV và thư viện theo [clam_client.py](api/clam_client.py), chữ ký trong `research/audio-cache/clam-db/`. Đối chiếu checksum trước khi dùng.
3. Chạy `.\.venv\Scripts\python.exe -B -m research.android_full --check`. Nếu thiếu module, xử lý đúng lỗi báo ra hoặc tiếp tục dùng chế độ cục bộ; không đổi tên Core thành FULL.
4. **Bản thi riêng trên Vivo V2116:** launcher cần ADB tại `tools/android-sdk/platform-tools/adb.exe`. Mở [START_UX6_COMPETITION.bat](START_UX6_COMPETITION.bat) trên PC, giữ cửa sổ mở và cắm cáp. Tên launcher vẫn là UX6 nhưng dùng được với APK UX7. Chọn **Kết nối lại Vivo** nếu cắm lại. Phiên máy chủ tạm 60 phút, phiên đăng nhập tối đa 30 phút. Trong app chọn **Đăng nhập dịch vụ** → **Giám khảo** hoặc **Quản trị**, bí danh `phantom`, xem mã chung trên cửa sổ PC. Mã chung cho phép chọn cả hai vai trò: chỉ dùng dữ liệu thử trong môi trường cách ly.
5. **Thiết bị khác hoặc cần mật khẩu riêng:** chạy `.\.venv\Scripts\python.exe -B -m research.android_full`, đặt mật khẩu riêng và giữ tiến trình chạy. Từ cửa sổ PowerShell thứ hai, dùng `& "$env:ANDROID_HOME\platform-tools\adb.exe" -d reverse tcp:8091 tcp:8091` cho một điện thoại USB. Kiểm tra trạng thái trong app. Không đưa bản demo lên Internet.

**ZaloBot tùy chọn:** [tạo bot chính thức](https://docs.zaloplatforms.com/docs/BOT/create_bot), cấu hình credential trên PC, không nhập vào APK, README hoặc commit. Chỉ ghép bot thử riêng không có webhook đang dùng. Không cấu hình bot thì bỏ qua bước này. Gói dịch vụ và hạn mức do Zalo quy định.

## 6. Kết quả và việc còn thiếu

| Hạng mục | Bằng chứng | Điều chưa xác minh |
|---|---|---|
| Android | UX7: 60/60 unit test, lint 0 lỗi, 4 cảnh báo phụ thuộc. APK đã cài trên Vivo V2116. | Tin đến thực tế khi khóa máy, tiết kiệm pin và sau khi hệ điều hành thu hồi tiến trình. |
| SMS nền | [Máy ảo API 35](research/vivo-ux/ux7-trace.png), không có mạng, tắt màn hình: 3 tin → 1 cảnh báo đúng tình huống. | Một lượt 348 ms không phải P95 hoặc số đo Vivo. |
| Phân loại | [200 tình huống tự soạn](app/src/androidTest/assets/ux7-scenarios.txt), chạy cùng bộ trên từng kênh. Mỗi kênh nhận ra 51/70 ca scam, 40/60 quảng cáo. | Bỏ sót 19 ca scam và 20 quảng cáo mỗi kênh. Không phải kiểm định độc lập hay 400 tin thật. |
| SOC và tệp | [Bằng chứng UX6](research/vivo-ux/UX6.md): luồng Judge, PDF/SHA-256, thử EICAR vô hại qua YARA và ClamAV. | Không suy rộng kết quả EICAR sang malware thực tế. |
| Đa phương tiện và kênh ngoài | Có luồng Android và công cụ đánh giá. | Cần dữ liệu độc lập, kiểm định ngoài miền, liveness chủ động và thử ZaloBot thật. |

Xem [báo cáo UX7](research/vivo-ux/UX7.md), [số đo JSON](research/vivo-ux/ux7-results.json) và [ma trận 20 chức năng](FEATURE_MATRIX.md). Tài liệu có nhãn V8–V11 hoặc UX6 là mốc lịch sử. [README V8](README-V8.md) được giữ để đối chiếu.

### Đóng góp và bảo mật

Tạo nhánh riêng, mô tả tình huống tái hiện bằng dữ liệu vô hại, ghi phiên bản Android và kết quả test. Không đưa tin nhắn thật, token, khóa ký, tệp môi trường, ảnh có dữ liệu cá nhân hoặc kho bằng chứng lên GitHub. Khi sửa bộ phân loại, báo cáo riêng spam và scam; không chọn ngưỡng từ tập kiểm thử. Khi công bố mô hình hoặc dữ liệu, kiểm tra quyền phân phối của từng nguồn.
