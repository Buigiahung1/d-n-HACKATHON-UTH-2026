# Kết quả chạy thử hệ thống — 13/12/2026

## Đang mở để demo

- Dashboard: http://127.0.0.1:3001/#/bots/b_zalo_01 — HTTP 200; bot running/connected, bật AntiScam và AI trả lời.
- Web SMS: http://127.0.0.1:8770/ — HTTP 200.
- API source hiện tại: http://127.0.0.1:8781/api/v1/health — HTTP 200. Chạy riêng trên loopback; bản cũ ở 8780 không bị tắt.
- Redmi đã mở com.uth.smsguard.uth2026; adb reverse tcp:3001 tcp:3001 đã thiết lập lại sau khi USB gián đoạn.

## Kiểm thử đã thực hiện

- Python: `python -m pytest model/tests model/urlguard/test_runtime.py -q --junitxml=demo/system-python-tests.xml` — 24 đạt. Bao gồm preprocessing, parity, domain split, định tuyến payload QR, payment, API và lưu dữ liệu web.
- Sửa kiểm thử hash SMS để so sánh bytes sau giải nén gzip. Hai artifact có cùng nội dung; không thay trọng số.
- Go: `go test ./internal/api ./internal/store ./internal/worker ./internal/webhooks` — cả 4 package đạt, store/worker dùng cache. Lần chạy trong sandbox lỗi thao tác secrets; chạy ngoài sandbox đạt.
- JavaScript dashboard: `node --check zalo-integration/AntiScamUTH-Zalo/apps/frontend/app.js` — đạt.
- Gradle trên bản sao đường dẫn ASCII: `gradle :app:testDebugUnitTest --offline --console=plain` — BUILD SUCCESSFUL, các task UP-TO-DATE; không phải chạy lại từng test. MainActivity, UthApp và ZaloDashboardScreen trùng source hiện tại. Đặt ANDROID_USER_HOME vào thư mục tools để tránh lỗi C:\.android.
- SQLite backend: `PRAGMA quick_check` trả `ok`, mở read-only.
- API hiện tại: SMS, URL và QR payload đều HTTP 200; URL/QR nhận trường `payload`.
- Bot v2 chạy trực tiếp với 3 mẫu synthetic: hỏi ăn cơm không cảnh báo; yêu cầu OTP nhận quà cảnh báo; nhắc không chia sẻ OTP không cảnh báo. Không gửi tin Zalo thật trong lượt này.

## Phát hiện cần lưu ý

- API cổng 8780 là tiến trình cũ: endpoint URL/QR trả 404. API mới để thử ở 8781 chưa thay thế cấu hình client đang trỏ 8780.
- SMS group_cv_v1 báo spam với `Ban an com chua?` (score 0.882002). Zalo v2 trả không thấy dấu hiệu rõ ràng với cùng câu: hai engine chưa đồng nhất chất lượng.
- URL candidate hiện tại báo HIGH cho `https://example.org/article` (score khoảng 0.969807). Đây là dấu hiệu báo nhầm trên mẫu kiểm tra, không phải xác minh website độc hại.
- Kiểm thử đạt chỉ xác nhận các điều kiện trong test; không chứng minh chất lượng thực địa hay toàn bộ giao diện đã được bấm thử.
- Chưa thử gửi email khôi phục thật; vẫn cần SMTP và email đã xác minh.
- Chưa thử toàn luồng camera QR trên điện thoại, gửi SMS/thông báo thật, tin Zalo mới hoặc đồng bộ kết quả mới vào Android trong lượt này.
- Chưa build/chạy iOS bằng Xcode trên Windows.

## Demo nhanh

Giữ máy chủ chạy và cáp USB. Trong app mở Cài đặt → Bot Zalo AntiScam UTH. Dùng tài khoản Zalo thứ hai gửi từng mẫu trong QUICK_DEMO_ZALO.md, đối chiếu hội thoại rồi kiểm tra Cảnh báo/Lịch sử Android. Không trình bày các kiểm thử synthetic như độ chính xác thực tế.
