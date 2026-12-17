# Bản tin phòng tránh · Android Native V11

[APK Debug mới](../release/AntiScamUTH-V11-News-debug.apk) · [ảnh trên bản cuối](android-v11-news-verified.png) · [Tuổi Trẻ](android-v11-news-tt.png) · [Thanh Niên](android-v11-news-tn.png). APK cài trên AVD 35 khớp SHA-256 7881607c99c263f8cde27dd0aaadc3e7ae3cf7b81198ab40a00d28b99bd33048; xác minh chữ ký v2. Gradle assembleDebug, testDebugUnitTest 31/31, lintDebug 0 lỗi, 4 cảnh báo phiên bản thư viện. Bản ZIP V11 gốc giữ nguyên.

Kiểm tra bộ phân tích trên cùng bốn phản hồi HTTPS: sau thu hẹp từ khóa tránh tin trộm cắp, 22 → 15 bài (Bộ 6, VnExpress 5, Tuổi Trẻ 2, Thanh Niên 2), 15 đường dẫn ảnh hợp lệ. Đây là số bài khớp tại thời điểm thử, không phải số bài cố định hoặc chỉ số độ chính xác.

**Cách mở:** Cảnh báo → Tin cảnh báo → Tất cả nguồn và tin đã lưu. Đường dẫn cũ đến Bản tin phòng tránh vẫn dùng được. Có bộ lọc từng báo, ngày đăng theo giờ Việt Nam (chỉ ngày khi nguồn không ghi giờ), ảnh nếu tải được, tiêu đề, trích dẫn ngắn và nhãn theo luật. Không suy kết luận về cá nhân. Nhấn Đọc bài gốc mới chuyển trình duyệt ngoài đến bài của tòa soạn.

**Nguồn HTTPS:** [Bộ Công an](https://www.mps.gov.vn/chuyen-muc/canh-bao-toi-pham-1750063351) (chuyên mục cảnh báo tội phạm), [VnExpress](https://vnexpress.net/rss/phap-luat.rss), [Tuổi Trẻ](https://tuoitre.vn/rss/phap-luat.rss), [Thanh Niên](https://thanhnien.vn/rss/thoi-su/phap-luat.rss). Không gọi AI ngoài, không cần backend, phiên, API key hay quyền SMS. Thiết bị yêu cầu trực tiếp các nguồn và CDN ảnh nên nhà cung cấp có thể thấy IP, không nhận nội dung SMS hoặc hồ sơ người dùng.

**Cập nhật:** tự tải khi vào màn hình nếu dữ liệu cũ hơn một giờ hoặc lần trước lỗi; có nút cập nhật ngay. Sau lần mở đầu, WorkManager đặt lịch 3 giờ, cần mạng, pin không thấp; hệ điều hành có thể trì hoãn. Không phải push tức thì. Tối đa 6 bài mỗi nguồn, lưu riêng tối đa 50 tiêu đề và tóm tắt. Ảnh ở cache có thể bị thu hồi. Không lưu toàn văn báo. Lỗi một nguồn không xóa bản cũ; phải có mạng để mở bài gốc.

**Kiểm tra trên giả lập API 35:** cập nhật thật, xác nhận cả bốn nguồn phản hồi và không có cờ lỗi; [lưu bài](android-v11-news.png), [chọn Bộ Công an](android-v11-news-bca.png). Sau khi bật chế độ máy bay và tắt Wi-Fi, nhấn Cập nhật: [báo lỗi nguồn](android-v11-news-offline.png) nhưng [đọc được bài đã lưu](android-v11-news-offline-read.png). Đã khôi phục mạng. Không tự mở liên kết bài báo. Chưa xác nhận chu kỳ nền 3 giờ trên máy thật. Ảnh được chụp trong các vòng phát triển; không dùng làm bằng chứng độ chính xác bộ phân loại.

**Giới hạn:** từ khóa có thể lọt bài pháp luật liên quan gián tiếp hoặc bỏ sót thủ đoạn mới. RSS hữu hạn và cấu trúc HTML của Bộ có thể đổi. Không bỏ qua chứng chỉ TLS, thử vượt trang bảo vệ, thực thi nội dung HTML hay theo chuyển hướng tự động.
