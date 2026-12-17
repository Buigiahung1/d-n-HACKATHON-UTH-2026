## 17/12 · V8 · DONE Mini SOC và công cụ khảo sát
[Kiểm tra Chrome](browser_pdf.py) với --core: ba lượt SMS → HIGH_RISK → liên kết lặp hai lần → PDF 1.778 byte, SHA-256 và che dữ liệu đúng → đồ thị trống sau đăng xuất. Cấu hình đầy đủ tải PDF 1.320 byte. [Khảo sát](survey.md): luồng hủy và nộp 20 câu đã thử trên DB tạm; không có kết quả sinh viên. [Tài liệu hiện hành](PRODUCT-V8.md) thay các diễn giải V7 nếu khác nhau.

## 17/12 · DONE nghiệm thu bản V7
[Slide 12 trang](slides-uth-v7-final.pdf), [poster A3](poster-uth-v7-final.pdf), [bằng chứng](evidence-demo-redacted.pdf): Windows.Data.Pdf render đủ 14 trang. [Mini SOC thật](soc-demo-v7.png) kết quả bốn tin minh họa; Chrome tải đúng 1.985 byte và khớp SHA-256, đăng xuất. [Kiểm tra giao diện](test-soc-ui.cjs) qua trình duyệt với API giả lập, có phân biệt máy quét không khả dụng/không khớp. [Phản biện 50 câu](../JUDGE_QA.md) cập nhật. PDF trình chiếu raster, dùng HTML để đọc văn bản.

# Hào · 16/12/2026

## Nghiệm thu trình duyệt

DONE kiểm tra SHA-256 của bằng chứng trong kho và PDF, loại dữ liệu thô, từ chối PDF bị thêm byte. [Mẫu PDF 4 lượt giả lập](evidence-demo-redacted.pdf) lấy từ Blob của UI, hash đối chiếu độc lập 718a8eb1a5737d46f6d8d83c62b4d16c5c823f06fe8ee66535f46fec5e9ca938. Không lưu nội dung tin. Chưa xác nhận hộp tải file của trình duyệt tích hợp vì không nhận sự kiện download. Đã kiểm tra lịch sử điều tra và dọn màn hình khi logout, bổ sung chỉ số độ trễ, lỗi theo vai trò.

- DONE bộ tạo PDF Mini SOC cục bộ: [kiểm thử](check-soc-pdf.cjs) bằng Node kiểm lọc trường, 1–100 dòng, 25 dòng/trang, xref, thay đổi byte và SHA-256 của bằng chứng. Windows.Data.Pdf mở và render đủ 4 trang A4 của fixture 100 dòng, kiểm ảnh trang đầu. Không dùng fixture làm số liệu nghiên cứu. Chỉ xuất ngày UTC, loại nguồn, rủi ro, trạng thái và cờ còn lưu từ dữ liệu đã lọc; không xuất mã hồ sơ, mã dấu hiệu, bộ lọc, nội dung, tên tệp hoặc hash nội dung. Mã đối chiếu PDF cần giữ độc lập; không phải chữ ký số hay chứng nhận nguồn gốc.
- IN_PROGRESS nghiệm thu 8091: tải PDF → giữ mã SHA-256 → chọn tệp đối chiếu → kiểm bản thay đổi. Owner chọn “Kiểm tra bằng chứng” khi còn dữ liệu để đọc vào RAM, so SHA-256 và bỏ nội dung; Judge không có nút. Chưa xác minh trình duyệt ở bước này.

DONE: cập nhật số liệu LA eval riêng, xuất [poster](poster-uth-paired.pdf) và [slide](slides-uth-paired.pdf) mới, kiểm tra cấu trúc PDF và thumbnail poster/trang 7. SOC thật đã thử 2 vai trò và CSS in. BLOCKED: trình duyệt không hỗ trợ printToPDF cho sự cố.

- DONE (cấu trúc): [poster A3](poster-uth.html), [12 slide](slides-uth.html). Node đã kiểm 12 trang, ảnh biểu đồ tồn tại, liên kết poster, điều hướng phím qua DOM mô phỏng. Số liệu từ PROGRESS, KNOWN_ISSUES và audio-diagnostics-v3.json. Không phải test cuối.
- IN_PROGRESS Mini SOC: đếm REVIEW, đang mở và đã đóng trước lọc trên tối đa 100 bản ghi; phản hồi lọc rỗng và mất mạng; hướng dẫn sau bấm link. Node kiểm cú pháp và hàm đếm với danh sách trống / hai trạng thái. Cần kiểm trình duyệt thật, PDF, lịch sử và SHA-256 cho owner.
- DONE [poster PDF A3](poster-uth.pdf) 1 trang, [slide PDF 16:9](slides-uth.pdf) 12 trang. Xuất bằng [PowerShell](hao-export.ps1) và [Node](hao-pdf.cjs) từ HTML, không dùng Chrome. Windows.Data.Pdf mở và render đủ 13 trang, kích thước 1122,52 × 1587,4 và 1280 × 720 DIP. Đã xem ảnh thu nhỏ từng trang, biểu đồ ở trang 8; nên mở ảnh gốc để đọc trục nhỏ. PDF là ảnh raster, dùng HTML để tìm/chọn chữ. PENDING rà 50 câu hỏi và thu ảnh ứng dụng.

## Kịch bản nói và thao tác · 4 phút

0:00–0:40 · Slide 1–3. “Một giọng quen không xác nhận người nhận tiền. Hãy xem bốn lời nhắn ghép lại làm thay đổi quyết định như thế nào.”

0:40–1:10 · Slide 4–5. Chỉ tách biệt nội dung, giọng và danh tính. Giới thiệu mã dấu hiệu có thời hạn, không khẳng định mọi dữ liệu đều biến mất sau năm phút.

1:10–2:00 · Slide 6–9. “Mức tăng F1 chưa có ý nghĩa thống kê. Cùng LFCC, điểm AUC trên LA thấp hơn ngẫu nhiên. Đó là lý do không dùng giọng để xác thực.”

2:00–3:30 · Slide 10. Theo [DEMO_GUIDE](../DEMO_GUIDE.md), nhập bốn câu riêng bằng Giám khảo, chỉ ra các mã, xóa ngữ cảnh, đăng xuất. Dùng Quản trị tạo dữ kiện giả lập mới, chọn Điều tra rồi Đã xử lý. Không đưa mật khẩu lên màn chiếu.

3:30–4:00 · Slide 11–12. Nêu p95 khi tranh I/O, giới hạn tập dev và kiểm thử còn thiếu. “Hãy dừng chuyển tiền và gọi lại số đã lưu.”
