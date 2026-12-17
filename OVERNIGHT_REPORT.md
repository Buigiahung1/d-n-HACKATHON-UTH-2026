# AntiScam UTH 3.0 · Nghiệm thu V8 · 17/12/2026

**P0 IN_PROGRESS. Sẵn sàng trình diễn Core, chưa sẵn sàng triển khai thực địa.** [ZIP V8](release/UTH-3.0-v8.zip) · [SHA-256](release/UTH-3.0-v8.zip.sha256) · [Chạy trên máy khác](release/UTH-3.0-v8/README.md) · [Kết quả nghiên cứu](research/PRODUCT-V8.md). Các mục V7 trở xuống là lịch sử. Không ghi đè model, APK hoặc ZIP cũ. Không đổi API v1, không dùng AI tính phí, không xóa bản C.

## Nghiệm thu theo nhóm

| Nhóm | Đã làm và minh chứng | Hạn chế / quyết định |
|---|---|---|
| Hưng | [Audio ghép cặp](research/SELECTIVE-V8.md), cùng 935 clip giữ riêng/39 ID VoiceSpoof-VN, loại trùng ID, PCM và đặc trưng trong phạm vi kiểm tra. AUC V6 → V7 sạch **94,41 → 96,21%** (CI95 Δ +0,79 tới +4,64 điểm %), 20 dB 77,09 → 81,57%, µ-law 84,30 → 87,58%, ≤1 s 88,32 → 89,89%. [Kiểm thử từ chối](api/test_uncertainty.py) khi thiếu model, sai hash hoặc điểm lỗi; giữ cảnh báo nội dung độc lập. | Không phải bộ khác miền. Ước lượng tái dựng từ cache train đã khóa, không phải đổi model đang phục vụ. [Ngoại kiểm nhỏ](research/swan-v8.json) thất bại. Không chọn ngưỡng theo kết quả. |
| Tân | [Debug](release/UTH-3.0-v8/AntiScamUTH-debug.apk) và [Demo](release/UTH-3.0-v8/AntiScamUTH-demo.apk) ký thử nghiệm v2, che số minh họa. Cài và mở trên UTH35 API 35. Debug xác nhận health từ thiết bị giả lập qua ADB reverse. [Unit](.gradle-local/v8-output/app/reports/tests/testDebugUnitTest/index.html) 23/23; [lint](.gradle-local/v8-output/app/reports/lint-results-debug.html) 0 lỗi, 4 cảnh báo GradleDependency. | Chưa có điện thoại/SIM để nghiệm thu nhận SMS, Family Protection và quyền trên máy thật. Không dùng khóa ký thử nghiệm để phát hành. |
| Hào | Mini SOC có liên kết tín hiệu, trạng thái thiếu dữ liệu và xóa khi đăng xuất. [Chrome thật](research/browser_pdf.py) tải PDF 1.320 byte cấu hình đầy đủ; Core ba lượt SMS → HIGH_RISK → đồ thị → PDF 1.778 byte → logout. Cả hai khớp SHA-256, không thấy chuỗi thử gốc. [A/B](research/survey.md) đã chạy trình duyệt với hủy và nộp 20 câu trên DB tạm. | Chưa có sinh viên tham gia; PDF là bản tóm tắt, đối chiếu hash không chứng minh tác giả. Poster/slide trong gói là bản lịch sử V7, dùng [phụ lục V8](research/PRODUCT-V8.md) cho số liệu mới. |
| Kim | [NetworkX + SQLite](api/intelligence.py), [kiểm tra RBAC](api/test_intelligence.py), [phát hiện theo lượt](research/social-v8.json), [chấm mù](research/blind_workbooks.py), [thử tải](research/webhook-followup.md). [Luồng Zalo cục bộ](api/test_local_flow.py) đi qua AI local; [kiểm tra Core](research/portable.py) với cả hai chế độ. | Chưa cấu hình token Zalo ở backend, không gọi bot thật. Chưa có phép chạy DPAPI ngoài sandbox. Chưa đủ chứng cứ thay WAL mặc định. |

## Kiểm định, phản chứng và quyết định an toàn

