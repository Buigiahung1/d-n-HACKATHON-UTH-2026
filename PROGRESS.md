## 17/12/2026 · V8 · DONE đóng gói và kiểm tra Core
[ZIP](release/UTH-3.0-v8.zip) 54 tệp + 404 mục lồng, CRC, SHA-256, mẫu PII/secret: 0 phát hiện. Giải nén riêng trên E, launcher --check PASS hai chế độ với đúng 7 thư viện đã khóa; YARA nhận biết thiếu ClamAV. Chrome thật kiểm ba lượt SMS → đồ thị → xuất PDF → logout. Workspace --check PASS; 6 test không cộng trùng vào 93/93. [Tổng nghiệm thu, hạn chế và điểm](OVERNIGHT_REPORT.md) · [Máy khác](release/UTH-3.0-v8/README.md).

## V8 · Tích hợp và nghiệm thu cục bộ · 17/12/2026
- DONE: Python API 50/50, research 43/43 (v8-final-*.log trong cache E). Node PDF và trạng thái tải lên PASS, Chrome tải PDF thật 1.320 byte, khớp SHA-256 và che dữ liệu. Đồ thị chỉ lấy sự cố của vai trò đăng nhập.
- DONE công cụ: [A/B](research/survey.md) đã thử hủy, gửi đủ 20 câu bằng trình duyệt trên DB tạm; [đánh giá mù](research/blind_workbooks.py) khóa dự đoán, hai nhãn và phân xử. Không có kết quả người thật.
- DONE: hai APK V8 đã che số minh họa, xác minh chữ ký v2, chạy AVD 35 và kiểm tra reverse về backend. 23/23, lint 0 lỗi/4 cảnh báo. [Webhook](research/webhook-followup.md) đã đo cô lập; không đổi cấu hình thật.

## 17/12 · V8 · AI và đo độc lập
DONE [935 đoạn VN khóa trước](research/SELECTIVE-V8.md), [pilot SWAN-DF](research/swan-v8.json) cho cả video và audio, [kiểm định](research/test_swan_eval.py) 3/3. Quality Gate không kết luận nếu model phụ lỗi/không đồng thuận; 9/9 test gate, media và luồng local. [A/B](research/survey.md) 5/5 test, chưa có sinh viên. [Webhook](research/webhook-followup.md) chỉ thay đổi trong phép đo, không sửa cấu hình mặc định.

## 17/12 · 02:13 · Bản giao đã kiểm
DONE [ZIP 31 tệp](release/UTH-3.0-v7.zip), [hash](release/UTH-3.0-v7.zip.sha256) và [nghiệm thu chi tiết](OVERNIGHT_REPORT.md). Đã mở lại ZIP, so CRC và SHA-256 từng tệp, xác nhận phiếu mù trắng và link nội bộ. P0 IN_PROGRESS; chỉ 1/3 lượt lặp hai worker dưới 80 ms. Giữ nguyên model, kho chứng cứ, phiên bản trước.

## 17/12 · 02:10 · Nghiệm thu
DONE 71/71 Python (39+6+26), 29/29 Go (18 chạy, 11 cache), 23 Android unit, Chrome tải và đối chiếu PDF thật, 14 trang PDF mở bằng Windows.Data.Pdf, [ảnh thực](research/soc-demo-v7.png), [50 câu](JUDGE_QA.md), START_ALL --check. IN_PROGRESS đóng gói theo danh sách tệp cho phép.

## 17/12 · 02:04 · Đánh giá mù
DONE [công cụ](research/blind_workbooks.py) từ chối phiếu thừa cột hoặc sai phân công ngay trước khi khóa; xuất Cohen κ từng cặp thực, ma trận nhầm lẫn, F1, precision, recall, FPR/FNR và CI theo vụ. 5/5 test Excel + số học đạt, không sinh 200 hội thoại.

## 17/12 · 02:00 · Hưng
DONE Python 39 API + 6 model + 17 research, thêm [3 test](research/test_shift_v7.py) sau mốc này. [Đo lệch miền](research/shift-v7.json) từ cache V7 đã so SHA: 0 trùng vector LFCC/V7 giữa train và probe, 4 cặp nguồn. VN-only → LA sạch 0,5271; LA-only → VN sạch 0,3673. Không fit lại.

## 17/12 · 01:55 · Media và Mini SOC
DONE quét ClamAV tái sử dụng tiến trình (EICAR + APK), video MP4 qua ONNX, giao diện phân biệt không khớp/không khả dụng (đã qua trình duyệt). DONE giao dịch chung chống spam + message + outbox, rollback giữ bản tạm gốc để thử lại và không rò spool khi trùng. [Test phục hồi](research/audio-cache/load-v7-recovery.log) và [3 lần đo](research/audio-cache/load-v7-repeat.log), đủ 600/600 job. IN_PROGRESS nghiệm thu sau thay đổi.

