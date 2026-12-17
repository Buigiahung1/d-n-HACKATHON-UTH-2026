## Demo 3.0 local

**Android qua USB:** dùng [debug có Share](release/android-share/AntiScamUTH-debug.apk), không dùng bản release chưa ký. Trên thiết bị thử được phép, xác nhận USB debugging, chạy từ PowerShell tại root:

~~~powershell
& .\tools\android-sdk\platform-tools\adb.exe devices
& .\tools\android-sdk\platform-tools\adb.exe install -r .\release\android-share\AntiScamUTH-debug.apk
& .\tools\android-sdk\platform-tools\adb.exe reverse tcp:8091 tcp:8091
~~~

Khởi động backend như dưới. Chia sẻ ảnh hoặc audio thử nghiệm, không dùng dữ liệu cá nhân. Thử hủy trước; chỉ khi đồng ý mới dùng mật khẩu Judge và gửi qua USB. Không đưa cổng 8091 lên mạng công cộng. Kết thúc chạy `& .\tools\android-sdk\platform-tools\adb.exe reverse --remove tcp:8091`. Chưa nghiệm thu trên thiết bị. Với PDF, chọn **Tải PDF đã ẩn danh**, giữ SHA-256 độc lập rồi chọn tệp ở mục kiểm tra. Hash khớp chỉ xác nhận byte so với bản đã ghi nhận.
Chạy START_DEMO.bat trên E, nhập hai mật khẩu khác nhau (≥12 ký tự), mở http://127.0.0.1:8091/ và đăng nhập Giám khảo. Gửi riêng từng câu: “Anh mới đổi số điện thoại.” → “Điện thoại anh đang hư mic.” → “Anh cần chuyển gấp 5 triệu.” → “Em chuyển vào tài khoản bạn anh nhé.” Kiểm tra HIGH_RISK, dừng chuyển tiền, gọi số cũ. Xóa ngữ cảnh rồi đăng xuất. Quản trị dùng kho riêng, tạo sự cố giả lập riêng để điều tra và xử lý. Không dùng dữ liệu thật.
Kiểm thử từ root: ./CHECK_STORAGE.ps1, ./CHECK_MODELS.ps1, ./RUN_TESTS.ps1, ./RUN_BENCHMARK.ps1. [Giới hạn](KNOWN_ISSUES.md).

> **Mốc ban đầu** — xem [kết quả cập nhật](research/PHASES.md), [API và vận hành](research/OPERATIONS.md), [kiểm thử](research/checkpoints.md) trước khi sử dụng số liệu hoặc trả lời phản biện.

# Python 3.11, PowerShell tại root
```
.venv/Scripts/python.exe -m unittest api.test_v2 api.test_http
.venv/Scripts/python.exe -m api.evaluate_v2
.venv/Scripts/python.exe -m api.demo_v2
```
Nếu chưa có môi trường: py -3.11 -m venv .venv. Không cần pip cho các bước trên. Ở cửa sổ khác:
```
Invoke-RestMethod http://127.0.0.1:8090/api/v2/analyze -Method Post -ContentType application/json -Body '{"body":"ck ngay","history":["me doi so"]}' | ConvertTo-Json
```
Kỳ vọng HIGH_RISK, bỏ history thì không HIGH. Ctrl+C để dừng. UI cũ vẫn dùng v1.
