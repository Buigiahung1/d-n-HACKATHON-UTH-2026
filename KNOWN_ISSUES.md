## 17/12/2026 · V8 · Hiện hành
- DONE khắc phục phụ thuộc workspace trong [Core](release/UTH-3.0-v8/README.md), số mẫu hai APK và khóa nhãn. Không gồm AI đa phương tiện/ClamAV/Go/Zalo; thử thư viện tối thiểu trên máy hiện tại, chưa thử cài mới máy khác. Lint còn 4 cảnh báo.
- FAILED kiểm chứng chuyển miền; cổng chất lượng đơn lẻ tăng lỗi có điều kiện 20 dB, 6/6 đối chứng kịch bản chạm REVIEW, video chưa đo được FPR. Không gán nhãn cá nhân theo đồ thị. Chưa có SLA production, κ hoặc hiệu quả A/B thật. Xem [phản chứng](OVERNIGHT_REPORT.md).

## V8 · Giới hạn nghiệm thu
- BLOCKED: thiết bị thật, token Zalo backend, 100 sinh viên, 200 hội thoại đã được phép. Không dùng thử nghiệm giao diện làm dữ liệu.
- IN_PROGRESS: tải Go dùng khóa tạm thay DPAPI do không có quyền; chưa chứng minh P95 production. ZIP V7 có số minh họa chưa che trong hai APK, thiếu backend độc lập; giữ nguyên, ưu tiên bản V8.

## 17/12 · V8
FAILED generalization: V7 báo nhầm cả 6 bản âm thanh thật SWAN-DF trong 9 track khác nhau. Video từ chối cả 6 clip thật, không được báo FPR=0 hay ROC-AUC. Chỉ 3 cặp do tác giả chọn, không phải 18 quan sát độc lập. Thử WAL dùng fixture crypto tạm, không tương đương DPAPI.

## 17/12 · 02:13 · Ưu tiên hiện tại
FAILED p95 ổn định hai worker (84,73 / 68,09 / 84,93 ms). BLOCKED nguồn ngoài V7, corpus video, Zalo thật, điện thoại/SIM và dữ liệu mù. Bản giao là bộ demo kết nối workspace, không phải cài đặt production. Lint 0 lỗi/5 cảnh báo. Không xóa dự án cũ trên C: chưa có xác nhận và venv dùng Python nền trên C. [Kết quả và giới hạn](OVERNIGHT_REPORT.md).

## 17/12 · 02:10
Bộ Go sau bản vá đã PASS kể cả ngưỡng 100 ms. Mục tiêu tải riêng 2 worker <80 ms vẫn chưa ổn định. P1 chỉ nghiệm thu chức năng cục bộ. APK ký thử nghiệm; chưa chứng minh phân phối production.

## 17/12 · 02:04
Không dùng κ gộp vai A/B như κ của một cặp người đánh giá cố định. CI bootstrap có thể không xác định khi thiếu lớp; phản ánh bằng null và số lượt hợp lệ. Cần dữ liệu đồng thuận thật.

## 17/12 · 02:00
V7 không bảo đảm khái quát: cosine hướng giả–thật LFCC sạch VN/LA −0,421; VN chỉ có 8 người nói mẫu giả trong probe. Không có vector trùng không loại được gần trùng/thiết bị ghi chung.

## 17/12 · 01:55
FAILED tiêu chí ổn định p95 <80 ms: hai worker 84,73 / 68,09 / 84,93 ms. Không hạ mức đồng bộ. Đã sửa lỗi mất bản upload khi rollback và timeout do nạp lại chữ ký; vẫn có thể thiếu kết quả khi quét bận hoặc quá thời gian.

## 17/12 · 01:37
FAILED một lượt API khi ClamAV khởi động lạnh quá 30 s dưới tải; quét APK riêng mất 19,15 s. Đang khắc phục. Go đầy đủ lần cuối 29/29 PASS, mục tiêu p95 <80 ms chưa ổn định. Android lint còn 5 cảnh báo dependency (SDK 35).

## 17/12 · Giới hạn nghiên cứu
V7: LA 20 dB recall 33%, FPR 10,6%; VN FPR 20,2%. Không coi là external. Video chỉ phát hiện tín hiệu thay mặt; chưa kiểm định hiệu năng. Quét tĩnh không xác nhận an toàn, không tự cách ly tệp gốc.

