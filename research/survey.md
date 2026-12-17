# A/B quyết định trên 20 tin nhắn minh họa · 17/12

**Trạng thái:** công cụ ngoại tuyến, chưa có kết quả người thật. Các tình huống và đáp án giả định không phải vụ lừa đảo thực tế. Trước tuyển mẫu, cần hai người độc lập rà đáp án, thử độ dễ hiểu, thống nhất quy trình đồng thuận, người phụ trách và thời hạn xóa. Không trộn pilot vào mẫu chính. Không dùng nghiên cứu này chỉnh ngưỡng AI.

## Điều phối tại một máy

Chạy PowerShell tại root, một dịch vụ trên máy do nhóm kiểm soát. Không mở cổng LAN, không dùng chung tài khoản hệ điều hành với người tham gia. Dùng hồ sơ trình duyệt riêng chỉ mở trang khảo sát. Không chạy nhiều bản hoặc nhiều thẻ. Không lưu lịch tham dự gắn với thứ tự trả lời.

    .venv/Scripts/python.exe -B -m research.survey init
    .venv/Scripts/python.exe -B -m research.survey serve

Khởi tạo một lần, không ghi đè. Người điều phối đặt cụm mật khẩu ≥16 ký tự ở terminal, giữ riêng; không đưa cho sinh viên. Khi khởi động, ứng dụng gọi api.server.assess cục bộ trên 20 câu cố định, kiểm SHA-256 bộ câu/đáp án/gợi ý với mốc khởi tạo, không dùng đáp án tạo gợi ý. Nếu khác thì không trộn kết quả. Chỉ mở http://127.0.0.1:18195/ trên máy. Không cần Internet.

1. Mỗi sinh viên từ 18 tuổi chỉ tham gia một lần, tự nguyện, không ảnh hưởng điểm học. Điều phối trực tiếp bảo đảm không lặp, **không lập danh sách danh tính**. Giải thích dữ liệu lưu và quyền hủy. Không huấn luyện trước, không gợi ý trong lúc làm.
2. Đồng ý → lấy thăm ngẫu nhiên không hoàn lại từ số vị trí A/B còn trống. A chỉ thấy câu; B thấy thêm mức rủi ro và hành động gợi ý thật của phần mềm, có thể sai. 20 câu gồm 10 yêu cầu cần dừng xác minh và 10 đối chứng, xáo trộn độc lập. Đích là **50 bài hoàn tất mỗi nhóm**. Không hiển thị đáp án cho người tham gia.
3. Nộp sau đủ 20 câu mới ghi một dòng. Trước đó có thể hủy bất cứ lúc nào; mất kết nối dùng kiểm tra phiên, không mở bài mới. Sau 10 phút không trả lời hoặc khi dừng dịch vụ, bài dở bị hủy. Trước khi bàn giao máy, kiểm tra đã nộp/hủy và quay về trang đầu. Ứng dụng không ghi người từ chối/hủy. Có thể có sai lệch do bỏ cuộc.
4. Dừng bằng Ctrl+C; người điều phối chạy lệnh sau để xem **chỉ tổng hợp**, không có endpoint đọc báo cáo. Không công bố khi chưa đủ mẫu. Không có ID cá nhân, câu trả lời chi tiết, tên, IP, timestamp hay nội dung tin nhắn trong bảng kết quả. Không thể rút riêng bài sau khi nộp. SQLite trong research/survey-private/ **không mã hóa**: giới hạn quyền hệ điều hành cho điều phối, không đóng gói/sao lưu công khai, xóa theo lịch đã công bố. Mật khẩu CLI không thay thế bảo vệ tệp.

    .venv/Scripts/python.exe -B -m research.survey report

## Phân tích đã định trước

Đơn vị độc lập là **sinh viên**, không phải 2.000 câu. Chính: tỷ lệ sai mỗi người = sai/20; phụ: bỏ sót/10 câu cần cảnh giác, báo nhầm/10 đối chứng, tổng thời gian/20. Đồng hồ monotonic từ khi máy chủ cấp câu đến lúc nhận lựa chọn, gồm đọc và chi phí trình duyệt cục bộ; không tính đồng thuận hoặc xác nhận nộp. Không loại ngoại lệ sau khi thấy kết quả. Báo trung bình và trung vị theo nhóm; chênh trung bình B − A, âm là giảm, khoảng 95% bootstrap percentile 4.000 lần theo người riêng trong mỗi nhóm, seed 20261217. Không suy rộng cho tình huống thật; 100 là quy mô kế hoạch chứ không phải tính toán công suất. Không diễn giải khoảng tin cậy như bằng chứng nguyên nhân nếu quy trình phân nhóm bị vi phạm.

## Kiểm thử riêng

    .venv/Scripts/python.exe -B -m unittest research.test_survey

Đạt 5/5, dùng SQLite tạm và HTTP loopback cổng động, không truy cập hoặc tạo DB nghiên cứu. Mẫu kiểm thử giả lập 100 × 20 chỉ kiểm quota và giao thức; không dùng làm dữ liệu khoa học. Chưa nghiệm thu trình duyệt với người thật.
