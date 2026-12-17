# UX4 · Bảo vệ Zalo và kiểm tra đường dẫn

## Kiểm chứng ngày 17/12/2026

- [APK thử nghiệm Vivo UX4](../../release/VIVO-UTH-UX4.apk), SHA-256 `db073da2dcd9cb96b1fec44bcadba3802feeb861bac86762a4b8bef7b16d8ec6`. Chữ ký APK v2 trùng UX2; SHA-256 trên giả lập và Vivo V2116 khớp. Đã cài cập nhật và mở trên máy thật, xác minh máy chủ full qua USB 8091 với 8 mô-đun ready/verified. Xác nhận Zalo từ Google Play, chưa kiểm thử tin đến thực tế.
- 53/53 kiểm thử Android, không bỏ qua; lint 0 lỗi, 4 cảnh báo phiên bản thư viện. Android instrumentation: 4 ca đối chiếu mô hình + 4 ca Kim, 5 ca lưu trữ và chuyển đổi hộp thư đều đạt. 35/35 kiểm thử Python chọn lọc gồm quyền truy cập, hai chế độ thi, bộ lọc đầu vào/đầu ra Gemini, từ chối phiên không hợp lệ, kênh Zalo và kiểm tra ứng dụng cũ. Khởi động kiểm tra máy chủ full bằng tham số `--check` đạt.
- Trên giả lập: chia sẻ đường dẫn thử vào ô Kiểm tra nhanh → phân tích → lưu và hiển thị [chưa thấy bất thường](./ux4-normal.png), [cần xem lại](./ux4-short.png), [nguy cơ cao](./ux4-high.png). Không mở website thử.
- Thử thêm bốn văn bản kiểm thử qua chia sẻ Android: lời hẹn họp và xác nhận đã chuyển khoản không lên mức cao; yêu cầu gửi OTP và thúc chuyển sang tài khoản mới kèm né gọi lại đều lên mức cao. Đây là kiểm tra mức rủi ro hiển thị trong app, không phải bốn thông báo Zalo thật.
- [Bật/tắt lọc](./ux4-zalo-off.png), [không báo đã bảo vệ khi thiếu Zalo](./ux4-zalo-missing.png) và mở đúng màn hình từ action cảnh báo đã thử trên giả lập. Không tự cấp quyền đọc thông báo. Chưa có tin đến từ tài khoản Zalo thật; bộ quy tắc được thử bằng tình huống kiểm thử, không phải dữ liệu nghiên cứu thực địa.
- Giám khảo đăng nhập vào máy chủ full cách ly và [nhận thông báo Gemini chưa bật](./ux4-gemini.png) mà không mất kết quả. Kiểm thử HTTP với phản hồi Google giả lập chỉ chứng minh hợp đồng kỹ thuật. Chưa có khóa để gọi thật, không phát sinh lượt gọi Gemini. Không suy diễn độ chính xác hay mức cải thiện mô hình từ kết quả này.

## Dùng ngay trên Android

