# Vivo UX5 · 17/12/2026

## Phiên thử qua dây USB

Vivo V2116 đã cài [UX5](../../release/VIVO-UTH-UX5.apk), SHA-256 `62e9ed708d53791c935452ba4fbc38cf967f027712779390e370fdf98d8c254e`. Khi phiên hết hạn, cắm Vivo và mở [START_VIVO_DEMO.bat](../../START_VIVO_DEMO.bat) trên máy tính. Giữ cửa sổ **Vivo UX5** mở. Nếu rút cáp rồi cắm lại, chọn **Kết nối lại Vivo**. Mỗi lần chạy tạo kho thử mới trên ổ E, tách dữ liệu Giám khảo; không dùng thông tin thật, không dùng làm máy chủ công khai. Cửa sổ tự đóng sau 60 phút; phiên đăng nhập Android tối đa 30 phút.

**Đăng nhập dịch vụ → Quản trị** (Admin), tên mặc định phantom. Mã thử được bảo vệ bằng DPAPI của tài khoản Windows trên máy này; không có trong APK hay mã nguồn và không phải mật khẩu quản trị hệ thống thật. **Giám khảo** dùng mã khác: chọn **Hiện mã Giám khảo** trên máy tính. Khi đổi máy chủ, đăng nhập lại nếu phiên trước không còn hiệu lực.

## Lọc Zalo cá nhân

**Bắt đầu kiểm tra → Cảnh báo → Bảo vệ Zalo**. Không cần bot, mã QR hoặc tài khoản Quản trị. Nếu chưa bật, bật lọc và cấp quyền trên điện thoại. Nếu báo chờ Android, chọn **Kết nối lại bộ lọc**. Nếu ở chế độ yên lặng, xem **Cài đặt → Cách nhận cảnh báo**. Nút **Thử cảnh báo trên máy** chỉ kiểm tra việc hiển thị thông báo cục bộ, không gửi tin qua Zalo, không tính vào thống kê.

- Rời Zalo, để người đã đồng ý gửi tin bình thường vào chat không tắt thông báo. Xem số **Đã kiểm tra**. Tin thường không phát báo động; quảng cáo và nghi ngờ có bộ đếm riêng. Chỉ cảnh báo nguy cơ cao mới có thông báo ngoài app.
- Nếu **Không đọc được** tăng, kiểm tra cài đặt xem trước tin nhắn. Nếu cả hai số không đổi, kiểm tra tin có thật sự xuất hiện trên thanh thông báo, quyền Android và giới hạn chạy nền. Không thể xem tin đã ẩn hoặc tin cũ. Không lưu tên hay tin nhắn; bộ đếm chỉ trong RAM. Bản cũ bỏ qua tin thường hoàn toàn, chỉ đọc một số trường và giới hạn loại thông báo; UX5 thêm văn bản mở rộng, kiểm tra kết nối và hiển thị bộ đếm.

## ZaloBot riêng (không bắt buộc)

Tạo bot thử riêng trên [Zalo Bot Platform](https://bot.zaloplatforms.com/), dùng gói miễn phí. Chỉ nhập token ở ô ẩn trên máy tính trong cửa sổ **Vivo UX5**. Chọn **Ghép bot và bật trả lời riêng**. Gửi mã ghép vừa hiện vào tin nhắn riêng với bot trong vòng 3 phút, không gửi token. Chỉ ghép nếu đồng ý để bot đọc cập nhật đang chờ và trả lời tài khoản đã ghép. Không dùng bot có webhook. Đóng cửa sổ để dừng. Không lưu token hoặc ID ghép lên đĩa. Không dùng bản thử cho dữ liệu cá nhân.

## Phạm vi kiểm thử

Android 55/55, lint 0 lỗi và 4 cảnh báo phiên bản thư viện. Giả lập kiểm thử mô hình 4+4 ca, 5 ca lưu trữ và chuyển đổi hộp thư đạt. Python chọn lọc 25/25 gồm hai chế độ, quyền, ghép bot và xử lý kênh với giao tiếp giả lập. Vivo: hash, mở launcher, quyền đọc thông báo và máy chủ full qua USB đạt. Xác thực Quản trị và gọi API quản trị đã kiểm tra bằng HTTP trên máy tính. Chưa có token bot hoặc tin Zalo thật để nghiệm thu; chưa xác nhận thông báo thật trên Vivo.