## 17/12 · [Kết quả hiện tại](OVERNIGHT_REPORT.md)
FAILED mục tiêu độ trễ ổn định: p95 hai worker 135,42–206,25 ms; không lỗi lưu trong các lượt mới. V6 LA 20 dB recall 19,6% dù AUC sạch nội bộ 0,9442. Không triển khai. BLOCKED thiết bị, Zalo thật, dữ liệu mù; lint còn 6 cảnh báo dependency. PDF tạo và kiểm hash đạt, chưa xác nhận trình duyệt tích hợp ghi file bằng nút tải. Không xóa C.

## 16/12 · Android SDK 35
SDK và build đã giải quyết. BLOCKED kiểm thử thiết bị: adb không thấy thiết bị được cấp quyền. Còn 11 cảnh báo lint; release chưa ký. Ghi chú thiếu SDK dưới đây là lịch sử.

## 16/12 · [Nghiệm thu mới nhất](OVERNIGHT_REPORT.md)
FAILED: Hist LA eval AUC 0,4191, webhook 2 worker p95 203,85 ms dù hết lỗi lưu trong lần đo. BLOCKED: quyền cài SDK, giấy phép, thiết bị, bot live, 200 ca thật.

## 16/12 · tích hợp P0
BLOCKED: SDK 35, thiết bị, Zalo live, 200 ca đồng thuận. IN_PROGRESS: SOC trình duyệt, generalization, tải đồng thời.
Checklist và minh chứng: [Hưng](research/hung-status.md) · [Tân](research/tan-status.md) · [Hào](research/hao-status.md) · [Kim](research/kim-status.md).

# P0 còn mở · 16/12/2026

- **Hưng – âm thanh:** LFCC cố định, 4 giây đầu, 16 kHz. AUC sạch / 20 dB / μ-law / ngắn: VN dev (600) 0,8731 / 0,7740 / 0,8324 / 0,8040; LA dev đã xem (1.200) 0,3595 / 0,4906 / 0,3733 / 0,3718. Không đảo điểm. Lệch trung bình theo nhóm LFCC mean/std/delta-std: 0,36/0,56/0,52 độ lệch chuẩn train. Chưa chứng minh nguyên nhân. Boost VN sạch AUC 0,9515 nhưng EER 12,67%, F1 0,8733, recall 20 dB 66,67%; chưa đạt đồng thời các mục tiêu. Chưa có AASIST/WavLM hoặc test cuối độc lập.
- **RQ6:** Bộ lọc chất lượng đơn lẻ giữ 88,83% VN sạch nhưng lỗi tăng 21,33% → 21,58%; LA ngắn giữ 0%, không tính lỗi. Không coi từ chối là dự đoán đúng. Chưa đo toàn bộ fusion. [JSON](research/audio-diagnostics-v3.json) · [biểu đồ](research/evidence-v3.png).
- **RQ1–2:** Chưa có 200 hội thoại mù có đồng thuận, đối chứng đơn câu/đa lượt hoặc voice/transcript/fusion. SMS 447 mẫu nhãn hỗn hợp, không phải thước đo riêng cho lừa đảo. F1 có trọng số 0,9512 so với 0,9478; McNemar p=1. Xác thực người thân vẫn cần gọi lại số đã biết.
- **Kim – thời gian:** Webhook p95 khi chạy song song từng đạt 211 ms, đỉnh riêng 662 ms. Không nới 100 ms; cần tách thời gian chờ lock và ghi bền. Audio 15 giây còn chậm, 2/21 lượt thiếu transcript. Chưa đo RSS hay tải nhiều người.
- **Kim/Hào – SOC:** Phiên RAM 30 phút, chỉ loopback. Kho Judge tách theo credential có thể để lại DB cũ sau khởi động. Chưa kiểm thử PDF thực, chống rollback audit hoặc toàn bộ tích hợp ngoài. Không nhập PII; lọc bí mật không toàn diện. Chưa xác minh Zalo live, HTTPS/CDN, codec và retry thực.
- **Tân – Android:** thiếu SDK 35 và thiết bị; chưa xác nhận build, chia sẻ, camera/QR, SMS offline và gọi lại. Không mở P1 video/malware khi P0 chưa ổn.
- **Ổ C:** giữ nguyên bản cũ 16.464.079.226 byte. So lại thay đổi từ lần xác minh trước khi dọn, cần chủ dự án xác nhận riêng. Không xóa Python/JDK hệ thống.