1. **Chất lượng và bất định:** ở 20 dB, V7 không lọc sai 31,23%. Lọc chất lượng giữ 89,95%, sai **32,34%**; biên 0,1 giữ 66,52%, sai 24,44%; cả hai giữ 58,72%, sai 25,50%, phát hiện 50% toàn bộ giả. Cổng chất lượng từ chối toàn bộ đoạn ≤1 giây, rủi ro khi đó không xác định. Brier/ECE10 sạch 0,1025/0,1686; nhiễu 0,1967/0,2990. Không coi điểm là xác suất lừa đảo. [Biểu đồ](research/selective-v8.png) · [dữ liệu tổng hợp](research/selective-v8.json).
2. **Ngoài miền:** [ví dụ công bố bởi tác giả SWAN-DF](https://swan-df.github.io/), [khóa trước](research/swan-lock-v8.json), chỉ ba cặp có phụ thuộc, không phải 18 mẫu độc lập. 9 track audio khác nhau sau loại lặp: AUC V6 0,1111 → V7 0,3333; V7 đánh dấu cả 9, FPR 6/6. Không so trực tiếp với AUC 41,91% trước đây. Video ONNX: 6/6 thật bị loại chất lượng, 2 giả bất đồng, 10/18 kết quả nhất quán; TP 2, FN 8, recall có điều kiện 20%, phát hiện gộp **2/12** giả. FPR/AUC **không xác định**. Giải mã + xử lý P50/P95 0,926/1,891 giây. Không nâng lên chức năng kết luận thật/giả.
3. **Can thiệp sớm:** 6 kịch bản rủi ro, 6 đối chứng, không phải dữ liệu nghiên cứu thực địa. Trước hoặc tại lượt yêu cầu hành động, HIGH_RISK từng tin **1/6** → theo ngữ cảnh **6/6**. Tích lũy theo lượt **0/2/6/6** với ngữ cảnh. Không đối chứng nào lên HIGH_RISK nhưng 6/6 từng lên REVIEW. Đồ thị tối đa 100 bản ghi gần nhất đã kiểm toàn vẹn theo vai trò, hai bản ghi trở lên mỗi cạnh, tối đa 12 cạnh. Không trả danh tính. Cùng một hội thoại có thể tạo nhiều bản ghi, không đếm đây là các vụ độc lập.
4. **Đánh giá người thật:** A/B xáo 20 câu, 50/50 không hoàn lại, đo quyết định sai và thời gian theo người, bootstrap 4.000 lần. [Mẫu trống](release/UTH-3.0-v8/Blind-200/) 4 × 50 ca thu thập, 2 × 200 nhãn độc lập, κ trước phân xử theo cặp và CI theo vụ. Đã bổ sung khóa nhãn trước khi chuyển mã ca bất đồng cho người thứ ba, phát hiện sửa sau khóa. Giữ bản đối chiếu bên ngoài; hash không chống được người có quyền sửa cả hash. **Chưa có kết quả A/B hoặc κ thật.**

## Tải webhook hai worker · không đổi production

So sánh trực tiếp trên fixture với khóa AES-GCM tạm vì không có quyền chạy DPAPI ngoài sandbox. Vẫn dùng HMAC, SQLite WAL FULL và ACK sau commit. Không so tuyệt đối với V7. Đo trên handler, không gồm mạng hoặc bot live.

| 300 yêu cầu / 2 worker | P50 | P95 | P99 | Yêu cầu/s | Lỗi | Job |
|---|---:|---:|---:|---:|---:|---:|
| [Đối chứng 1.000 trang](research/webhook-followup.sustained-control.log) | 29,10 ms | 70,18 ms | 96,09 ms | 59,88 | 0/300 | 300 |
| [Thử 2.000 trang](research/webhook-followup.sustained.log) | 32,77 ms | 53,40 ms | 86,82 ms | 58,03 | 0/300 | 300 |

Ba lượt 100 yêu cầu: P95 đối chứng 97,67 / 102,70 / 142,59 ms; thử 50,49 / 65,43 / 55,37 ms. Một lượt pilot 84,72 ms, P99 có lượt tới 195,48 ms, WAL dài tăng khoảng 4,19 → 8,26 MB, thông lượng không tăng ở đợt dài; thứ tự chạy chưa ngẫu nhiên. **Chưa đạt tiêu chí ổn định trên máy đích.** Không hạ assertion, không ACK trước commit. [Kết quả và cách tái lập](research/webhook-followup.md).

## Test và bàn giao

- **Python 93/93, 0 lỗi**: [API 50](research/audio-cache/v8-final-api.log) và [research 43](research/audio-cache/v8-final-research.log). [START_ALL.bat](START_ALL.bat) với --check ở workspace PASS: kiểm hash LFCC và Whisper, ONNX CPU, YARA, hiện diện ClamAV + DB; 6 smoke test nằm trong API, không cộng trùng. [Kiểm PDF](research/check-soc-pdf.cjs) và [UI](research/test-soc-ui.cjs) PASS. Chrome sandbox lần đầu timeout; đã kiểm lại thành công với hồ sơ tạm. Không trộn dữ liệu thử vào nghiên cứu.
- **Go 7/7 hồi quy đích với khóa fixture**, gồm rollback, chống ACK khi commit lỗi, HMAC và ngưỡng 100 ms. [Log đã kiểm](research/webhook-followup.control.log). Không báo lại 29 package V7 như kết quả mới.
- **ZIP V8 Core** 22.232.453 byte, 54 tệp, 404 mục lồng. SHA-256: `d57d57feb91ff0b589e2b56aa198089c63d29bce7ddc1d18f274602f19c97a5e`. [Bộ kiểm](research/handoff_check.py) xác nhận CRC, [manifest](release/UTH-3.0-v8/SHA256SUMS.txt), hash ngoài, đường dẫn và tệp lồng; không phát hiện mẫu bí mật, email, số di động hoặc đường dẫn hồ sơ người dùng. 5 workbook chưa điền. Chỉ đưa tệp trong danh sách chọn, không kèm DB, khóa, log, dataset hoặc bản ghi người tham gia. Quét theo mẫu không thể chứng minh không còn PII trong mọi ảnh/binary. V7 giữ nguyên, không khuyến nghị bàn giao do có số minh họa và phụ thuộc workspace.
- **Khả năng di chuyển:** giải nén vào đường dẫn tạm có khoảng trắng trên E; tạo venv sạch không pip, sao chép đúng 7 dependency đã khóa từ máy hiện tại, chạy launcher --check cả COMPETITION_MODE=true/false, YARA fixture lành tính trả quét chưa đủ khi thiếu ClamAV. Không cài lại dependency; chưa kiểm trình cài bằng Internet hoặc trên PC vật lý thứ hai. Core không kèm AI đa phương tiện, ClamAV, dịch vụ Go, Zalo hay SDK. Chạy [SETUP_CORE.bat](release/UTH-3.0-v8/SETUP_CORE.bat) lần đầu trên máy mới, sau đó [START_ALL.bat](release/UTH-3.0-v8/START_ALL.bat), đặt hai mật khẩu riêng và vào http://127.0.0.1:8091/. Admin/Judge miễn phí, không nhập API key, Judge không có quyền Admin.

## Phản biện và điều kiện tiếp tục

**Tự chấm 72/100**, giữ mức cũ, không phải điểm ban tổ chức. An ninh 19/25 (đã kiểm phân quyền và ẩn danh, chưa có điện thoại thật); nghiên cứu 16/25 (thêm kiểm định khóa trước nhưng thất bại ngoài miền); sáng tạo 16/20 (liên kết theo ngữ cảnh, chưa có bằng chứng tác động); ứng dụng 10/15 (thiếu live và thử người dùng); kỹ thuật 8/10 (chưa chốt độ trễ đuôi); demo 3/5 (chạy gói tách biệt nhưng chưa có máy thứ hai). Điểm yếu đã sửa: cổng mô hình thiếu thành phần, báo gấp nhầm “gặp”, phân xử chưa khóa nhãn, số mẫu APK và ZIP phụ thuộc workspace.

**Cần điều kiện bên ngoài:** điện thoại/SIM và máy thứ hai tin cậy; cấu hình Zalo riêng tại backend và quyền thử bot; môi trường DPAPI được phép; người điều phối, quy trình đồng thuận cho 100 sinh viên/200 hội thoại và corpus mới đủ quyền, metadata độc lập. Không gửi thông tin xác thực vào chat. Không chấm lại VN/SWAN-DF như bộ chưa thấy.

---

## Lịch sử · mốc V7 và trước đó

# Nghiệm thu AntiScam UTH 3.0 · 17/12/2026

**P0 IN_PROGRESS · bản demo nghiên cứu.** 71/71 Python, 29/29 gói Go có test, APK demo và debug đã chạy trên Android 35 giả lập. Không thay model mặc định. Chưa đủ chứng cứ để triển khai thực tế. Các mốc cũ bên dưới (nếu có) là lịch sử.

**Bản giao 02:13** · [ZIP](release/UTH-3.0-v7.zip) · [SHA-256](release/UTH-3.0-v7.zip.sha256) · [Hướng dẫn](release/UTH-3.0-v7/README.md). 31 tệp, 21.630.728 byte, CRC và từng mục SHA-256 đã kiểm. Bản demo sử dụng backend trong workspace, không phải bộ cài độc lập. Không sao chép khóa, kho dữ liệu, model máy chủ hoặc cache vào ZIP.

**Chạy nhanh:** [START_ALL.bat](START_ALL.bat) hoặc thêm `--check` để kiểm tra không mở trình duyệt. Đặt hai mật khẩu khác nhau từ 12 ký tự cho Quản trị và Giám khảo. [INSTALL_ANDROID.bat](INSTALL_ANDROID.bat) cài debug vào đúng một thiết bị tin cậy, dùng `--check-only` để không cài. [Kịch bản](research/PRODUCT-V7.md). Không cần nhập API key. Khi thiếu Zalo vẫn dùng được API, Mini SOC và Android offline.

## Kết quả bốn nhóm

| Nhóm | Kết quả đã kiểm | Chưa đạt |
|---|---|---|
| Hưng | V7 thêm phổ và pha. LA 20 dB nội bộ: AUC 0,5641 → 0,7073 (CI 95% 0,6078–0,7803), recall 19,6 → 33%, FPR 20 → 10,6%. AUC sạch VN 0,9934; LA 0,9755. Context nhận dấu hiệu từ QR/ASR rồi SMS; từ chối suy danh tính từ giọng. | Bỏ sót 335/500 mẫu giả LA 20 dB. VN 20 dB FPR 20,2%. Chưa có external mới cho V7. |
| Tân | [APK debug](release/UTH-3.0-v7/AntiScamUTH-debug.apk) cho gia đình và USB, [demo](release/UTH-3.0-v7/AntiScamUTH-demo.apk) cho SMS offline. Ký v2 bản thử; cài trên API 35. Thử chọn liên hệ, mở dialer, hủy chia sẻ; không gọi, không gửi tin. | Chưa có điện thoại/SIM, kiểm định camera/quyền thật, ký production. Lint 6 → 5 cảnh báo phiên bản, không tắt quy tắc. |
| Hào | Mini SOC giải thích kết quả, phân biệt bộ quét bận/không khớp. [Ảnh chạy thật](research/soc-demo-v7.png), [PDF bằng chứng](research/evidence-demo-redacted.pdf), [poster A3](research/poster-uth-v7-final.pdf), [12 slide](research/slides-uth-v7-final.pdf), [50 câu](JUDGE_QA.md). | Trình chiếu PDF là ảnh raster. Dùng HTML nếu cần truy cập chữ. |
| Kim | Gộp ghi chống spam, tin và outbox; giữ WAL FULL, chỉ ACK sau commit. Giữ bản tạm khi rollback, bỏ spool thừa khi duplicate. Tích hợp cục bộ Zalo, Video ONNX và ClamAV/YARA. [5 bảng trắng](release/UTH-3.0-v7/Blind-200/) đã phân 50 ca thu và 100 lượt chấm/người. | P95 hai worker chưa ổn định. Zalo live và kết quả chấm mù BLOCKED. |

## Đọc kết quả nghiên cứu

- [Báo cáo, giao thức, bảng AUC/EER/F1/precision/recall/FPR/FNR và demo 4 phút](research/PRODUCT-V7.md) · [CI 95%](research/uncertainty-v7.json) · [tách miền](research/shift-v7.json). Không train lại baseline. Đo CPU riêng dự đoán, không gồm audio I/O: p95 VN 2,13 ms, LA 2,01 ms.
- **Khác nguồn**: Hist trên LA eval cũ 2.300 đoạn AUC 0,4191 (CI 95% 0,3866–0,4522). Không dùng LA dev 1.200 hay LA eval đã xem làm test độc lập V7. Chuyên gia V7 chỉ học VN → LA sạch 0,5271; chỉ LA → VN sạch 0,3673. Bộ định tuyến đã học hai miền. Không suy ra tăng external từ so sánh này.
- Cache được đối chiếu SHA-256. Không có vector LFCC/V7 trùng chính xác giữa train và probe qua 4 cặp nguồn; chưa loại trừ bản gần trùng hay thiết bị thu chung. Chỉ có 5 người nói LA ở probe. Cần đăng ký trước partition và giao thức trên nguồn độc lập đủ quyền.
- 447 mẫu SMS nhãn hỗn hợp: F1 0,9478 → 0,9512, McNemar p = 1. Không gọi spam là lừa đảo. Không quy kết hiệu quả từ kịch bản bốn tin.

## Webhook · [số đo gốc đã tách theo lượt](research/webhook-v7.json)

Tải cục bộ có giới hạn: gọi trực tiếp handler, PNG nhỏ có chữ ký, 10 liên hệ, 100 yêu cầu/lượt; không gồm mạng, bot thật, xử lý media nền hoặc AI. Trước tối ưu: hai worker từng đạt 135,42 ms và lên 206,25 ms khi tải nền. Sau gom commit nhưng trước gộp lượt ghi: 92,97 ms. Sau bản vá cuối, lượt kiểm tra phục hồi: 67,43 ms (hai worker). Test ngưỡng gốc p95 38,58 ms <100 ms. Không chỉnh assertion.

| Worker / lượt lặp | P50 ms | P95 ms | P99 ms | yêu cầu/s | Lỗi | Job |
|---|---:|---:|---:|---:|---:|---:|
| 1 / 1 | 41,58 | 68,76 | 77,01 | 22,27 | 0/100 | 100 |
| 2 / 1 | 33,79 | 84,73 | 98,61 | 50,90 | 0/100 | 100 |
| 1 / 2 | 37,09 | 66,94 | 91,10 | 24,80 | 0/100 | 100 |
| 2 / 2 | 39,62 | 68,09 | 148,71 | 46,01 | 0/100 | 100 |
| 1 / 3 | 27,89 | 53,23 | 68,21 | 32,35 | 0/100 | 100 |
| 2 / 3 | 29,44 | 84,93 | 92,67 | 57,32 | 0/100 | 100 |

**FAILED mục tiêu ổn định <80 ms**: chỉ 1/3 lượt lặp hai worker đạt; không gộp phân vị, không chọn lượt tốt nhất. 600/600 job trong loạt lặp. Trên lượt đo từng giai đoạn sau gộp ghi, trước vá phục hồi, hai worker dùng 51 commit/100 yêu cầu; p95 SQL 1,33 ms, spool 1,17 ms, commit 75,68 ms. Phân vị từng giai đoạn không cộng được. Ưu tiên đo độ trễ đồng bộ ổ đĩa trên máy trình diễn, không đổi mức ghi bền.

## Kiểm thử và lỗi đã sửa

| Phạm vi | Kết quả |
|---|---|
| Python | PASS 39 API + 6 model + 26 research. 6 smoke test của lệnh khởi động có trùng, không cộng thêm. |
| Go | PASS 29 gói có test, gồm 18 chạy và 11 cache. Bộ cuối có store, messaging, webhooks và API. Test giữ dữ liệu khi rollback thất bại trước bản vá, sau sửa đã qua cả retry và duplicate. |
| Android | PASS 23/23 unit; HTTP JVM 8/8 ở mốc trước, không cộng lại. Lint 0 lỗi/5 cảnh báo AndroidX cần nâng SDK/AGP đồng bộ. Instrumentation 4 fixture chính, 4 fixture model, 5 tình huống lưu trữ và migration. Sai số tối đa 8,33×10⁻¹⁷, trung bình suy luận 4,49 ms, nạp 376,93 ms trên giả lập. |
| Android → API | ADB reverse 8091 + health trên máy ảo. Trước vá giao diện Family đã đăng nhập Judge và kiểm tra SMS qua USB giả lập; đã thử lại cài và health sau vá. Không coi đây là điện thoại thật. |
| Web và kho | Chrome với API thật, 4 tin minh họa → HIGH_RISK, xuất 1.985 byte, SHA-256 718a8eb1a5737d46f6d8d83c62b4d16c5c823f06fe8ee66535f46fec5e9ca938 khớp độc lập. Đăng xuất, phân quyền và tách kho. Windows.Data.Pdf render 14 trang. Giao diện mock kiểm tra lỗi 429, bộ lọc, lịch sử và tải lên. |
| Quét tĩnh | Trước sửa có timeout khi nạp lại chữ ký. Sau sửa tái sử dụng worker libclamav 1.5.5 riêng, không cổng nghe, kiểm tra main/daily/bytecode. Một lượt nạp ~8,39 s, quét APK nhóm lần đầu ~9,37 s, lặp ~9,67 ms có cache, không phải benchmark tổng quát. EICAR được cả hai máy quét nhận diện. Chỉ thử EICAR và fixture vô hại. Không khớp hay thiếu máy quét không chứng minh an toàn. |
| Video | PASS xác minh SHA trọng số, MP4 không mặt và mặt minh họa qua bộ dò thật + ONNX CPU. Không có số đo độ chính xác, đồng bộ môi–âm thanh hoặc xác minh C2PA. [Giấy phép](research/audio-cache/video-guard-v2/LICENSE) nghiên cứu phi thương mại, không đóng gói trọng số. |
| Quyền và Zalo | Admin/Judge không hạn mức thương mại, không ví hoặc API key trong app cả hai chế độ. Vẫn xác thực, giới hạn tốc độ và phân quyền; Judge không phải Admin. Đã thử getMe/getWebhookInfo/getUpdates/sendMessage qua transport cục bộ với xử lý AI tại máy. Không có token backend trong môi trường chạy, không gửi tin thật. |

**Giới hạn nghiệm thu:** các nhánh được nối và thử cục bộ theo từng luồng; không tuyên bố một phiên end-to-end trên điện thoại và Zalo thật. Chưa có 200 ca thật. Hai người chấm độc lập, người thứ ba phân xử; khóa dự đoán trước chấm, kiểm nhóm loại trừ, báo κ từng cặp và CI theo vụ. Không dùng số liệu thử làm kết quả khoa học.

**Điểm nội bộ giữ 72/100 → 72/100**, không phải điểm của ban tổ chức: an ninh 19/25 (chưa đánh giá thiết bị thực), nghiên cứu 16/25 (thiếu external mới), sáng tạo 16/20 (đã có kết hợp ngữ cảnh, chưa có thử nghiệm người dùng), ứng dụng 10/15 (chưa chạy live), kỹ thuật 8/10 (độ trễ đuôi), demo 3/5 (chưa diễn tập trên máy đích).

**Cần hỗ trợ sau phiên:** thiết bị cho phép USB, cấu hình bot riêng ở backend và ID thử được phép, nguồn âm thanh/video độc lập có giấy phép, 200 hội thoại có đồng thuận đã ẩn danh. Không gửi khóa vào chat. Không xóa bản C; 12 cấu hình và lệnh chạy đã kiểm tra không trỏ về bản dự án cũ, nhưng venv vẫn dùng Python nền cài trên C. Không hiểu đây là chứng nhận có thể xóa thư mục cũ.

## Minh chứng để tiếp quản

- [API](research/audio-cache/final-api-v7-worker.log), [model](research/audio-cache/final-model-tests-v7-worker.log), [research](research/audio-cache/final-research-v7-product.log), [Go](research/audio-cache/go-final-admission-v7.log). Các dòng ADB trong log unittest research là fixture; nghiệm thu giả lập ghi riêng tại [Tân](research/tan-status.md).
- [Phục hồi webhook](research/audio-cache/load-v7-recovery.log), [tải lặp](research/audio-cache/load-v7-repeat.log), [profile](research/audio-cache/profile-admission-v7.log). Tham chiếu [Hưng](research/hung-status.md), [Tân](research/tan-status.md), [Hào](research/hao-status.md), [Kim](research/kim-status.md) trước khi chạy tiếp.
- Không có tác vụ GPU nặng chờ xử lý; không tải lại dữ liệu, không thay checkpoint, không push/merge. Không tự dọn 16,46 GB cũ trên C. Đọc [việc tiếp theo](NEXT_TASK.md) trước khi sửa.

---

## Lịch sử trước bản V7 · không dùng thay số liệu trên

## Nghiệm thu 17/12/2026 · sau khi cài SDK 35

**P0 IN_PROGRESS.** Chưa triển khai P1. Không thay v1 hoặc model mặc định. Không gộp kết quả từ holdout nội bộ với LA eval 2.300 đoạn. Điểm tự đánh giá giữ 72/100: có thêm kiểm thử, chưa có xác nhận thiết bị thật, bot thật hay generalization đáng tin cậy.

### Android

**DONE build**, [debug USB có nhận chia sẻ](release/android-share/AntiScamUTH-debug.apk), [demo](release/android-share/AntiScamUTH-demo.apk), [hash APK](release/android-share/SHA256SUMS.txt). Chữ ký v2 hợp lệ cho debug và demo, release chưa ký. 21/21 unit, 8/8 kiểm tra HTTP JVM dùng transport của ứng dụng và API loopback thật. Lint 0 lỗi, cảnh báo 11 → 6 (phiên bản dependency). Không cập nhật dependency hàng loạt. ADB không có thiết bị được cấp quyền. **BLOCKED thiết bị:** chỉ debug có nhận PNG/JPEG/WAV/FLAC qua Share và gửi sau đồng ý; không coi kiểm tra JVM là nghiệm thu ứng dụng cài trên điện thoại. [Chi tiết](research/tan-status.md).

### Deepfake Audio

**Không có điểm external mới.** Kết quả trên LA eval độc lập trước đó vẫn là AUC 0,4191. Đối chứng mới chỉ dùng các partition train hiện có, giữ riêng người nói và A05/A06, không dùng lại 1.200 LA dev hay 2.300 LA eval để lựa chọn. V4 trộn 14.408 VN và 2.760 LA; V5 định tuyến theo âm học; V6 thêm nhiễu. [Minh chứng và CI95](research/hung-status.md) · [biểu đồ](research/domain-evidence-v6.png).

| ROC-AUC giữ lại | V4 trộn | V5 định tuyến | V6 thêm nhiễu |
|---|---:|---:|---:|
| VN sạch |0,9859|0,9890|0,9887|
| VN 20 dB |0,5437|0,7664|0,8368|
| LA sạch |0,7720|0,9485|0,9442|
| LA 20 dB |0,5608|0,5484|0,5641|

V6 LA 20 dB recall 19,6%, FPR 20%, CI95 AUC 0,4345–0,6674. Không triển khai. Chưa có bằng chứng thay thế phép thử trên một corpus mới.

### Webhook Go

**PASS 29/29 package có test** ở lượt tích hợp toàn Go không cache (-p 1 -count=1 ./...). [Log cục bộ](research/audio-cache/go-integration-uth-v4.log).

Đo handler Messenger thật trong fixture SQLite WAL/FULL, 100 yêu cầu ảnh, 10 liên hệ, không đo mạng hay thời gian xử lý xong media. Sau khi xếp hàng các thao tác ghi trên mỗi DB, kiểm thử đồng thời đếm đủ 8/8 thay vì 1/8. Không thay điều kiện kiểm thử.

| Tải | p50 ms | p95 ms | p99 ms | yêu cầu/s | lỗi | job đã lưu |
|---|---:|---:|---:|---:|---:|---:|
| Mốc cũ 2 worker |55,55|203,85|788,35|18,33|0%|100|
| Mới 1 worker |55,49|72,69|100,14|18,09|0%|100|
| Mới 2 worker |98,46|135,42|178,44|19,23|0%|100|
| Mới 2 worker khi máy bận |154,77|206,25|550,50|11,89|0%|100|
| Xác nhận 1 / 1 worker |56,69|162,87|390,69|12,65|0%|100|
| Xác nhận 1 / 2 worker |111,57|159,49|776,89|15,46|0%|100|
| Xác nhận 2 / 1 worker |55,45|81,00|112,26|17,09|0%|100|
| Xác nhận 2 / 2 worker |132,01|179,31|247,99|14,74|0%|100|

P95 hai worker giảm khoảng 33,6% trong lượt nhẹ tải, **chưa dưới 80 ms**. Bài test gốc p95 66,65 ms khi giảm tải, nhưng 246,02 ms lúc tranh I/O. Không coi một lần pass là cam kết hiệu năng. [Chi tiết](research/kim-status.md).

Hai lần xác nhận sau khi dừng training: bài test gốc PASS 67,51 và 98,99 ms; harness 2 worker 159,49 và 179,31 ms, 200/200 job. Mốc 135,42 ms là lượt tốt nhất, không phải giá trị bảo đảm. Không cộng các phân vị giữa các lần chạy.

### Web, Zalo và bằng chứng

- Một phiên thử PDF thoát lỗi ở bước dọn thư mục tạm do sandbox Windows; còn SQLite thử 16 KiB trong vùng temp sandbox C, chỉ có metadata giả lập, không phải DB dự án. Không xóa thủ công trên C. Các lần thử sau thoát bình thường. Ba APK mới đã đối chiếu lại SHA-256 thành công.

- Python: **40/40** (29 API, 6 model, 5 research), Node kiểm thử xuất PDF đạt. Trình duyệt thử Owner/Judge, xác minh bằng chứng, lịch sử điều tra, phản hồi khi người nhận không khớp và xóa trạng thái khi đăng xuất. Không hiển thị trường quản trị trong Judge. Phiên và số liệu tách vai trò. Dùng [demo local](START_DEMO.bat) theo [hướng dẫn](DEMO_GUIDE.md).
- [PDF mẫu](research/evidence-demo-redacted.pdf) xuất từ 4 sự cố giả lập, kiểm tra byte trong trình duyệt và SHA-256 bên ngoài; thay 1 byte bị từ chối. [Giới hạn](research/hao-status.md): SHA-256 không phải chữ ký; chưa xác nhận cơ chế lưu xuống đĩa của trình duyệt tích hợp. Không ghi nội dung gốc vào PDF.
- Zalo **BLOCKED live** vì thiếu cấu hình. Luồng polling thay transport: getMe → getWebhookInfo → getUpdates → hai lượt phân tích thực → sendMessage, bỏ tin trùng. Fixture HTTP ảnh chạy QR/OCR, nối ngữ cảnh và ghi metadata Vault; voice chạy mô hình có sẵn cục bộ. Không xác nhận được máy chủ, định dạng tệp thực hay độ trễ nền tảng.
- [Hiệu chỉnh VN dev](research/calibration-v4.json): chỉ 4/39 speaker có nhãn spoof; 3/5 fold không có mẫu giả. [Đối chứng bốn fold](research/calibration-balanced-v4.json) phân đều speaker có mẫu giả, cân lớp khi fit. ECE10 Boost sạch 0,0434 → 0,0323 nhưng Brier 0,0916 → 0,0929; 20 dB ECE10 0,0311 → 0,0405. Không đưa điểm đã hiệu chỉnh vào ứng dụng.

---

## 16/12 · Android SDK 35
Cập nhật sau báo cáo: SDK 35 đã cài; [APK demo](release/AntiScamUTH-demo.apk) và debug đã xác minh chữ ký. Release chưa ký. Unit 18/18, lint 0 lỗi 11 cảnh báo, chưa thử máy thật. Thông tin thiếu SDK dưới đây là lịch sử.

# AntiScam UTH 3.0 · 16/12/2026 · kiểm thử trên E

**P0 IN_PROGRESS — giữ model hiện tại, chưa có APK.** Điểm nội bộ giữ 72/100 (an ninh 19/25, nghiên cứu 16/25, sáng tạo 16/20, ứng dụng 10/15, kỹ thuật 8/10, demo 3/5). Chưa có cơ sở nâng điểm: xác minh tại máy thật, tổng quát hóa và độ trễ đuôi chưa đạt.

## Hưng — DONE phép đo, FAILED tiêu chí xuyên nguồn

Hai bộ phân loại cùng LFCC, 20.042 đoạn VN train và một biến đổi mỗi đoạn, ngưỡng 0,5 khóa trước khi chấm. LR đối chứng khác baseline v1. Không lấy AUC CV train 0,9788 hoặc LA dev 1.200 cũ làm đối chứng trực tiếp. [Giao thức](research/paired-lock-v3.json) · [kiểm tra speaker, PCM, phân tích attack](research/hung-status.md).

| Dữ liệu / classifier | AUC | EER | Precision | Recall | F1 | FPR | FNR |
|---|---:|---:|---:|---:|---:|---:|---:|
| VN dev LR | .8405 | .2667 | .7080 | .9133 | .7977 | .3767 | .0867 |
| VN dev Hist | .9374 | .1500 | .7602 | .9300 | .8366 | .2933 | .0700 |
| LA eval LR | .2636 | .6750 | .2656 | .3938 | .3172 | .7799 | .6063 |
| LA eval Hist | .4191 | .5406 | .3316 | .5948 | .4258 | .8590 | .4052 |

[LA cm.eval](research/paired-la-v3.json) 2.300 mẫu/67 speaker, không phải toàn bộ corpus. AUC Hist CI95 theo speaker [0,3866; 0,4522], chênh lệch với LR [0,1259; 0,1856]. A09–A18 có kết quả rất khác nhau; chưa cô lập được tác động nguồn, speaker và kỹ thuật giả. Không đảo điểm, không chọn lại ngưỡng, không tái sử dụng như test mới. [VN dev](research/paired-vn-v3.json) 600 mẫu/39 speaker; Δ AUC CI95 [0,0524; 0,1789]. Classifier CPU p50/95/99 ms: LR 0,073/0,087/0,172; Hist 0,250/0,273/0,349, không bao gồm trích đặc trưng và ASR.

[Augmentation](research/clean-ablation-v3.json) AUC 20 dB 0,7497 → 0,8053, μ-law 0,8581 → 0,8666; sạch 0,9515 → 0,9374, ngắn 0,9091 → 0,8998. Recall 20 dB 87,67% nhưng FPR 44%. [Hist cân trọng số](research/mix-hist-v3.json) VN train → thêm 3.200 LA train: VN dev 0,9476 → 0,9409. Không chứng minh tăng tổng quát hóa. Không có định danh liên corpus để loại mọi trùng lặp hay chứng minh không có shortcut.

## Kim — tải cục bộ và Zalo

Hồi quy không cache sau sửa: toàn package Go store PASS 266,081 s, webhooks PASS 92,061 s. Không phải toàn bộ module Go.

[Harness](zalo-integration/AntiScamUTH-Zalo/go/internal/webhooks/load_local_test.go): UTH_LOCAL_LOAD=1, Go -count=1, mỗi mức 100 ảnh nhỏ qua handler Messenger, 10 liên hệ, kiểm đếm outbox. Không phải HTTP Internet hay Zalo live. Bật SQLite IMMEDIATE để đặt quyền ghi trước đọc, giữ WAL/FULL, gộp truy vấn trạng thái chặn. Không đổi assertion. Chưa tách riêng chi phí mỗi thay đổi; cần theo dõi các transaction khác vì cấu hình áp dụng toàn DB.

| Lần chạy / worker | p50 ms | p95 ms | p99 ms | yêu cầu/s | lỗi | jobs |
|---|---:|---:|---:|---:|---:|---:|
| Trước / 1 |54,92|86,31|116,38|17,96|0%|100|
| Sau / 1 |46,68|67,51|106,56|18,85|0%|100|
| Trước / 2 |55,42|66,92|103,90|35,72|98%|2|
| Sau / 2 |55,55|203,85|788,35|18,33|0%|100|

Lượt lỗi không phải thông lượng thành công. Test gốc p95 checkpoint 99,43 ms, trước sửa 116,36 ms FAILED, sau sửa 80,55 ms PASS ngưỡng 100 nhưng chưa đạt ổn định <80. Chưa nghiệm thu thời gian worker xử lý xong media.

**Zalo live BLOCKED:** không có ZALO_BOT_TOKEN. Cần cấu hình backend và ID demo được phép, không gửi khóa qua chat. [Kiểm thử](research/kim-status.md): 9/9 test mục tiêu Python đạt, gồm phiên, ngữ cảnh, polling và sendMessage giả lập, replay, consent, blind. Không chạy lại cả 29 test. Chưa có 200 ca thật; [công cụ](research/blind_v3.py) kiểm giao mã vụ nếu cấp danh sách train/dev.

## Tân và Hào

- [Android](research/tan-status.md): JDK 17, Gradle 8.7, 18/18 JUnit và 6/6 Java. **BLOCKED** cài công cụ Google vào E:/AndroidSDK do quyền tải/ghi bị từ chối. Cần cho phép cài và tự xem, chấp nhận giấy phép khi [script](research/android-sdk.ps1) gọi sdkmanager --licenses. Chưa compile Compose, chạy lint, tạo APK hay thử trên thiết bị.
- [Demo](START_DEMO.bat) thật với kho tạm, 6 smoke test đạt. Web → API → đánh giá tin nhắn và ngữ cảnh → SOC cho cả hai vai trò; xác minh Vault riêng qua HTTP (byte, SHA-256, thu hồi phiên). Không yêu cầu API key. Chưa kiểm end-to-end Android hoặc Zalo. In giả lập ẩn nội dung và đăng nhập, giữ danh sách; trình duyệt tích hợp không hỗ trợ Page.printToPDF, chưa có PDF sự cố đã xác thực.
- [Poster A3](research/poster-uth-paired.pdf) và [slide 12 trang](research/slides-uth-paired.pdf) dạng ảnh. Kiểm tra MediaBox, số trang, EOF và ảnh hai trang cập nhật LA eval. [Kịch bản](research/hao-status.md). Số liệu ở biểu đồ cũ thuộc thí nghiệm trước, không thay thế so sánh ghép cặp trên.