1. Vào **Cảnh báo → Bảo vệ Zalo → Bật lọc Zalo trên máy**. Cần Zalo cài từ Google Play trên cùng hồ sơ Android. Chọn **Mở quyền đọc thông báo** rồi cấp quyền cho AntiScam UTH trong Android. Quyền hệ thống cho phép nhìn thấy nhiều nguồn thông báo; bộ lọc này chỉ xử lý gói Zalo được hỗ trợ. Đồng bộ VNeID/VssID có công tắc riêng.
2. Bật hiển thị nội dung thông báo trong Zalo nếu phù hợp với quyền riêng tư của bạn. Tin bị ẩn, tắt thông báo, tin khi đang mở cuộc trò chuyện hoặc tin nhóm chỉ hiện số lượng có thể bị bỏ sót. Android cũng có thể [ẩn thông báo nhạy cảm](https://developer.android.com/about/versions/15/behavior-changes-all#otp-redaction). Lọc không đồng nghĩa với chặn, xóa hoặc trả lời thay bạn.
3. Chọn **Cho phép báo nguy cơ cao** nếu muốn thông báo ngoài app. Không cần cấp quyền đọc SMS để lọc Zalo. **Cài đặt → Cách nhận cảnh báo → Bật chế độ yên lặng** tắt cảnh báo ngoài app cho cả hai nguồn. Vẫn có thể mở Cảnh báo để xem. Tắt lọc xóa thống kê Zalo; thu hồi quyền Android riêng ở **Quản lý quyền đọc thông báo**.

| Tình huống trong phần xem trước | Hành vi dự kiến |
|---|---|
| Hẹn họp, báo đã thanh toán, trao đổi hợp đồng thông thường | Không bật cảnh báo chỉ vì nhắc đến tiền |
| Dấu hiệu quảng cáo | Đếm riêng, không gán là lừa đảo |
| Chỉ thúc chuyển tiền, hoặc chỉ có link rút gọn | Mục cần xem lại, không bật thông báo ngoài |
| Yêu cầu tiết lộ OTP, hoặc vừa thúc chuyển tiền vừa đổi tài khoản/né xác minh | Cảnh báo nguy cơ cao nếu được phép |

Không lập danh sách trắng theo tên hiển thị. Tài khoản người quen có thể bị chiếm, nên xác minh qua số cũ đã lưu. Không lưu tin Zalo hay tên người nhắn vào cơ sở dữ liệu. Chỉ xử lý tối đa 4.096 ký tự của thông báo mới trong vòng 2 phút, bỏ thông báo tổng hợp; giữ số đếm, lời khuyên cố định và dấu vân tay có muối trong RAM để chống trùng 5 phút. Khi quá tải, hàng đợi hữu hạn có thể bỏ tin cũ. Không tổng hợp nhiều lượt hội thoại tự động. Không coi số đếm là số người lừa đảo.

[Tài liệu Zalo](https://developers.zalo.me/docs) và [Zalo Bot Platform](https://bot.zaloplatforms.com/) không cung cấp cho dự án một API đọc toàn bộ hộp thư cá nhân qua QR. Không lấy cookie hay phiên đăng nhập. ZaloBot vẫn là kênh riêng. Lọc tại máy không phụ thuộc vào việc bật bot hay máy chủ.

## Dán hoặc chia sẻ link

**Kiểm tra → Kiểm tra nhanh → Dán nội dung → Phân tích ngay**. Không mở trang, không truy vấn DNS và không theo chuyển hướng. Chỉ xem cấu trúc, không xác nhận chủ sở hữu hoặc nội dung đích. Các dấu hiệu như địa chỉ IP, HTTP, rút gọn, vị trí dấu @, đường dẫn cài đặt và tên miền dễ nhầm được giải thích riêng. Tên miền quốc tế có thể hợp lệ. Không cộng hai dấu hiệu từ hai link khác nhau để tạo kết luận cao. Không xem tệp đính kèm là một trang web chỉ vì tên tệp có dấu chấm.

## Gemini tùy chọn cho phiên đánh giá 18+

- Trên máy tính chạy [START_ANDROID_UX4.bat](../../START_ANDROID_UX4.bat) từ workspace đầy đủ. Cần cổng 8091 chưa bị chiếm. **Enter** để dùng hoàn toàn cục bộ. Không nhập khóa vào APK, kho mã, hội thoại hoặc ảnh chụp.
- Nếu thực sự cần, dùng khóa riêng của dự án [Google AI Studio](https://aistudio.google.com/api-keys) đã kiểm tra **Free Tier và chưa liên kết thanh toán**. Chỉ khi đó gõ **FREE**, nhập khóa ở dòng ẩn trên máy tính rồi đặt hai mật khẩu phiên khác nhau. Khóa chỉ cấu hình cho tiến trình, không ghi vào tệp. Không thể suy ra trạng thái thanh toán từ chuỗi khóa. Nếu dự án đổi gói, dừng máy chủ và dùng chế độ local. Xem [thanh toán](https://ai.google.dev/gemini-api/docs/billing), [giá](https://ai.google.dev/gemini-api/docs/pricing) và [điều khoản dữ liệu](https://ai.google.dev/gemini-api/terms#unpaid-services).
- Đăng nhập **Giám khảo** hoặc **Quản trị** trong app, quay lại Kiểm tra nhanh, mở kết quả có dấu hiệu phù hợp → **Xem tùy chọn Gemini**. Chỉ khi bạn xác nhận mới gửi các nhóm dấu hiệu đã liệt kê. Google có thể sử dụng đầu vào/đầu ra của dịch vụ miễn phí để cải thiện sản phẩm. Không gửi tin gốc, địa chỉ, tệp, thông báo, tên người nhắn hoặc lịch sử. Không nhúng nội dung phản hồi tự do vào giao diện.
- Backend nhận phiên đã xác thực tại `POST /api/v2/review`. Yêu cầu rỗng chỉ kiểm tra cấu hình cục bộ. Yêu cầu xác nhận chỉ nhận `consent=true` và danh sách mã đóng; máy chủ gửi mô tả cố định tới Gemini 3.1 Flash-Lite. Mô hình chọn tối đa hai bước cần ưu tiên từ danh sách gợi ý có sẵn. Không tự gửi nền, không tự thử lại, không dùng model trả phí dự phòng, không thay nhãn rủi ro hay huấn luyện lại. Lỗi, hết hạn, hết hạn mức hoặc thiếu khóa không ngăn xử lý cục bộ.