## 17/12 · 01:37 · Tích hợp cục bộ
DONE Go final 29/29 packages (có dùng cache), [đo tải](research/audio-cache/load-v7-isolated.log) · 2 workers p95 92,97 ms, 100/100 jobs, mục tiêu <80 FAILED. DONE Android 23/23, lint 0/5, [APK](release/UTH-3.0-v7/) v2, giả lập API 35, hủy chia sẻ và chọn liên hệ. DONE tải PDF bằng Chrome và Excel trống. IN_PROGRESS cô lập, tái sử dụng ClamAV.

## 17/12 · Khôi phục phiên — V7 và phân tích tệp
DONE: tái sử dụng cache V7, đối chiếu V6, 3 test tín hiệu và [kết quả](research/routed-v7.json). DONE kiểm thử tích hợp cục bộ: 4/4 test guards (EICAR, APK thật, MP4 fixture, ONNX với crop thay thế, hai chế độ RBAC), 30 kiểm tra giao diện trình duyệt với API mô phỏng. Không thay model mặc định.

## 17/12 · [Nghiệm thu V4–V6](OVERNIGHT_REPORT.md)
DONE: 40 Python, 29 package Go không cache, Android 21 unit + 8 HTTP JVM, lint 0 lỗi/6 cảnh báo; [APK](release/android-share/), [PDF mẫu](research/evidence-demo-redacted.pdf), [biểu đồ audio](research/domain-evidence-v6.png). Zalo thử với transport cục bộ; chưa live. Không thay mặc định. P0 IN_PROGRESS.

## 16/12 · Android SDK 35
DONE Android: SDK 35 tại tools/android-sdk, Gradle offline build debug/demo/release, 18/18 unit, lint 0 lỗi 11 cảnh báo. [APK](release/) · [Minh chứng](research/tan-status.md).

## 16/12 · [Nghiệm thu mới nhất](OVERNIGHT_REPORT.md)
DONE: Web hai vai trò, Vault SHA-256, Go store/webhooks không cache, 9 test Python mục tiêu, JVM 18+6, PDF cập nhật, thí nghiệm audio ghép cặp. Giữ v1.

## 16/12 · tích hợp P0
DONE local: Python 23+6, Go webhook riêng p95 99,43 ms, JVM 6 kiểm tra. Boosting VN 4 fold sạch AUC 0,9788; không thay model.
Checklist và minh chứng: [Hưng](research/hung-status.md) · [Tân](research/tan-status.md) · [Hào](research/hao-status.md) · [Kim](research/kim-status.md).

## 16/12/2026 · 3.0 local — P0 chưa hoàn tất
- Python 21 API + 6 model đạt; Go ./... -p 1 thành công (một phần cache; api 308,465s, webhooks 86,976s). Ba lần riêng p50 49,69–57,18; p95 75,07–85,26; p99 99,13–121,59 ms. Song song còn trượt.
- Đã thử trình duyệt Judge với 4 câu giả lập → HIGH_RISK. Đăng xuất và phân quyền có test HTTP. Thêm Android Share text, Zalo probe/polling, trạng thái SOC, phân tách voice/content/identity, miễn phí Admin/Judge phía server. Chưa chạy live.
- RQ5: SMS lặp 100 lần nóng p50/95/99 0,035/0,041/0,050 ms. WAV VN dev lặp thành 15s, CPU Whisper int8, lượt đầu 6,14s; 20 lượt nóng 5,20/7,51/7,52s; không gồm HTTP. Không đại diện cuộc gọi thật. [Hạn chế và RQ3–6](KNOWN_ISSUES.md).

## 2026-12-16 | E: bản làm việc chính — chưa đủ điều kiện xóa C

