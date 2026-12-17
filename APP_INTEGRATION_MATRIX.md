# AntiScam UTH V10 | Bản đồ chức năng Android

Điểm vào là MainActivity → UthApp trong app/src/main/java/com/uth/smsguard. Bốn tab Kiểm tra, Cảnh báo, Lịch sử, Cài đặt vẫn dùng UthTheme và UthComponents. Màn hình nâng cao dùng cùng Panel, MenuRow, Hint và thanh điều hướng. Không có WebView, trang thanh toán hay khóa API người dùng phải nhập.

| Người dùng vào đâu | Xử lý | Đã kiểm tra và giới hạn |
|---|---|---|
| Kiểm tra → Phân tích ngay | SMS, đường dẫn, tín hiệu ngoại tuyến, mô hình đóng gói trong app | Giữ luồng V8, URL chỉ xét dấu hiệu, không truy cập trang hoặc xác minh chủ trang |
| Kiểm tra → Ảnh QR | Máy ảnh hoặc thư viện và bộ đọc QR | Giữ luồng cũ, cần thử camera thật |
| Cài đặt → Bảo vệ tự động | Quyền SMS, cảnh báo, hộp thư | Giữ chính sách quyền của Android, không đọc toàn bộ Zalo |
| Lịch sử → Hồ sơ | Lý do, gộp dữ kiện, chia sẻ, gọi lại từ danh bạ | Giữ chức năng gia đình. Người dùng tự chọn liên hệ và xác nhận cuộc gọi |
| Lịch sử → Xuất PDF | PdfDocument và bộ chọn nơi lưu của Android | Chạy offline, tối đa 100 hồ sơ theo bộ lọc, chưa thử trình xem PDF trên máy thật |
| Kiểm tra → Phân tích nâng cao → Hội thoại | /api/v2/sms, clear, conversationId, callback | Đã thử phân quyền và phân tích HTTP. Tối đa 6 lượt có tín hiệu, hết hạn ngữ cảnh sau 5 phút không có cập nhật |
| Phân tích nâng cao → Ảnh và QR | /api/v2/image | JPEG, PNG. Đọc QR bằng OpenCV, OCR cần Tesseract và dữ liệu tiếng Việt |
| Phân tích nâng cao → Giọng nói | /api/v2/audio | WAV, FLAC hoặc micro PCM 16 kHz. Kết quả từng đoạn V9. Không ghi cuộc gọi. Chưa thử micro thật |
| Phân tích nâng cao → Video | /api/v2/video | MP4, tối đa 24 MiB và 30 giây. Nhận diện mặt và dấu hiệu thay mặt, không chấm giọng trong video. Cần ONNX trên máy chủ |
| Phân tích nâng cao → Tệp và APK | /api/v2/file | Tối đa 12 MiB. Kiểm tra tĩnh. Đã đối chiếu SHA-256 sau upload. Không cài APK nhận được, không chứng nhận tệp an toàn |
| Chia sẻ → AntiScam UTH | Văn bản, ảnh, WAV/FLAC, MP4 hoặc APK có quyền đọc | Phải xác nhận gửi. Âm thanh định dạng khác từ ứng dụng nhắn tin có thể cần chuyển đổi trước |
| Phân tích nâng cao → Kiểm tra kết nối và ZaloBot | GET /api/v2/health và liên kết Zalo do nhóm đặt khi build | Hiển thị trạng thái xử lý phía server. Chưa xác minh nhận và trả lời Zalo thật |
| Phân tích nâng cao → Hồ sơ | /api/v2/events, graph, forget | Tài khoản cá nhân tách kho, có thể xóa hồ sơ riêng. Kiểm toán giữ mã sự kiện |
| Phân tích nâng cao → Mini SOC | events, graph, metrics, PDF | Chủ hệ thống và Judge có kho riêng. Liên kết là số lần dấu hiệu cùng xuất hiện, không xác định cá nhân |
| Mini SOC → Nhật ký, bằng chứng, xử lý | history, evidence, resolve | Chỉ Admin trên kho quản trị. Đối chiếu SHA-256 bản lưu SMS tự nguyện. Không lưu media gốc |
| Chia sẻ cảnh báo và gọi người thân | Android Sharesheet, danh bạ và trình gọi điện | Tự chọn người nhận, không tự gửi hoặc tự gọi |

Bộ kiểm thử không thay thế nghiệm thu trên điện thoại. Xem V10.md để cấu hình và thử lại. Các công cụ huấn luyện, nhập nhãn và nghiên cứu vẫn nằm trong research, không yêu cầu người dùng vận hành.
