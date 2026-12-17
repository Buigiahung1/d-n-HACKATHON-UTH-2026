## 17/12/2026 · V8 · Mốc tiếp tục (thay trạng thái cũ bên dưới)
- DONE gói [Core V8](release/UTH-3.0-v8/README.md), công cụ A/B, chấm mù, đồ thị, kiểm định [audio/video](research/PRODUCT-V8.md), Android giả lập và Chrome. [Báo cáo](OVERNIGHT_REPORT.md). Không chạy lại trừ hồi quy.
- FAILED chuyển miền và kiểm soát báo nhầm. PENDING khóa tập phát triển mới có quyền, tách nguồn/ID/cặp/codec; chỉ hiệu chỉnh trên dev tách biệt. Tiêu chí: báo coverage theo lớp, rủi ro trên phần được giữ và bắt giả toàn bộ, CI theo cụm; cần cả hai lớp có điểm mới tính AUC. Không thay model.
- BLOCKED SLA thật: cần môi trường DPAPI được phép, so sánh xen kẽ WAL 1.000/2.000 trang, mỗi lượt P95 <80 ms, đủ job, 0 lỗi, giữ FULL và rollback.
- BLOCKED máy thứ hai, SIM, bot riêng và dữ liệu đồng thuận. Nghiệm thu bằng cài mới + --check, USB health, đăng nhập/thu hồi đúng quyền, Zalo đúng đích đã cho phép, A/B đủ 50/50 và 200 ca khóa nhãn trước phân xử.

## 17/12 · V8 sau kiểm thử
- IN_PROGRESS: đóng gói core V8 theo danh mục, kiểm SHA-256/CRC, quét tệp lồng và chạy từ ZIP giải nén chỉ với dependency khai báo.
- PENDING: thu dữ liệu độc lập tiếp theo; không dùng lại tập V8 để chỉnh ngưỡng. Chỉ chạy thử thật khi có thiết bị/quyền/dữ liệu.

## 17/12 · V8
IN_PROGRESS ghép đồ thị trong Mini SOC, đo phát hiện sớm, hoàn thiện phân xử mù, kiểm thử trình duyệt, đóng gói và hướng dẫn máy khác. Không chấm lại cm.dev/SWAN-DF như tập chưa thấy. Giữ model mặc định.

## 17/12 · 02:13 · Checkpoint V7

Mở [kết quả](OVERNIGHT_REPORT.md) trước; các mục cũ bên dưới đã được thay thế nếu khác nhau.
1. FAILED độ trễ ổn định. PENDING đo đuôi flush WAL trên máy đích theo [profile](research/profile_webhook.py), cùng tải 1/2 worker, ít nhất 3 lượt. Đạt khi từng lượt p95 <80 ms, 0 lỗi, đủ 100 job/lượt, không mất dữ liệu khi rollback, không hạ FULL hoặc ACK sớm. Không lặp benchmark nếu không thay môi trường hay giải pháp.
2. BLOCKED ngoại kiểm V7: cần nguồn thứ ba đủ quyền, tách vụ/nguồn/người nói, khóa cấu hình trước khi mở nhãn. Không dùng LA dev 1.200, eval 2.300 hoặc probe cũ làm test mới. Không thay model mặc định.
3. BLOCKED điện thoại/SIM, bot riêng cấu hình tại backend, 200 hội thoại thật và video hợp lệ. Tiêu chí: health USB + login/thu hồi + chia sẻ chủ động, getMe/poll/send đúng ID được phép, chấm mù sau khóa và phân xử. Không gửi tin thật khi chưa được phép.
4. PENDING nâng AndroidX cùng SDK/AGP trên nhánh tương thích khi chuyển khỏi SDK 35; còn 5 cảnh báo. Không ghi đè APK/ZIP đã giao. [Hướng dẫn](release/UTH-3.0-v7/README.md).

