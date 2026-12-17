# Mini SOC và tài liệu dự thi V11 · 17/12/2026

## Android thuần · Cảnh báo

- **Đã nối trong ứng dụng**: [AlertsTabV11](../app/src/main/java/com/uth/smsguard/AlertsTabV11.kt) dùng thành phần đội có sẵn, không WebView, không mở tuyến điều hướng mới. Nguồn duy nhất cho cảnh báo là danh sách InboxEntry được ứng dụng đọc từ kho máy. Đếm trên danh sách được cấp, không suy ra tổng toàn hệ thống. Tất cả / Chưa xem / Nguy cơ cao độc lập, mới nhất trước, mở thêm từng 5 mục. [Phép chiếu](../app/src/main/java/com/uth/smsguard/AlertBoardV11.kt) không sao chép tóm tắt SMS, số điện thoại hoặc tên vào giao diện danh sách.
- Giữ mở hồ sơ, thử lại tác vụ thất bại, lịch sử, cài đặt thông báo, xem trước lời nhắc chung và màn hình nguồn chính thức. Bản tin ngoại tuyến dựa trên OfflineAdvice.java và SHARE_TEXT trong UthApp.kt, không giả cập nhật trực tiếp. Không tự gọi, truy cập liên kết đầu vào, cài APK hay gửi tin.
- **DONE build và test JVM**: Tân xác nhận 29/29, gồm [hai test](../app/src/test/java/com/uth/smsguard/AlertBoardV11Test.kt) kiểm đếm, sắp thời gian, lọc khi đã xem, danh sách trống và loại tóm tắt. **Nghiệm thu giao diện do Tân điều phối**: trên máy cần kiểm tab rỗng và có dữ liệu, thay đổi đã xem sau mở hồ sơ, nút xem thêm, xem trước lời nhắc và quay lại, thông báo, SMS lỗi/thử lại. Không coi test API bên dưới là nghiệm thu thao tác Android.

## Kiểm tra truyền đa phương tiện · chỉ số kỹ thuật, không phải nghiên cứu

**PASS trên Full API thật qua HTTP loopback**, hai phiên tạm Giám khảo / Quản trị và SQLite thử nghiệm tách riêng, không giả lập bộ phân tích. 7 yêu cầu Giám khảo: 2 ảnh, 2 âm thanh, 1 video và 2 tệp. Nhật ký Giám khảo 7, Quản trị 0, không mục nào lưu nội dung gốc. Đã đăng xuất cả hai. Không ghi tên người, đoạn âm thanh, nội dung bản chép lời hay khóa phiên vào báo cáo.

| Kênh | Đầu vào được phép dùng | Kết quả kiểm tra |
|---|---|---|
| QR và OCR | payment_qr trong test_local_flow, ảnh chữ của test_secure | QR_CONTENT và OCR_TEXT; ảnh chữ được phân loại HIGH_RISK |
| WAV | Mẫu nhiễu kỹ thuật trong test_mobile_v10, 16 kHz, 8 giây | Đọc đủ 128.000 mẫu, 2 cửa sổ |
| FLAC | Mẫu đầu VN dev đã xem trong test_local_flow, đọc vào RAM, không trích xuất ra máy | Có bản chép lời; danh tính vẫn chưa xác minh |
| MP4 | clip() của test_guards, chỉ khung xám | 12 khung không có mặt, không kết luận thật/giả |
| TXT / APK | 6 byte như test_mobile_v10 và APK demo của nhóm trong release/android-share, khớp SHA-256 đã phát hành | Nhận dạng APK, 8.159.246 byte, 5 quyền. Lần quét cục bộ YARA và ClamAV không khớp; không bảo đảm an toàn. Không cài đặt |

Không dùng tập đánh giá khóa, không tải dữ liệu. Tệp kỹ thuật phục vụ thao tác nằm ở cache riêng trên E; không đưa vào gói nghiên cứu.

## Nghiệm thu Web

**DONE – vận hành trên Core thử nghiệm.** Giữ [giao diện hiện tại](../api/soc.html). Tìm kiếm theo mô tả tiếng Việt hoặc mã đã biết; chọn thêm rủi ro và trạng thái. Thống kê, dòng thời gian và PDF theo cùng bộ lọc trên tối đa 100 mục gần nhất, không gọi là tổng toàn hệ thống. Khi dữ liệu khớp đã thay đổi trong lúc tải, dừng xuất và đề nghị kiểm tra lại. Đồ thị và số đo hiệu năng có phạm vi riêng ghi tại giao diện.

