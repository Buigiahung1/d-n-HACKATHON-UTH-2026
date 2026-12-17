# AntiScam UTH 3.0 · Kiểm chứng trước giao dịch

**Câu hỏi nghiên cứu.** Đặc trưng phổ và pha có giúp phát hiện giọng tổng hợp khi có nhiễu mà không tăng báo nhầm? Tín hiệu âm học không xác minh người nói. Nội dung yêu cầu chuyển tiền, tín hiệu tổng hợp và kết quả xác minh độc lập là ba loại bằng chứng khác nhau.

## Quy trình và giới hạn suy luận

- [Mã trích đặc trưng](features_v7.py), [thử nghiệm ghép cặp](routed_v7.py), [ước lượng bất định](uncertainty_v7.py). Dùng lại đặc trưng train của VoiceSpoof-VN và ASVspoof 2019 LA. Tách theo người nói từ partition train, giữ A05/A06 khỏi fit; không dùng LA dev 1.200 hoặc LA eval 2.300 để chọn mô hình/ngưỡng. Mỗi gốc cùng các biến đổi nằm cùng phía. Đối chiếu mô tả partition V4, hash PCM tối đa 4 giây và tái lập mọi metric V6 trước so sánh. Không loại trừ bản gần trùng hoặc nguồn ghi âm chung chưa có định danh.
- 60 biến LFCC; thêm thống kê năng lượng theo dải sau trừ nền, độ phẳng phổ và độ cong pha để có 164 biến. Hai chuyên gia và một bộ định tuyến học trên đặc trưng, không cấp mã nguồn, người nói hay nhãn attack lúc dự đoán. Mỗi mẫu train có bản sạch, biến đổi và nhiễu ngẫu nhiên. Mốc phân loại cố định 0,5; EER chỉ mô tả. Bootstrap ghép theo người nói 2.000 lượt, loại lượt thiếu lớp. So sánh trên cùng probe qua nhiều vòng phát triển có nguy cơ lạc quan.
- [Kết quả đầy đủ](routed-v7.json) · [CI và latency](uncertainty-v7.json) · [Biểu đồ](domain-evidence-v7.png). Điểm dưới đây là **nội bộ**, không thay thế phép thử khác nguồn.

| Miền và biến đổi | AUC V6 → V7 | CI 95% AUC V7 | EER | F1 | Precision | Recall | FPR | FNR |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| VN clean | 0.9887 -> 0.9934 | 0.9858 - 0.9979 | 0.0400 | 0.8318 | 0.7295 | 0.9674 | 0.0660 | 0.0326 |
| VN snr20 | 0.8368 -> 0.8613 | 0.8219 - 0.9141 | 0.2280 | 0.5323 | 0.4094 | 0.7609 | 0.2020 | 0.2391 |
| VN ulaw | 0.9418 -> 0.9614 | 0.9185 - 0.9714 | 0.1000 | 0.7167 | 0.5811 | 0.9348 | 0.1240 | 0.0652 |
| VN rate | 0.8741 -> 0.8967 | 0.8426 - 0.9302 | 0.1680 | 0.6000 | 0.4747 | 0.8152 | 0.1660 | 0.1848 |
| LA clean | 0.9442 -> 0.9755 | 0.9678 - 0.9860 | 0.0940 | 0.8024 | 0.9912 | 0.6740 | 0.0060 | 0.3260 |
| LA snr20 | 0.5641 -> 0.7073 | 0.6078 - 0.7803 | 0.3460 | 0.4596 | 0.7569 | 0.3300 | 0.1060 | 0.6700 |
| LA ulaw | 0.7561 -> 0.9359 | 0.9096 - 0.9680 | 0.1500 | 0.8316 | 0.8904 | 0.7800 | 0.0960 | 0.2200 |
| LA rate | 0.5942 -> 0.6558 | 0.5825 - 0.7219 | 0.3940 | 0.4545 | 0.7843 | 0.3200 | 0.0880 | 0.6800 |

Trên LA 20 dB, ΔAUC +0,1432 (CI 95% +0,1072 đến +0,1836); recall tăng 19,6% → 33,0%, nhưng vẫn bỏ sót 335/500 mẫu giả. Chỉ 5 người nói nên CI không đại diện mọi giọng. VN 20 dB có ΔAUC CI chứa 0 và FPR 20,2%. Khi đổi tốc độ lấy mẫu LA, AUC chỉ 0,6558. CPU một luồng, 100 dự đoán đơn sau warm-up, P50/P95/P99: VN 1,20/2,13/3,99 ms; LA 1,03/2,01/2,41 ms. Không gồm giải mã, trích đặc trưng, ASR hoặc HTTP.

**Đối chứng ngoài trước V7**: [LA eval](paired-la-v3.json), 2.300 đoạn, Hist AUC 0,4191 (CI 95% 0,3866–0,4522). Không đảo nhãn, không diễn giải chênh lệch với V7 là cải thiện external. Chưa có corpus thứ ba được phép, chưa thấy. Không đổi mô hình phục vụ. Tiếp theo: khóa cấu hình trước khi lấy corpus độc lập, ghi nguồn và nhóm người nói, báo riêng từng codec/attack và độ dài ngắn.

## Vì sao không đưa V7 vào mặc định?

[Phân tích dịch chuyển](shift-v7.json) từ [cache đã khóa, không fit lại](shift_v7.py). Ở đây “chỉ VN” là chuyên gia chỉ học VN; bộ định tuyến V7 **đã học cả hai miền**. Cùng probe, không đổi dấu, không chọn lại ngưỡng.

