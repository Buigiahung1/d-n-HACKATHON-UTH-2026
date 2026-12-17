# AntiScam UTH 3.0 — Kiểm chứng trước giao dịch

**Checkpoint V8 · Nhóm PhanTom UTH · Bản nghiên cứu và trình diễn**

AntiScam UTH giúp người dùng dừng lại trước một yêu cầu chuyển tiền, cung cấp OTP hoặc cài ứng dụng đáng ngờ. Hệ thống phân tích nội dung, đối chiếu các lượt trò chuyện và giải thích **vì sao cần xác minh**. Ví dụ, một tin báo “anh đổi số” chưa đủ để kết luận. Nếu ngay sau đó có yêu cầu chuyển tiền gấp vào tài khoản khác, ứng dụng có thể khuyến nghị gọi lại số cũ trước khi giao dịch.

**Có thể chạy từ nhánh này:** phân tích SMS cục bộ, ngữ cảnh nhiều lượt, Mini SOC, kho bằng chứng tạm, xuất PDF, đồ thị dấu hiệu và kiểm tra tệp bằng YARA. **Chưa sẵn sàng triển khai thực địa:** chất lượng AI ngoài miền, độ trễ trên máy đích, Zalo trực tiếp và thiết bị thật chưa được xác nhận đầy đủ.