- Trước sửa: ca kiểm thử trường mã bất thường lộ chuỗi mẫu trên dòng thời gian. Sau sửa chỉ hiện nguồn, trạng thái, mức rủi ro và tên dấu hiệu đã biết; mã lạ trở thành mô tả chung. Bản in không có mốc giờ từng vụ, mật khẩu, nội dung, biểu mẫu hay lịch sử. PDF hiển thị ngày UTC, không chứa mã vụ, mã dấu hiệu hay tệp gốc.
- Giám khảo mở **Diễn tập ứng cứu** ở sự cố của mình. Ba ô đánh dấu chỉ nằm trong bộ nhớ tab. Lịch sử và chuyển trạng thái dùng hai đường dẫn riêng demo/history và demo/resolve, không gọi đường quản trị. Không có tạo tài khoản, lưu hay đọc bằng chứng. Khi đăng xuất, xóa dữ liệu hiển thị, bộ lọc, danh sách đánh dấu, đồ thị và thông tin tạo tài khoản.
- Quản trị có biểu mẫu cấp tài khoản cá nhân, không gửi trường vai trò; xóa mật khẩu ngay khi gửi, không đưa vào báo cáo. Mỗi lần mở lịch sử chỉ hiện kết quả yêu cầu gần nhất. Xem hướng dẫn ứng cứu theo tình huống ngay dưới kết quả.

## Bằng chứng và giới hạn

1. **PASS** tại root: chạy lần lượt `node research/test-soc-ui.cjs`, `node research/check-soc-pdf.cjs`, `node --check research/browser_pdf.cjs`. Kiểm giới hạn tệp, lọc phối hợp, ẩn dữ liệu, phân trang, xref, SHA-256 và thay đổi byte. Phần mô phỏng trình duyệt của test-soc-ui chỉ khởi chạy nếu thêm --serve.
2. **PASS với dữ liệu giả lập và API Core thật**: phiên chính chạy [exercise(false,true) và v11()](browser_pdf.cjs) qua trình duyệt tích hợp ở 127.0.0.1:18194 trên SQLite tạm. Đã kiểm ba tin, đồ thị, tạo PDF đến bước trả mã SHA-256, diễn tập, lọc, đổi vai trò, kho Quản trị ban đầu rỗng, chặn tên dành riêng, tạo tài khoản và báo trùng, chứng cứ lưu có chủ đích, đối chiếu mã và xem nhật ký đọc. Sau đăng xuất, không còn dòng sự cố/đồ thị; nút phân tích bị khóa, vùng cấp tài khoản ẩn.
3. **Chưa xác minh** tệp PDF sự cố đã ghi xuống đĩa qua trình duyệt V11 hoặc bốn kích thước màn hình bằng Chrome standalone. Sandbox timeout Page.navigate; không chạy lại ngoài sandbox do quyền bị từ chối. Trình duyệt tích hợp ghi hai ERR_ABORTED với phản hồi 204, trạng thái sau thao tác đã kiểm. Không dùng kết quả tải V8 để chứng nhận V11. SHA-256 đối chiếu với mã tin cậy, không thay chữ ký số.

## Tài liệu dự thi

- [Poster A3](poster-uth-v11.pdf) · [HTML](poster-uth-v11.html) · [12 slide 16:9](slides-uth-v11.pdf) · [HTML](slides-uth-v11.html). Bản slide HTML cần đặt cùng [đồ thị V6/V7](domain-evidence-v7.png). Bản PDF raster dùng để chiếu hoặc in; dùng HTML để tìm chữ.
- [Xuất](hao-export-v11.ps1) với [trình đóng gói](hao-pdf-v11.cjs) chỉ ghi mới. Windows.Data.Pdf mở 1 + 12 trang và render đủ 13 trang. Đã xem ảnh thu nhỏ, kiểm dấu tiếng Việt sau khi sửa lỗi mã hóa ở bản nháp, không thay bản V7.
- [Nghiên cứu V11](HUNG-V11.md): so cùng 935 đoạn VN dev đã xem, không phải tập ngoài. Thêm một cảnh báo đúng và hai cảnh báo nhầm; chưa đủ bằng chứng cải thiện. Thời gian chỉ phần âm học, không phải thời gian ứng dụng hay webhook. Không dùng demo làm dữ liệu nghiên cứu.
