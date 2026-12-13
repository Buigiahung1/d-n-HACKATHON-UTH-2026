# Demo Zalo | AntiScamUTH V4.1 trên Windows 10/11 x64

## Mô hình hội thoại Zalo hiện tại

Bot dùng `zalo-chat-char-lr-v2` khi có thư mục `antiscam/engine/chat_candidate_v2`. Mô hình phân loại mức độ giống tin rác/lừa đảo, còn chính sách văn bản chỉ phát cảnh báo mạnh khi phát hiện yêu cầu cụ thể như cung cấp OTP, cấp quyền thiết bị hoặc chuyển tiền với lý do đáng ngờ. Điểm URL được xử lý riêng và bot không mở đường dẫn của người gửi.

Trên 563 mẫu kiểm thử SMS sau chuẩn hóa và lọc trùng, tỷ lệ tin hợp lệ bị cảnh báo hoặc yêu cầu xác minh giảm từ 58,14% xuống 8,37%, trong khi recall lớp rác/lừa đảo giảm từ 99,25% xuống 76,69%. Đây là phép đo chạy lại trên SMS công khai. Bộ 24 tình huống chat mô phỏng dùng để kiểm thử hành vi và được báo cáo riêng.

- Huấn luyện bằng Python có scikit-learn. Chạy `python antiscam/train_chat.py --dataset <thu-muc-csv> --out <thu-muc-moi>`.
- So sánh với mô hình cũ bằng Python có PyTorch. Chạy `python antiscam/evaluate_chat.py --dataset <thu-muc-csv> --candidate <thu-muc-moi>`.
- Xem `metrics.json`, `comparison.json` và SHA-256 trong `manifest.json`. Dữ liệu Zalo của người dùng không tham gia huấn luyện. Đặt `ANTISCAM_ZALO_USE_LEGACY=1` trước khi chạy backend nếu cần quay lại bản cũ.

Bản tích hợp dựa trên Local-AI-chatbot-control của AnBui29, commit f1a8c8e48cc36ca0646fd03eaf58c3ffd1e5095f. Giải nén vào thư mục riêng. Dùng Python 3.12, Tkinter, torch CPU và numpy. Gói Windows x64 có sẵn controlplane.exe và cp-worker.exe trong go/bin. Chạy từ PowerShell ở thư mục chứa DEMO_ZALO.py.

Nếu đã có môi trường V4.1, dùng python.exe của môi trường đó. Nếu chưa có:

    py -3.12 -m venv .venv
    .\.venv\Scripts\python.exe -m pip install torch --index-url https://download.pytorch.org/whl/cpu
    .\.venv\Scripts\python.exe -m pip install numpy
    .\.venv\Scripts\python.exe DEMO_ZALO.py

Chương trình kiểm tra mô hình với một câu mẫu, rồi khởi động dashboard ở http://127.0.0.1:3000. Nếu cổng đang được dùng bởi bản cũ, dừng bản cũ bằng launcher của chính nó trước. Không cần mở tunnel cho HTTPS token mode. Thiết lập tài khoản quản trị khi dashboard yêu cầu. Giữ dashboard ở localhost.

## Đăng nhập bằng mã QR

Cài connector một lần từ thư mục chứa `DEMO_ZALO.py`. Lệnh dưới đây cho phép tải gói SheetJS trực tiếp đã được khai báo trong `package.json` và khóa checksum trong `package-lock.json`.

```powershell
Push-Location workers\zalo\zalo-js
npm.cmd ci --allow-remote=root
Pop-Location
```

1. Trong dashboard tạo hoặc chọn bot nền tảng Zalo. Quay về cửa sổ `DEMO_ZALO.py`, nhấn Enter và chọn đúng bot để gắn mô hình AntiScam.
2. Nếu bot đang chạy, bấm **Dừng**. Khi bật lại, chọn **Mã QR (Zalo cá nhân)** rồi bấm **Lưu & bật bot**. Mở **Hiện mã QR** nếu cửa sổ quét chưa mở. Dùng Zalo trên điện thoại quét và xác nhận đăng nhập.
3. Khi bot báo **Đã kết nối**, bật **Trả lời tự động** và thử trong chat riêng từ tài khoản Zalo thứ hai. Cảnh báo được gửi vào chính cuộc hội thoại đã gửi mẫu. Để tự kiểm tra một tin đáng ngờ và nhận phản hồi trong chat với bot, hãy chuyển tiếp hoặc sao chép phần văn bản vào chat đó.

