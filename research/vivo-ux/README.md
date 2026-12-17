# AntiScam UTH trên Vivo · 17/12/2026

## UX5 · Bản mới nhất trên Vivo

[APK UX5](../../release/VIVO-UTH-UX5.apk) · [Quản trị, chẩn đoán lọc Zalo và ghép ZaloBot](./UX5.md).

## UX4

[APK UX4](../../release/VIVO-UTH-UX4.apk) · [Cách sử dụng Zalo, kiểm tra link và cấu hình Gemini](./UX4.md). Bản mới phân biệt Zalo cá nhân với ZaloBot. Mục Zalo trong hướng dẫn UX2 bên dưới mô tả thao tác thủ công của bản trước.

## UX3 · Tên tài khoản mặc định

Mở **Đăng nhập dịch vụ**, chọn [Giám khảo](./phantom-judge.png) hoặc [Quản trị](./phantom-owner.png). App tự dùng tên `phantom`. Đây **không phải mật khẩu**. Nhập mật khẩu riêng của vai trò đã chọn. Tài khoản Cá nhân vẫn cần tên được cấp. Nếu đang dùng phiên USB chỉ dành cho Giám khảo, mật khẩu tạm không mở được Quản trị.

- [APK UX3](../../release/VIVO-UTH-UX3.apk) · SHA-256 `c58e6aeb9a23b4c7c3df304d8830b4621ce77c9306367ea4d68ead7739b07a15`. Chữ ký v2 khớp UX2. Vivo chưa kết nối lại sau khi build UX3, chưa xác minh cài UX3 trên máy thật.
- Máy ảo Android + máy chủ full cách ly: đăng nhập, xác minh tên và vai trò trong [Cài đặt Giám khảo](./phantom-judge-settings.png) và [Cài đặt Quản trị](./phantom-owner-settings.png), kiểm tra chỉ Quản trị thấy nút cấp tài khoản, đăng xuất cả hai. Không dùng mật khẩu thật.
- 36/36 Android, lint 0 lỗi và 4 cảnh báo phiên bản thư viện. 20/20 kiểm thử Python chọn lọc, gồm HTTP ở cả hai chế độ thi: từ chối nhầm mật khẩu, sai tên và yêu cầu cấp tài khoản từ Giám khảo. Backend mã nguồn vẫn chấp nhận ứng dụng cũ không gửi tên với hai vai trò này. Không thay thế máy chủ đã đóng gói của UX2.

## Thử theo nhu cầu

1. **Có tin nhắn đáng ngờ:** chọn [Bắt đầu kiểm tra](./welcome.png) → [Kiểm tra nhanh](./home.png). Nhập hoặc dán nội dung, bỏ thông tin riêng tư rồi chọn **Phân tích ngay**. Không cần đăng nhập hay mở liên kết.
2. **Tin đến từ Zalo:** sao chép tin đã chọn. Trong AntiScam, vào [Cài đặt](./settings.png) → **ZaloBot → Cách dùng** → [Mở Kiểm tra nhanh](./zalo.png) → **Dán nội dung**. App không tự đọc hộp thư Zalo. Trạng thái kết nối máy chủ AI không có nghĩa là bot đã bật.
3. **Nghi giả giọng hoặc giả mặt:** mở **Kiểm tra → Kiểm tra Deepfake**, chọn **Giọng nói** hoặc **Video**. Nếu được hỏi, [đăng nhập đúng vai trò](./login.png). Giám khảo xem mã tạm trên máy tính. Chọn bản ghi hoặc [video MP4](./video.png), kiểm tra nội dung trước khi đồng ý gửi tới máy chủ. Không giám sát cuộc gọi trực tiếp. Xác minh bằng cách gọi lại qua số đã biết trước khi chuyển tiền.
4. **Không muốn thông báo SMS:** **Cài đặt → Cách nhận cảnh báo → Bật chế độ yên lặng**. Nếu đã cấp quyền nhận SMS, ứng dụng vẫn kiểm tra; mở **Cảnh báo** để xem. Chế độ báo nguy cơ cao có thể nhận định nhầm, kể cả tin đến từ số quen.

Các ảnh trên là giao diện Android thật trên giả lập 720 × 1280 với tài khoản thử cách ly, không phải ảnh chụp dữ liệu trên điện thoại cá nhân. Phiên dùng thử qua USB cần máy chủ trên máy tính và kết nối USB còn hoạt động.

## Kiểm chứng bản UX2

- [APK cập nhật](../../release/VIVO-UTH-UX2.apk) · SHA-256 `3936a5610fa567e5186a672211ed4e81d82774dcd263354105b04f541514f17b`. Đã xác minh chữ ký v2, cùng chứng thư bản Vivo trước đó. Không gỡ ứng dụng, không thay đổi lựa chọn thông báo trên Vivo.
- Android: build thành công, 35/35 unit test, 0 bỏ qua; lint 0 lỗi, 4 cảnh báo GradleDependency. Trên giả lập: 4 ca đối chiếu mô hình và 4 ca Kim đạt, chuyển đổi hộp thư đạt, 5 ca lưu trữ đạt. Đây là kiểm thử hồi quy, không phải số đo độ chính xác phát hiện lừa đảo.
- Giả lập: kiểm tra mất/kết nối lại máy chủ, chọn Video trước khi đăng nhập Giám khảo rồi vào đúng màn hình. Đã tái hiện đường dẫn Zalo làm khuất nút Dán; sau sửa, [ô nhập và nút Dán](./quick.png) hiện cùng lúc. [Chế độ yên lặng](./quiet.png) giữ lựa chọn sau khi mở lại. Ảnh hai bước cuối từ UX2, các ảnh còn lại từ lượt trước khi sửa tự cuộn.
- Vivo V2116: cài cập nhật thành công, SHA-256 APK trên máy khớp, mở app thành công. Truy vấn từ điện thoại qua USB 8091: máy chủ full, QR/OCR/audio/ASR/video verified, SMS/YARA ready, ClamAV warming, Zalo off. Đây là báo cáo trạng thái dịch vụ, không chứng minh đã phân tích tệp hay nhận tin Zalo trên Vivo.
- Chưa nghiệm thu đăng nhập và phân tích nội dung từ Vivo, nhận SMS thực, ZaloBot trực tiếp hoặc mức độ dễ dùng với người mới. Không lưu nội dung cá nhân hay mã đăng nhập trong tài liệu.