## 17/12 · 02:10
IN_PROGRESS đóng gói V7: giữ nguyên APK, loại dữ liệu thật/khóa/cache, đối chiếu archive và SHA-256. PENDING nguồn ngoài, độ trễ ghi đĩa. Không chạy lại toàn bộ test nếu không thay code.

## 17/12 · 02:04
IN_PROGRESS kiểm tra lệnh khởi động, đóng gói có kiểm hash. BLOCKED kết quả mù khi chưa có 200 ca thật; bảo quản riêng SHA dự đoán trước lúc giao chấm.

## 17/12 · 02:00
IN_PROGRESS nghiệm thu Go và tài liệu bản giao. BLOCKED external mới: cần nguồn đủ quyền thứ ba, khóa speaker, source và attack trước đánh giá. Không chọn lại ngưỡng từ probe.

## 17/12 · 01:55
IN_PROGRESS nghiệm thu Python/Go và phát hành ngoài các artifact cũ. PENDING phân tích độ trễ đuôi WAL, kiểm định ngoài nhóm train V7. Không dùng kết quả 67,43 ms riêng lẻ để tuyên bố đạt ổn định.

## 17/12 · 01:37
IN_PROGRESS: loại việc nạp lại chữ ký ClamAV trên mỗi POST; xác minh EICAR và APK bằng cùng worker, xử lý timeout không trả an toàn. Sau đó nghiệm thu Python và gói phát hành. Không chạy lại Go/Android nếu mã không đổi.

## 17/12 · Sản phẩm thực nghiệm
IN_PROGRESS: nghiệm thu trên UTH35, Excel mù, benchmark sau rút ngắn khóa ghi và đóng gói. PENDING: dữ liệu ngoài chưa quan sát, kiểm định video có đồng thuận. Không chạy lại V7 trên cùng partition.

## 17/12 · [Điểm tiếp tục](OVERNIGHT_REPORT.md)
1. IN_PROGRESS: đo riêng thời gian chờ ghi/commit WAL và chuẩn bị spool khi có 2 worker. Giữ FULL và chỉ ACK sau commit. Mục tiêu p95 dưới 80 ms, không mất job, giữ test đếm đồng thời 8/8.
2. IN_PROGRESS: thử corpus độc lập được phép sử dụng. V4–V6 chỉ giữ lại speaker/attack trong train. Không dùng LA dev/eval cũ hay các fold này như test mới. Đánh giá nhiễu và báo giả trước khi chọn ứng viên.
3. BLOCKED: cần thiết bị Android qua ADB, cấu hình bot thật ở backend, 200 ca có đồng thuận. [Quy trình](DEMO_GUIDE.md). Kiểm tra tải PDF trên trình duyệt thường. P1 PENDING đến khi P0 ổn định.

## 16/12 · Android SDK 35
PENDING: thử [APK demo](release/AntiScamUTH-demo.apk) trên thiết bị Android API 26+, kiểm tra offline, camera, SMS và quyền. Không cần cài lại SDK. Release cần khóa phát hành riêng.

## 16/12 · [Nghiệm thu mới nhất](OVERNIGHT_REPORT.md)
PENDING: giảm p95 hai worker, kiểm thử toàn Go cho cấu hình transaction, kiểm chứng PDF sự cố. LA eval 2.300 đã mở, không dùng để chọn model. Chờ SDK và Zalo.

## 16/12 · tích hợp P0
PENDING: kiểm chứng boosting tách nguồn, đo webhook tranh I/O, thử demo tương tác và PDF. P1 chờ P0.
Checklist và minh chứng: [Hưng](research/hung-status.md) · [Tân](research/tan-status.md) · [Hào](research/hao-status.md) · [Kim](research/kim-status.md).