[Chạy Core](#chay-core) · [Tiến độ từng phần](#tien-do) · [Kết quả kiểm thử](#kiem-thu) · [Việc cần làm](#viec-can-lam) · [Bàn giao cho ChatGPT](CHATGPT_HANDOFF.md)

## 1. Dữ liệu đi qua hệ thống như thế nào?

```mermaid
flowchart TD
    A[Android: SMS offline] --> B{Chủ động gửi để phân tích?}
    B -->|Không| C[Hiển thị khuyến nghị trên máy]
    B -->|Có| D[Backend cục bộ]
    W[Web / Mini SOC] --> D
    Z[ZaloBot khi đã cấu hình] --> D
    D --> E[Nội dung và ngữ cảnh hội thoại]
    D --> F[Phân tích tệp hoặc đa phương tiện nếu khả dụng]
    E --> G[Tổng hợp rủi ro và lý do]
    F --> G
    G --> H[Khuyến nghị xác minh]
    G --> I[Kho sự cố theo quyền]
    I --> J[Đồ thị dấu hiệu]
    I --> K[Bản tóm tắt PDF]
```

- **Phát hiện không đồng nghĩa với kết tội.** Tin rác không tự động là lừa đảo. Điểm giọng nói không xác minh danh tính. Khi thiếu bằng chứng, hệ thống phải nói rõ là chưa đủ dữ liệu.
- **Phân quyền ở backend.** Admin và Judge luôn miễn phí, kể cả khi tắt chế độ thi. Judge không có quyền Admin; hai tài khoản không dùng chung kho. Không yêu cầu nhập API key hoặc token sử dụng trong ứng dụng. Giữ xác thực và giới hạn tốc độ.
- **AI cục bộ.** Demo Core không cần dịch vụ AI trả phí. Bot trực tiếp là tích hợp riêng; bí mật chỉ đặt tại backend. Không đưa dữ liệu cá nhân vào Git, ảnh chụp, PDF mẫu hoặc báo cáo.

<a id="chay-core"></a>
## 2. Chạy nhanh từ GitHub trên Windows

Dùng **Python 3.11 x64**, Git và PowerShell. Không cần GPU, Android SDK, model âm thanh/video, dữ liệu huấn luyện hoặc tài khoản Zalo. Chọn một thư mục **mới** trên ổ E; không chép đè workspace đã có.

```powershell
Set-Location E:\
git clone -c core.autocrlf=false --single-branch --branch hung/antiscam-uth-v8 https://github.com/Buigiahung1/d-n-HACKATHON-UTH-2026.git AntiScamUTH-V8
Set-Location .\AntiScamUTH-V8
$env:PIP_CACHE_DIR = "$PWD\research\audio-cache\pip"
$env:TEMP = "$PWD\research\audio-cache\tmp"
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Force -Path $env:TEMP | Out-Null
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --only-binary=:all: -r requirements-core.txt
.\.venv\Scripts\python.exe -B -m research.portable --check
.\.venv\Scripts\python.exe -B -m research.portable
```

Lần đầu cần nguồn wheel tương thích để cài [7 thư viện Core](requirements-core.txt). Nếu máy đã có môi trường đúng, không cần cài lại. Sau khi tự kiểm báo PASS:

1. Trong terminal, đặt **hai mật khẩu khác nhau**, mỗi mật khẩu từ 12 ký tự. Đây là mật khẩu phiên demo, không phải API key.
2. Mở **http://127.0.0.1:8091/** trên cùng máy, đăng nhập Giám khảo. Không mở cổng ra Internet.
3. Nhập lần lượt trong **cùng một hội thoại**: “Anh đổi số” → “Chuyển tiền cho anh” → “Chuyển tiền cho anh”. Đây là tình huống minh họa, không phải dữ liệu nghiên cứu.
4. Đọc cảnh báo và lý do, chọn **Xem liên kết**, xuất PDF đã ẩn danh. Có thể kiểm tra tệp bằng `Get-FileHash -Algorithm SHA256`. Đăng xuất rồi vào vai Quản trị để đối chiếu kho riêng.
5. Dừng bằng **Ctrl+C**. Kho Core là tạm thời và được dọn khi thoát bình thường. PDF đã tải nằm ngoài kho; không dùng dữ liệu riêng tư để thử.

**Nếu gặp lỗi:** cổng 8091 bận thì kiểm tra phiên đang chạy; lỗi import thì kiểm tra đúng trình thông dịch trong `.venv`. Core chủ động ẩn phần đa phương tiện. Không coi “quét chưa đủ” là “tệp an toàn”.

### Chế độ đầy đủ và Android

| Mục tiêu | Điều kiện và cách chạy |
|---|---|
| Backend đầy đủ | Đọc [vận hành](research/OPERATIONS.md) và [manifest](MODEL_MANIFEST.json). Khôi phục đúng tài nguyên hợp lệ, kiểm SHA-256, rồi chạy `.\START_ALL.bat --check` trước `.\START_ALL.bat`. Không dùng bước này thay cho Core khi thiếu model. |
| Môi trường nghiên cứu | [Khóa Python Windows](research/requirements-win311.lock) và [script thiết lập](research/setup-v2.ps1). Script có thể tải tài nguyên còn thiếu, không chạy nếu chỉ muốn đọc source. Không tải lại dữ liệu đã có. |
| Build Android | JDK 17, SDK 35, đặt `ANDROID_HOME` hoặc tạo `local.properties` riêng. Đặt `GRADLE_USER_HOME` trên E rồi chạy `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDemo`. APK nằm trong `app/build/outputs/apk/`. Android tối thiểu API 26. [Cấu hình](app/build.gradle.kts) vẫn có versionName 2.0; V8 là mốc nghiên cứu, không phải mã phiên bản APK. |
| Cài thử Android | [Trình cài ADB](research/android_install.py) kiểm SHA của đúng APK Debug đã duyệt. Nhánh source **không kèm APK**. Bản tự build cần được kiểm tra và ký riêng; không bỏ qua chốt kiểm tra hash. Demo ưu tiên SMS offline; Debug hỗ trợ kiểm tra USB. |
| Bot và webhook | [Zalo v2](api/zalo_v2.py), [Go](zalo-integration/AntiScamUTH-Zalo/go/) và [worker](zalo-integration/AntiScamUTH-Zalo/workers/) là các thành phần riêng. Xem [go.mod](zalo-integration/AntiScamUTH-Zalo/go/go.mod) và [cấu hình mẫu](.env.example). Không đưa bí mật vào frontend. Không thử gửi tới người thật nếu chưa được phép. |

<a id="tien-do"></a>
## 3. Đã có gì và còn thiếu gì?

| Phụ trách | Phần đã có | Phần chưa nghiệm thu |
|---|---|---|
| **Hưng · AI** | [SMS và huấn luyện](model/), [ngữ cảnh](api/campaign.py), tổng hợp rủi ro, [cổng chất lượng](api/quality.py), [Audio V6/V7](research/SELECTIVE-V8.md). Có cơ chế từ chối khi tín hiệu kém hoặc thành phần mô hình lỗi. | Báo nhầm cao ngoài miền. Chưa có minh chứng để thay model mặc định. Cần tách người nói, nguồn, codec và kiểu giả trước lần đánh giá mới. |
| **Tân · Android** | [Ứng dụng Kotlin/Compose](app/src/), SMS offline, luồng chia sẻ chủ động và Family Protection. Hai biến thể APK đã cài và mở trên giả lập API 35. | Chưa thử SIM, SMS đến, quyền trên thiết bị thật hoặc toàn bộ luồng gia đình. Còn 4 cảnh báo phụ thuộc Gradle. Chưa có bản ký production. |
| **Hào · Trải nghiệm** | [Mini SOC và xuất PDF](api/soc.html), [kho bằng chứng](api/vault.py), [đồ thị](api/intelligence.py), [khảo sát A/B](research/survey.md), poster và slide V7. | Chưa có đo lường với sinh viên. PDF và hash không thay thế xác nhận nguồn gốc pháp lý. Cần đồng bộ slide với kết quả V8 trước khi trình bày. |
| **Kim · Backend** | [API và RBAC](api/secure.py), [bot local](api/test_local_flow.py), hàng đợi webhook, [video ONNX](api/video.py), [kiểm tra tệp](api/guard.py), [chấm mù](research/blind_workbooks.py). | Chưa xác nhận bot thật, SLA với DPAPI, chất lượng video hoặc 200 hội thoại thật. ClamAV và cơ sở chữ ký không nằm trong Git. |

**Giới hạn của đồ thị:** chỉ tổng hợp cặp dấu hiệu lặp trong các bản ghi hợp lệ theo vai trò. Nhiều bản ghi có thể thuộc một hội thoại. Số liên kết không phải số nạn nhân, số vụ độc lập hay căn cứ kết luận một cá nhân lừa đảo.

<a id="kiem-thu"></a>
## 4. Kết quả đã ghi nhận tại V8

Đây là **kết quả tại checkpoint**, không phải trạng thái CI tự động của từng commit. Xem [báo cáo nghiệm thu](OVERNIGHT_REPORT.md) và [phân tích V8](research/PRODUCT-V8.md). Một số liên kết tới log, APK hoặc cache trong báo cáo lịch sử chỉ có trên máy gốc.

| Hạng mục | Kết quả | Cách hiểu |
|---|---|---|
| Python | 50/50 API + 43/43 research | 93 test, không cộng trùng 6 smoke test. |
| Android | 23/23 unit; lint 0 lỗi, 4 cảnh báo | Đã chạy giả lập, chưa thay thế kiểm thử điện thoại thật. |
| Go | 7/7 hồi quy đích với khóa tạm | Không phải chạy lại toàn bộ 29 package với DPAPI ở V8. |
| Audio sạch | AUC V6 **94,41%** → V7 **96,21%** | 935 đoạn, 39 ID giữ riêng, **cùng miền** VoiceSpoof-VN; CI 95% chênh lệch +0,79 đến +4,64 điểm phần trăm. |
| Audio nhiễu 20 dB | AUC 77,09% → 81,57%; FPR V7 **33,58%** | Cổng chất lượng đơn lẻ giữ 89,95% nhưng tỷ lệ sai tăng từ 31,23% lên 32,34%. |
| Ngoài miền SWAN-DF | AUC V7 33,33% trên 9 track khác nhau | Chỉ 3 cặp minh họa, báo nhầm cả 6 âm thật. Không dùng làm ước lượng quần thể. |
| Video ONNX | Phát hiện 2/12 video giả | Từ chối 6/6 video thật. AUC và FPR **không xác định**, không phải 0. |
| Ngữ cảnh theo lượt | Cảnh báo cao tại hoặc trước yêu cầu: 1/6 → 6/6 | [Kịch bản kỹ thuật](research/social-v8.json), không phải hội thoại thực. Cả 6 đối chứng từng ở mức cần xem xét. |
| Webhook hai worker | P95 70,18 → 53,40 ms; 0 lỗi/300, đủ 300 job | [Thử nghiệm WAL](research/webhook-followup.md) dùng khóa tạm, không phải SLA production. Thông lượng 59,88 → 58,03 yêu cầu/s; chưa đổi mặc định. |

![Độ bao phủ và lỗi của các chính sách từ chối trên tập audio giữ riêng](research/selective-v8.png)

**Quyết định hiện tại:** giữ model tốt nhất và cấu hình phục vụ cũ. Không chọn ngưỡng từ tập test; không dùng lại các mẫu đã chẩn đoán hoặc SWAN-DF như bộ kiểm định chưa từng xem. Không công bố hiệu quả khảo sát khi chưa có người tham gia.

<a id="viec-can-lam"></a>
## 5. Lộ trình cập nhật tiếp theo

| Ưu tiên | Việc cần làm | Tiêu chí đóng việc |
|---|---|---|
| P0 · AI | Khóa trước dữ liệu mới có quyền sử dụng, huấn luyện/hiệu chỉnh trên phần phát triển riêng. | Không trùng nhóm giữa các phần; báo AUC, EER, FPR/FNR, F1, calibration, độ bao phủ theo lớp, rủi ro sau từ chối và CI theo cụm. Có phương án quay lui trước khi đổi mặc định. |
| P0 · Webhook | Đo xen kẽ WAL 1.000/2.000 trang với DPAPI trên máy đích và khi có tải nền. | P95 <80 ms ở từng lượt bình thường, 0 lỗi, đủ job, kiểm rollback; không giảm FULL hoặc ACK trước commit. |
| P0 · Thiết bị và Zalo | Thử điện thoại/SIM, chia sẻ gia đình, thu hồi phiên và bot riêng đã được phép. | Xác nhận USB health, đúng quyền từng vai trò, đồng thuận chia sẻ, nhận/gửi đúng đích, không ghi secret. |
| P0 · Nghiên cứu người dùng | Tổ chức [A/B](research/survey.md) và [đánh giá mù](research/blind_workbooks.py) riêng biệt. | A/B: 100 sinh viên, 50/50, 20 câu/người; đo quyết định sai và thời gian. Chấm mù: 200 ca thật, 2 nhãn độc lập/ca, khóa dự đoán và nhãn trước phân xử, Cohen’s κ trước phân xử. |
| P1 · Video và tệp | Đánh giá trên nguồn có nhãn hợp lệ, xác nhận trạng thái YARA/ClamAV. | Có mẫu đủ điều kiện ở cả hai lớp, báo tỷ lệ từ chối. Chỉ dùng EICAR và fixture vô hại để kiểm thử scanner. |
| Bàn giao | Diễn tập trên PC thứ hai và cập nhật báo cáo, poster, slide. | Cài mới, chạy Core, xuất và đối chiếu PDF thành công; mọi số liệu dẫn về đúng phép thử. |

## 6. Cách tiếp quản và đóng góp

- Bắt đầu từ [việc tiếp theo](NEXT_TASK.md), [tiến độ](PROGRESS.md), [hạn chế](KNOWN_ISSUES.md), [quy tắc nhóm](AGENTS.md). Đọc mục mới nhất trước; không lặp việc đã đạt nếu không có hồi quy.
- Trạng thái theo người: [Hưng](research/hung-status.md) · [Tân](research/tan-status.md) · [Hào](research/hao-status.md) · [Kim](research/kim-status.md). Xem thêm [kế hoạch tổng](MASTER_PLAN.md), [hợp đồng API](API_CONTRACT.md), [hướng dẫn demo](DEMO_GUIDE.md) và [README SMS Guard lịch sử](README-SMS-GUARD.md).
- Tạo nhánh con từ mốc này cho từng thay đổi. Giữ API v1, kiểm thử đúng phần tác động, ghi rõ môi trường, kết quả và việc còn thiếu. Không hạ assertion, không tự merge, không chỉnh model hoặc số liệu để làm đẹp báo cáo.
- Khi hoàn tất một việc, ghi **trạng thái → tiêu chí chấp nhận → minh chứng → hạn chế → bước kế tiếp**. Dùng `PENDING`, `IN_PROGRESS`, `DONE`, `BLOCKED` hoặc `FAILED`. Chỉ ghi DONE khi có kết quả kiểm chứng.
- [MODEL_MANIFEST.json](MODEL_MANIFEST.json) liệt kê đường dẫn, kích thước, SHA-256 và cờ có/không có trong bộ nguồn. Nhánh không kèm dataset, trọng số lớn, APK, SDK, cache, cơ sở dữ liệu cá nhân, khóa ký hoặc thông tin đăng nhập. Các tệp mẫu không phải bí mật đang hoạt động.
- [Bảng SHA-256](SOURCE_SHA256SUMS.txt) ghi nhận các tệp tại mốc bàn giao Git V8, không tự băm chính nó. Dùng bản checkout không tự đổi xuống dòng khi so sánh. Với các lần phát triển sau, đối chiếu theo commit và lập bảng mới khi phát hành mốc mới.
