**Cập nhật 17/12 · 3.0:** Demo bốn câu là kiểm tra chức năng, không phải bằng chứng tăng độ chính xác. Không dùng điểm giọng xác nhận danh tính. Miễn phí Admin/Judge không bỏ xác thực hoặc giới hạn tốc độ. [Số liệu và điều chưa đạt](OVERNIGHT_REPORT.md) · [Phương pháp, bảng và demo](research/PRODUCT-V7.md).

> **Mốc ban đầu** — xem [kết quả cập nhật](research/PHASES.md), [API và vận hành](research/OPERATIONS.md), [kiểm thử](research/checkpoints.md) trước khi sử dụng số liệu hoặc trả lời phản biện.

# Phản biện · SMS gốc (1–24) và sản phẩm 3.0 (25–50)

1. **Mục tiêu?** Sàng lọc tin nhắn, không xác thực người gửi.
2. **Đóng góp?** Tách tín hiệu spam, hành vi và lịch sử trong quyết định có thể kiểm tra.
3. **Giả thuyết?** Thêm luật tăng recall nhưng có thể giảm precision.
4. **Nhãn dương?** Spam_or_scam, không phải scam thuần.
5. **Nguồn?** Vietnamese SMS Dataset, xem DATASET_REPORT.
6. **Giấy phép?** Manifest ghi CC BY 4.0; cần đối chiếu trước phân phối.
7. **Tập train?** 2090 dòng theo báo cáo gốc.
8. **Validation?** 447 dòng, 119 dương.
9. **Chống leakage?** Kiểm tra group_id giao nhau trước đánh giá.
10. **Đã loại hết leakage?** Không, chiến dịch khác ID có thể trùng.
11. **Vì sao hash khác?** CSV checkout dùng LF; ghi lại bản ghi bằng csv.writer khớp manifest.
12. **Seed?** 42 theo pipeline gốc.
13. **CV?** 5 fold theo báo cáo cũ, không chạy lại.
14. **Test cuối?** Không dùng trong phiên này.
15. **Threshold?** Đọc trọng số gốc, không fit lại.
16. **Baseline?** N-gram ký tự và sigmoid.
17. **Đầu ra là xác suất scam?** Không, không có calibration scam.
18. **Kết hợp điểm?** Dùng ưu tiên luật, không cộng điểm.
19. **ML báo spam thì sao?** Ít nhất REVIEW nếu dữ liệu đủ.
20. **OTP có luôn nguy hiểm?** Không, xét động từ và phủ định.
21. **Câu phủ định phức tạp?** Có thể bỏ sót yêu cầu cùng mệnh đề.
22. **Xử lý không dấu?** NFKD và bỏ dấu kết hợp.
23. **Zero-width?** Bỏ ký tự Cf ở nhánh luật.
24. **Viết tắt?** ck được xét cùng lịch sử đổi số.
25. **Ngữ cảnh từ đâu?** Với Mini SOC, lịch sử tối đa 6 lượt lưu mã dấu hiệu, không phải toàn văn. Hết hạn sau 5 phút không hoạt động hoặc khi người dùng xóa. Ảnh QR hoặc bản chép giọng có thể bổ sung tín hiệu.
26. **Tin lịch sử có đáng tin?** Không, có thể bị giả mạo.
27. **Cách ly phiên?** API bảo vệ kết hợp thông tin xác thực, phiên và mã hội thoại. Kho Giám khảo tách khỏi Quản trị; không cho tự cấp vai trò.
28. **Mất model lúc chạy?** Không trả LOW khi inference ném lỗi.
29. **Thiếu model lúc khởi động?** Kiểm tra model lõi trước khi chạy. Video và bộ quét là tùy chọn; thiếu chúng không được báo an toàn.
30. **Có mở URL?** Không truy cập liên kết trong tin, mã QR hoặc bản chép. Tệp từ kênh bot phải qua đồng ý và kiểm tra nguồn được phép.
31. **Xác minh người thân?** Android debug mở danh bạ hoặc trình quay số, không tự gọi. Tự khai đã gọi không được hạ mức rủi ro.
32. **Nếu đã chuyển tiền?** Gọi ngân hàng ngay qua kênh chính thức.
33. **F1 SMS?** 0,9478 so với 0,9512 ở phương án có trọng số trên 447 nhãn hỗn hợp. McNemar p = 1, chưa đủ bằng chứng cải thiện; không gọi đây là F1 nhận diện lừa đảo thuần.
34. **Hybrid bỏ sót?** 0 trên validation ở ngưỡng REVIEW, không đảm bảo tương lai.
35. **Chi phí?** Thêm 165 FP để giảm một FN.
36. **FPR hybrid?** 53.96%, chưa phù hợp bật mặc định.
37. **Độ trễ gồm mạng?** Không. Hai worker gọi trực tiếp webhook cục bộ với PNG nhỏ; p95 ba lượt 84,73 / 68,09 / 84,93 ms. Không phải độ trễ Zalo hay suy luận AI.
38. **Có CI chưa?** Bootstrap 2.000 lần theo người nói. LA 20 dB V7 AUC 0,7073 (CI 95% 0,6078–0,7803); chỉ 5 người nói, không suy rộng.
39. **EER?** LA nội bộ 20 dB: 34,6%. Tại ngưỡng định trước 0,5, recall chỉ 33%, FPR 10,6%. Không chọn ngưỡng theo EER trên test.
40. **Whisper chứng minh giọng thật?** Không, ASR chỉ chuyển lời.
41. **Audio chia thế nào?** Giữ riêng người nói và A05/A06 trong train. Chuyên gia VN → LA sạch AUC 0,5271; router đã học cả hai miền, không lấy 0,9755 làm external. Hist cũ trên LA eval riêng đạt 0,4191.
42. **Zalo thật?** Kiểm thử polling và phản hồi bằng transport cục bộ với AI thật. Chưa xác nhận giao tiếp nền tảng. Bí mật chỉ ở backend.
43. **Vault đã mã hóa?** Có mã hóa bằng chứng SMS được phép lưu. Kiểm tra toàn vẹn kho và SHA-256 bản xuất. Hash đi cùng tệp không chứng minh nguồn phát hành hay thời điểm.
44. **SOC có realtime?** Giao diện làm mới danh sách từ API. Không phải hệ giám sát liên tục ở quy mô production.
45. **Chống lộ file?** Quét theo nội dung, gửi phần mở rộng thay vì tên. Không chạy mẫu, không giữ tệp quét trong Vault, không diễn giải “không khớp” là “an toàn”.
46. **Xác thực API?** Mini SOC dùng mật khẩu và phiên thu hồi được. Admin/Judge miễn phí cả hai chế độ, nhưng vẫn áp dụng phân quyền và giới hạn tốc độ.
47. **Giới hạn đầu vào?** Tin 16.000 ký tự, tệp quét 12 MiB, MP4 24 MiB và 30 giây. Không nhận video làm căn cứ duy nhất để kết luận.
48. **Có đạt MASVS?** Chưa có kiểm định. Đã thử API 35 giả lập, chưa nghiệm thu SIM, thiết bị thật hay ký sản xuất.
49. **P1?** ONNX đa khung và ClamAV/YARA đã qua kiểm thử chức năng; chưa có kiểm định video độc lập hay đánh giá bộ mã độc. Chỉ dùng EICAR và tệp vô hại.
50. **Điều kiện phát hành?** Chấm mù 200 hội thoại thật, khóa dự đoán, hai người độc lập, phân xử, κ theo cặp và CI theo vụ; thêm nguồn giọng mới hợp lệ, thiết bị thật, bot thật, tải ổn định và kiểm tra giấy phép.