## Ưu tiên 3.0 · xem [điểm chưa đạt](KNOWN_ISSUES.md)
1. So sánh cửa sổ 4s với nhiều cửa sổ, augmentation codec/noise trên train, CV tách speaker và nguồn. Khóa model, tiền xử lý, ngưỡng và hash trước test độc lập. Không chọn theo LA dev.
2. Profile webhook khi tranh I/O. Đo ngữ cảnh và fusion trên dữ liệu có đồng thuận. Kiểm thử thiết bị/Zalo khi có điều kiện. Không dọn C tự động.

## Tiếp từ bước xác minh E

- Đọc mốc xác minh mới trong [PROGRESS](PROGRESS.md). Không lặp migration, không tải lại dữ liệu hoặc ghi đè baseline.
- P0 Android: [bootstrap SDK](research/android-sdk.ps1) mặc định cài trên E; cần người dùng xem và chấp nhận giấy phép SDK trước khi build/test camera, QR và dial. P0 Zalo live: cần token bot thử nghiệm, HTTPS và CDN được xác minh; không tự mở URL đầu vào.
- Audio: giữ nguyên baseline và khóa ASVspoof LA. Thử tổng quát hóa bằng split theo speaker/nguồn và corpus dev mới được phép sử dụng; không chọn theo LA dev. [CV nội bộ](research/lfcc-speaker-cv-2026-12-16.json) không ủng hộ bỏ LFCC mean; [đối chứng đa nguồn](research/lfcc-source-mix-2026-12-16.json) không ủng hộ trộn cân bằng hai corpus với LFCC hiện tại.
- Bản cũ C chỉ được xóa khi có xác nhận riêng; không động tới Python/JDK hệ thống hay thư mục Downloads cha.

## Checkpoint trước lần xác minh này · 2026-12-16

- COPY VERIFIED trước khi sửa launcher: 59.823 file / 16.464.079.226 byte, 7.235 thư mục; SHA-256 hai phía khớp toàn bộ. Giữ nguyên C. Chỉ dùng E cho cache, dữ liệu, log và checkpoint mới. Bằng chứng: E:/AntiScamUTH-migration/verification.json, sha256.jsonl, post-migration.json, relocated-launchers.json.
- E: hai SQLite quick_check OK; pip check OK; API 18/18 và model 6/6. Inference thật: SMS HIGH_RISK, audio VN REVIEW, có điểm LFCC và Matched; Whisper local, CUDA. Go 28/29 package có test đạt; TestWebhookMediaPathP95Under100ms báo 127,1602 ms / 20 request, yêu cầu <100 ms; chạy riêng trượt 3/3. Xem go-final.log và webhook-latency.log. Android chưa build (SDK), Zalo live chưa có token.
- ASVspoof 2019 LA đã tiếp tục từ byte 762314752 trên E, đủ 7640952520 byte, MD5 khớp Zenodo 30c98f11d8b2bc21f2c257bfd78bb5c5. SHA-256 208a7e4e3913f8c75ae1afd19bf32a5b29ae68435e9e30e23e5e98b6a155e4ec. Không tải lại. External LA dev 1200 mẫu / 20 speaker: AUC clean LFCC 0,3595, Matched 0,3418. Nhãn và phương pháp khớp protocol; không đảo điểm, không tune, không thay baseline. Xem EXTERNAL-ASV.md và ROBUSTNESS.md trong research.
- Tiếp theo: profile đường ghi webhook, giữ độ bền SQLite và ngưỡng kiểm thử, chạy lại Go; nghiên cứu lệch miền bằng train/dev VN, không dùng LA dev chọn model. Chưa train mới sau yêu cầu migration. Các ghi chú tạm dừng phía dưới là lịch sử.

Đọc research/checkpoints.md và research/PHASES.md. Không train lại hoặc chỉnh tiếp trên validation. Ưu tiên đặt ANDROID_HOME tới SDK 35 hợp lệ, build/test camera và dial; thử bot riêng với token, HTTPS và host media đã xác minh. Tiếp: external corpus có nhãn scam độc lập, mapping source audio, chiến dịch đa lượt consent, đánh giá ghép kênh. Chưa phát hành.