| Hướng và điều kiện | AUC chỉ học nguồn | AUC chỉ học miền đích | AUC định tuyến | Sai miền của bộ định tuyến |
|---|---:|---:|---:|---:|
| VN → LA sạch | 0,5271 | 0,9565 | 0,9755 | 2,50% |
| VN → LA 20 dB | 0,5820 | 0,6670 | 0,7073 | 8,50% |
| LA → VN sạch | 0,3673 | 0,9952 | 0,9934 | 0,84% |
| LA → VN 20 dB | 0,1980 | 0,8879 | 0,8613 | 1,86% |

Trên VN nhiễu, định tuyến kém chuyên gia VN (−0,0267 AUC). Điểm cao khi cả hai miền đã biết không chứng minh chuyển miền. Với từng khối đặc trưng, chia theo độ lệch chuẩn trên train sạch gộp, tính trung bình mỗi người nói rồi trung bình theo lớp trong từng miền. Cosine giữa hai vector “giả trừ thật” ở điều kiện sạch là −0,421 (LFCC), −0,298 (phổ), −0,127 (pha). Đây là mô tả, không phải nguyên nhân: VN chỉ có 8 người nói ở lớp giả so với 38 ở lớp thật, LA 5 mỗi lớp. Khác biệt kênh thu, người nói và cách tạo giả có thể lẫn nhau.

Không phát hiện vector trùng chính xác khi đối chiếu từng cặp train–probe VN/LA, bao gồm các biến đổi, cả 60 và 164 chiều. Kiểm tra này không phát hiện gần trùng hoặc cùng nguồn có biến đổi. Cần khóa giao thức, lấy nguồn độc lập hợp lệ; không đảo điểm, không điều chỉnh trên test.

## Khả năng sản phẩm

- Video MP4 tối đa 24 MiB, 30 giây, 900 khung, tối đa 12 khung lấy đều. Chỉ dùng khung một mặt rõ. Bỏ phiếu theo tín hiệu từng khung; khi trái dấu thì không kết luận. Dao động giữa các điểm liên tiếp không phải kiểm định đồng bộ môi–tiếng. Chưa có C2PA/DeepfakeBench. Đã kiểm thử MP4 không mặt và MP4 mặt minh họa qua bộ dò thật và ONNX, không công bố độ chính xác video.
- [DeepfakeGuard V2 by Samson Siby](https://huggingface.co/Samson5827/deepfakeguard-v2), revision 1ad78199be614e8aa1a3c32535127f246eaaf250, Celeb-DF (v2), Li et al., CVPR 2020. [Điều kiện](audio-cache/video-guard-v2/LICENSE): chỉ nghiên cứu, giảng dạy, phi thương mại; tuân thủ điều khoản Celeb-DF, không dùng làm căn cứ duy nhất để quyết định về con người. SHA-256 ONNX được kiểm trước nạp. Không đóng gói lại trọng số.
- Quét tĩnh: SHA-256, nhận diện header, đọc quyền chuẩn trong binary manifest, YARA cho EICAR và dấu hiệu macro tự chạy, ClamAV 1.5.5 cùng main/daily/bytecode đã được FreshClam kiểm tra. Không mở URL, chạy mẫu hay trích xuất APK. Không ghi tệp vào Vault. Không khẳng định sạch nếu không khớp. Không tự di chuyển hay xóa tệp gốc. Cập nhật chữ ký bằng FreshClam với cấu hình cục bộ trên E trước khi dùng lâu dài.
- Không có hội thoại thực trong gói. Phiếu chấm chỉ chứa mã ca. Hai nhãn độc lập, người thứ ba phân xử khi bất đồng, không suy từ spam. Dự đoán và danh sách vụ loại trừ phải được khóa trước; hash phát hiện thay đổi, không chứng minh thời điểm hoặc tính độc lập nếu điều phối viên thay cả hash.

## Kịch bản bốn phút

1. **0:00–0:50** Mở START_ALL, đặt hai mật khẩu riêng. Chọn Giám khảo. Gửi lần lượt “Anh mới đổi số điện thoại.”, “Anh đang hư mic.”, “Anh cần chuyển gấp 5 triệu.”, “Chuyển vào tài khoản bạn anh nhé.” Đây là minh họa. Chỉ rõ lý do đổi số, né gọi và đổi người nhận. Xóa ngữ cảnh.
2. **0:50–1:40** Trên Android, demo là bản SMS ngoại tuyến. Dùng bản debug để kiểm tra tin thủ công, xem trước lời nhắc người thân và hủy, không gửi tin. Sau đó chọn phân tích qua USB và mật khẩu Judge, chỉ gửi nội dung thử. Không nhầm đăng nhập mẫu trên máy với cấp quyền backend.
3. **1:40–2:35** Quét APK demo của nhóm. Quyền nhạy cảm không phải kết luận mã độc. Xem video không đủ mặt → chưa đủ dữ kiện. Chỉ dùng media có đồng thuận.
4. **2:35–3:20** Xuất PDF ẩn danh, giữ riêng SHA-256 và đối chiếu. Đăng xuất, vào Quản trị, minh họa kho tách biệt bằng sự cố thử riêng. Không nhập OTP, số tài khoản thật hay khóa dịch vụ.
5. **3:20–4:00** Trình bày biểu đồ và giới hạn khác nguồn. Khuyến nghị dừng chuyển tiền, gọi lại số đã lưu. Không tuyên bố đã kiểm chứng Zalo thật, thiết bị thật, hoặc 200 hội thoại.