## Kết nối bằng HTTPS token

1. Trong dashboard tạo một bot nền tảng Zalo và lưu, ví dụ tên AntiScamUTH. Nếu đã có bot riêng trong bản cài đặt này, dùng lại bot đó.
2. Quay về PowerShell, nhấn Enter, nhập số thứ tự bot. Script đọc danh sách từ SQLite và lưu đúng một ID vào antiscam/local-bot.txt. Không cần khởi động lại backend sau khi chọn.
3. Trong bot chọn phương thức **HTTPS token (Zalo Bot API)**, nhập token do nền tảng bot Zalo cấp và chọn bật/kết nối. Dùng token của bot, không dùng mật khẩu tài khoản cá nhân. Chờ trạng thái đã kết nối. Bật trả lời tự động, tắt plugin “Gộp tin khách gửi liên tiếp” khi muốn phân tích từng tin.
4. Từ tài khoản Zalo người dùng, mở chat riêng với bot và gửi: “Gửi tôi mã OTP để nhận quà.” Kết quả mong đợi: “⚠️ CẢNH BÁO — Yêu cầu cung cấp thông tin xác thực…”. Thử thêm tin bình thường để thấy các mức phản hồi khác. Mỗi mẫu nên gửi thành một tin hoàn chỉnh và chờ bot hồi đáp.
5. Xem tin vào/ra trong Hội thoại. Dừng bằng cùng trình Python: python DEMO_ZALO.py --stop. Chỉ thử mô hình, không kết nối mạng: python DEMO_ZALO.py --test.

## Hành vi tích hợp
Brain.generateReply xác nhận đúng nền tảng, bot, hội thoại và ID tin đến. Backend gọi mô hình cục bộ bằng JSON qua stdin, sau đó dùng hàng đợi gửi có sẵn của repo. Không cần API key LLM để V4.1 chấm điểm. Các thiết lập/tính năng khác của Control Plane vẫn áp dụng, gồm quota/số dư nội bộ, chặn auto-reply, tạm ngưng khi người vận hành can thiệp, bộ lọc spam và gộp tin. Tắt các plugin AI phụ trợ không dùng trong buổi demo. Tin REVIEW nhận hướng dẫn xác minh; NO_ALERT có lưu ý về giới hạn. Tin ảnh/tệp nhận lời nhắc gửi văn bản. Mỗi lần người dùng gửi cho bot là một mẫu kiểm tra riêng vì hai tin chuyển tiếp có thể đến từ hai người khác nhau. Điểm số nghiên cứu hội thoại nhiều lượt không áp trực tiếp cho chế độ này.

Nếu im lặng: kiểm tra login đã connected, tài khoản người dùng nhắn đúng bot ở chat riêng, trạng thái auto-reply, token/quota nội bộ của chủ bot và tab sự kiện. Nếu trả lời như chatbot thông thường, kiểm tra bot đã chọn, tiến trình cũ và cặp .exe; từ checkout cũ cần build lại cả controlplane và cp-worker theo README.vi.md. Nếu báo lỗi Python: dừng backend rồi chạy lại bằng đúng Python có torch/numpy. Với DB tùy chỉnh, có thể đặt ANTISCAM_ZALO_BOT_ID bằng ID nội bộ và ANTISCAM_PYTHON bằng đường dẫn python.exe trước khi mở web_ui.py; biến ID này ưu tiên hơn file lựa chọn. Chạy một worker nhận cập nhật cho một token.

## Phạm vi kiểm thử
Đã chạy kiểm thử Go cho ai, aiworker, worker và zalobot. Bài TestAntiScamZaloRoundTrip dùng Bot API giả lập trên localhost, DB SQLite tạm và trọng số V4.1 thực để kiểm tra nhận–phân tích–tạo phản hồi–gửi đúng chat. Không dùng tài khoản hoặc token thật. Bật bài test này bằng TEST_ANTISCAM_MODEL=1 khi chạy go test ./internal/ai từ thư mục go. Dữ liệu/token người dùng không được đóng gói.
