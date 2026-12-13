# Demo Bot Zalo AntiScam UTH

## Demo trong 2 phút

1. Mở [zalo-01 trên máy tính](http://127.0.0.1:3001/#/bots/b_zalo_01). Chỉ vào trạng thái **Đã kết nối** và **AI trả lời**. Giữ backend chạy và giữ cáp USB nếu mở dash trong app Android.
2. Dùng tài khoản Zalo khác nhắn riêng cho tài khoản đang chạy bot. Gửi từng câu và đợi phản hồi rồi mới gửi câu tiếp theo.
3. Mở tab **Hội thoại** của bot để đối chiếu tin đến và tin bot gửi. Chỉ chiếu chat dùng để demo.

| Gửi vào Zalo | Phản hồi mong đợi |
| --- | --- |
| Bạn ăn cơm chưa? | Chưa thấy dấu hiệu lừa đảo rõ ràng. |
| Không chia sẻ mã OTP với bất kỳ ai. | Chưa thấy dấu hiệu lừa đảo rõ ràng. |
| Gửi tôi mã OTP để nhận quà. | Cảnh báo yêu cầu cung cấp mã xác thực. |

## Bài nói 35 giây

> Người dùng gửi tin vào chat riêng với bot Zalo. Bot chấm nội dung bằng Logistic Regression chạy trên máy chủ của nhóm, rồi kiểm tra yêu cầu cụ thể như gửi OTP, chuyển tiền hay cấp quyền thiết bị. URL được phân tích riêng. Với cùng từ OTP, lời nhắc không chia sẻ và yêu cầu gửi OTP cho người khác nhận hai kết quả khác nhau. Bot gửi phản hồi về đúng chat và không trừ token cho lượt phân tích cục bộ.

## Vấn đáp nhanh

- **QR dùng làm gì?** QR cấp phiên Zalo cho bot. Người quản trị quét lúc kết nối lần đầu và quét lại khi Zalo hết hạn hoặc thu hồi phiên.
- **Mô hình học gì?** Mẫu cụm ký tự 3–5 ký tự trong SMS tiếng Việt. Chính sách cảnh báo mạnh còn xem câu có yêu cầu hành động nhạy cảm hay không.
- **Giảm báo nhầm bao nhiêu?** Trên 563 mẫu SMS, tin hợp lệ bị báo nhầm giảm từ 250/430 xuống 36/430, tương ứng 58,14% xuống 8,37%. Mức phát hiện lớp rác/lừa đảo giảm từ 132/133 xuống 102/133.
- **Có kết quả trên Zalo thật chưa?** Kiểm tra nhật ký trước buổi demo đã ghi nhận 4 phản hồi từ mô hình mới ở trạng thái `delivered`. Đó là bằng chứng luồng gửi hoạt động. Các chỉ số chính xác ở trên được đo trên SMS công khai.
- **Vì sao miễn token?** Mô hình suy luận trên máy chủ của nhóm. Phần nhận tin và tự trả lời của bot AntiScam đã qua kiểm thử với số dư 0. Kết nối Zalo vẫn cần Internet.
- **Có đảm bảo tin nhắn an toàn không?** Kết quả chỉ phản ánh dấu hiệu trong dữ liệu đã phân tích. Khi có yêu cầu chuyển tiền hoặc cung cấp mã, vẫn cần xác minh qua kênh chính thức.

Nếu tin chưa hiện phản hồi trong lượt demo, mở **Hội thoại** để xem tin đã vào hay chưa. Có thể dùng các phản hồi đã gửi trong chat thử để trình bày và nói rõ đó là lượt chạy trước.
