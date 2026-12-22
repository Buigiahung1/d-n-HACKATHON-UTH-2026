# Lộ trình khắc phục và phát triển

Đây là kế hoạch, không phải tính năng đã nghiệm thu. Ưu tiên kiểm chứng đường đi của tin trước khi thay mô hình.

## P0 · Cảnh báo thật và quyền riêng tư

| Hiện tượng / rủi ro | Cách kiểm tra và khắc phục | Điều kiện nghiệm thu |
|---|---|---|
| Không có cảnh báo khi rời app | So sánh số đếm trước/sau ở tab Cài đặt → Chi tiết. Nếu RECEIVED không tăng: kiểm tra Zalo có phát thông báo, cùng hồ sơ Android, quyền đọc, trạng thái kết nối, cấu hình chạy nền của hãng. | Ghi được đường đi cho từng trạng thái mở app, nền, khóa. Không yêu cầu tắt toàn bộ bảo vệ pin. |
| Nhận thông báo nhưng không xét được | Nếu EXTRACTED không tăng, kiểm tra xem trước bị ẩn, thông báo nhóm, tin cũ, tin tự gửi. Thiếu mã ghép thì chỉ xét từng tin. | Hai người gửi xen kẽ không bị ghép nhầm. Không suy đoán danh tính bằng tên. Tin bị ẩn không biến thành màu xanh. |
| Đã có quyết định nhưng không thấy biểu ngữ | Đối chiếu HIGH/NUDGE, BLOCKED, POSTED. Kiểm tra quyền phát, từng kênh, chế độ im lặng/không làm phiền và màn hình khóa. | Phân biệt lệnh phát và cảnh báo nhìn thấy. Đo p50/p95 theo thiết bị và trạng thái, ghi cả cỡ mẫu. |
| Lộ thông tin trên máy dùng chung | Thử ẩn tên, thu hồi quyền, tắt bảo vệ, đổi tài khoản, đăng xuất, khởi động lại và chuyển máy. Rà khả năng khóa phiên tùy chọn. | Không lưu thân tin hoặc tên vào log, file xuất hay bản sao. Không lẫn lịch sử giữa tài khoản. |

**Kịch bản thử có đồng ý:** dùng hai máy và bí danh giả. Người thử gửi tin trò chuyện bình thường, quảng cáo, yêu cầu gửi mã không kèm mã thật, lời cảnh báo “đừng gửi mã”, và tình huống thúc giục chuyển tiền giả. Thử thêm bản xem trước bị ẩn. Không gửi tiền, mở liên kết hoặc dùng dữ liệu thật. Không chụp màn hình thông báo cá nhân. Ghi số đếm và mức hiển thị, không ghi tên, số điện thoại, nội dung hay mã cuộc. Dừng nếu xuất hiện dữ liệu ngoài kịch bản.

## P1 · Giảm bỏ sót và báo nhầm

- **Dữ liệu:** cần tập hội thoại tiếng Việt có quyền sử dụng, gồm cả tin lành dễ nhầm, tiếng lóng và nhiều kiểu thiết bị. Hai người chấm độc lập trên từng tiền tố; phân xử bất đồng. Tách nguồn, họ kịch bản, cuộc và thời gian. Không dùng lại test đã xem để chỉnh luật.
- **Mô hình:** chốt trước mức báo nhầm và bỏ sót chấp nhận được theo từng nhóm. So sánh luật, luật + H0 và bản có bộ phụ trợ trên cùng dữ liệu mới. Đo cả khả năng phát hiện sớm, độ trễ, bộ nhớ và pin. Giữ phiên bản trước nếu bằng chứng chưa đủ.
- **SMS:** đánh giá riêng năm nhãn, thêm lý do dễ hiểu và kiểm thử OTP dạng chữ–số. Việc sửa nhãn hiện không tự huấn luyện. Không tự mở quyền đọc SMS hoặc tự đồng bộ.
- **Tin mới:** thử qua chu kỳ 12 giờ, khởi động lại, mất mạng, lỗi TLS và thay đổi HTML. Kiểm tra việc hủy lịch, thời điểm cập nhật cuối và bản lưu cũ. Ưu tiên nguồn dữ liệu có cấu trúc được phép khai thác nếu có.

## P2 · Điều kiện phát hành

1. Kiểm tra trên Android 16, máy cấu hình thấp, TalkBack, phông lớn, giao diện xoay ngang. Đưa chuỗi tiếng Việt về resources, rà các cảnh báo lint và lỗi bàn phím.
2. Xác nhận quyền sở hữu mã, hình ảnh, nguồn tin và từng mô hình. Với nguồn phi thương mại, xin quyền phù hợp hoặc thay thế và đánh giá lại. Không coi app miễn phí là bằng chứng đủ quyền.
3. Hoàn tất chính sách quyền riêng tư công khai, quy trình xóa tài khoản, Data safety và kiểm tra quyền theo [Google Play](https://support.google.com/googleplay/android-developer/answer/10144311). Xác nhận lại [target API](https://support.google.com/googleplay/android-developer/answer/11926878) trước khi nộp.
4. Chủ dự án quản lý khóa upload và ký bản phân phối. Kiểm tra AAB trên kênh thử nội bộ sau khi được phép. Nếu phát sinh lỗi riêng tư, dừng triển khai và phát hành bản sửa có versionCode cao hơn, không hướng dẫn xóa dữ liệu để hạ phiên bản.