- COPY VERIFIED trước khi sửa launcher: 59.823 file / 16.464.079.226 byte, 7.235 thư mục; SHA-256 hai phía khớp toàn bộ. Giữ nguyên C. Chỉ dùng E cho cache, dữ liệu, log và checkpoint mới. Bằng chứng: E:/AntiScamUTH-migration/verification.json, sha256.jsonl, post-migration.json, relocated-launchers.json.
- E: hai SQLite quick_check OK; pip check OK; API 18/18 và model 6/6. Inference thật: SMS HIGH_RISK, audio VN REVIEW, có điểm LFCC và Matched; Whisper local, CUDA. Go 28/29 package có test đạt; TestWebhookMediaPathP95Under100ms báo 127,1602 ms / 20 request, yêu cầu <100 ms; chạy riêng trượt 3/3. Xem go-final.log và webhook-latency.log. Android chưa build (SDK), Zalo live chưa có token.
- ASVspoof 2019 LA đã tiếp tục từ byte 762314752 trên E, đủ 7640952520 byte, MD5 khớp Zenodo 30c98f11d8b2bc21f2c257bfd78bb5c5. SHA-256 208a7e4e3913f8c75ae1afd19bf32a5b29ae68435e9e30e23e5e98b6a155e4ec. Không tải lại. External LA dev 1200 mẫu / 20 speaker: AUC clean LFCC 0,3595, Matched 0,3418. Nhãn và phương pháp khớp protocol; không đảo điểm, không tune, không thay baseline. Xem EXTERNAL-ASV.md và ROBUSTNESS.md trong research.
- Tiếp theo: profile đường ghi webhook, giữ độ bền SQLite và ngưỡng kiểm thử, chạy lại Go; nghiên cứu lệch miền bằng train/dev VN, không dùng LA dev chọn model. Chưa train mới sau yêu cầu migration. Các ghi chú tạm dừng phía dưới là lịch sử.

## 2026-12-16 · hiện tại
Xem [checkpoint theo module](research/checkpoints.md), [báo cáo mới](research/PHASES.md), [cách chạy](research/OPERATIONS.md). 16/16 kiểm thử API qua. Zalo live và Android chưa xác minh. Giữ nguyên v1. Nội dung sau là mốc trước.

TASK SMS v2 + static isolation | STATUS thử nghiệm | FILES api/server.py, combined_server.py, test_http.py, test_v2.py, evaluate_v2.py, demo_v2.py và tài liệu root | TEST 5 pass 0 fail | METRICS validation F1 ML .9478 hybrid .5735 | BLOCKER không có Git metadata, Zalo live và quyền audio chưa xác minh | NEXT xem NEXT_TASK. Không thay đổi APK hay model.
## 2026-12-16 | Xác minh tiếp trên E

- Đối chiếu 405 artifact với SHA-256 lúc copy, không sai khác; ASV2019 LA SHA-256 khớp mốc trước. `integrity_check` trên `pilot1.sqlite` và `robust1.sqlite` đều OK (chỉ đọc). Load `best.pt`/`resume.pt` của cả hai Wav2Vec2 checkpoint trên CPU thành công, khớp key/shape. Không tải lại dataset, không ghi đè model/DB.
- Không thấy đường dẫn tới bản cũ trong mã, cấu hình và launcher đã kiểm tra. Go, thư viện venv, model và dataset nằm trên E; venv dùng CPython hệ thống trên C, không nằm trong thư mục bản cũ. Demo 8090: có history → HIGH_RISK, bỏ history → REVIEW.
- Trace webhook: 96,5% thời gian syscall toàn bài đo ở SQLite flush. Bỏ commit riêng cho log chẩn đoán nhận webhook thành công; giữ log lỗi chữ ký, spam state và intake/outbox với SQLite FULL. Gom DDL ban đầu vào một giao dịch để giảm flush lúc mở DB. Phép đo cũ ở 20 request lấy nhầm max; sửa p95 nearest-rank, đo 100 request, kiểm tra đủ 100 media job đã commit và báo cả max. Ngưỡng vẫn dưới 100 ms.
- Python đạt 18/18 API và 6/6 model, `pip check` OK. API SOC gửi 403 rồi bỏ phần body có giới hạn để tránh lỗi reset kết nối Windows; giữ nguyên quyền truy cập.
- Go: 28 package khác đạt uncached trên E; chạy riêng toàn bộ package webhook với phép đo đã sửa cũng đạt (p95 84,9 ms, max 175,1 ms). Ba lần đo tập trung đạt p95 73,2 / 76,9 / 81,2 ms; có spike đơn lẻ tới 296,8 ms. Chưa xác minh p95 khi tranh I/O đồng thời với các package khác.
- [Ablation LFCC theo speaker](research/lfcc-speaker-cv-2026-12-16.json): 20.042 mẫu train / 171 speaker VN, 4 fold. Bỏ 20 hệ số trung bình làm AUC giảm ở cả 4 fold, cả sạch và biến đổi.
- [Đối chứng trộn nguồn](research/lfcc-source-mix-2026-12-16.json): dùng 3.200 đoạn LA cm.train và 20.042 đoạn VN train; AUC trên 600 đoạn VN dev lần lượt 0,8881 (VN), 0,4223 (LA), 0,8422 (VN+LA cân bằng nguồn). Không cải thiện; không đọc LA dev/eval, không chọn ngưỡng, không xuất model. VN dev từng dùng trước đó, không phải test cuối.
- Không xóa C. Nguồn chính xác xem [checkpoint migration](research/MIGRATION-CHECKPOINT.md). Android thiếu SDK 35; Zalo live thiếu token và cấu hình HTTPS/CDN đã xác minh.

