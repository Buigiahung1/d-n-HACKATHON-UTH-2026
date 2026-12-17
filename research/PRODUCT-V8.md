# AntiScam UTH 3.0 · Kết quả kiểm chứng V8

**Quyết định:** giữ model hiện hành. Cảnh báo để người dùng dừng và xác minh qua kênh độc lập, không gán danh tính, không biến spam thành kết luận lừa đảo. Không dùng các phép đo dưới đây để chọn lại ngưỡng. Các slide/poster mang tên V7 là tư liệu cũ.

## 1 · Audio: cải thiện trong miền, chưa chuyển miền

[Phép thử ghép cặp](SELECTIVE-V8.md) trên **935 đoạn / 39 ID** VoiceSpoof-VN cm.dev, không dùng để fit hoặc chọn model. Cùng clip và quy tắc loại, ngưỡng 0,5; tái dựng đúng hai ước lượng từ cache huấn luyện vì trước đó không lưu model phục vụ V6/V7. Tăng AUC sạch **94,41% → 96,21%** (CI 95% chênh lệch +0,79 đến +4,64 điểm phần trăm). V7 vẫn báo nhầm **18,22%** âm thật, lên **33,58%** ở 20 dB. Đây không phải tập khác nguồn.

![Độ bao phủ và lỗi trên phần được giữ](selective-v8.png)

**Không khẳng định cổng chất lượng luôn giảm lỗi.** 20 dB: không lọc sai 31,23%; lọc chất lượng giữ 89,95% nhưng sai 32,34%. Kết hợp với biên 0,1 chỉ giữ 58,72%, sai 25,50% và chỉ bắt được 50% toàn bộ mẫu giả. Brier/ECE10 V7 sạch 0,1025/0,1686; nhiễu 0,1967/0,2990. Không có quyết định trên đoạn ≤1 giây khi lọc chất lượng. Lỗi trên tập rỗng không phải 0. Độ tin cậy âm học không phải xác suất lừa đảo.

## 2 · Kiểm tra khác nguồn: cả âm thanh và hình ảnh đều chưa đạt

Nguồn nhãn: [trang ví dụ SWAN-DF của nhóm tác giả](https://swan-df.github.io/), Korshunov, Chen, Garner & Marcel, IJCB 2023. [Khóa giao thức](swan-lock-v8.json) · [mã](swan_eval.py) · [thống kê](swan-v8.json). 18 video minh họa gồm 6 gốc và 12 hoán đổi của **ba cặp** do tác giả chọn. Không phải 18 người độc lập hay corpus đầy đủ. Không kèm bản ghi, mặt, danh tính hoặc URL từng mẫu. Không loại trừ trùng với dữ liệu tiền huấn luyện ONNX không công khai.

- **Âm thanh:** loại 9 lần lặp theo PCM đầu vào tối đa 4 giây. Còn 6 thật và 3 giả FreeVC. V6 → V7: AUC 0,1111 → 0,3333; EER 0,8333 → 0,6667; precision 0,25 → 0,3333; recall 0,6667 → 1; F1 0,3636 → 0,50. FNR 0,3333 → 0 và **FPR cùng 1**. V7 đánh dấu cả 9; không lấy recall 100% làm bằng chứng hiệu quả. Không gộp với AUC 41,91% từ thí nghiệm khác. Không suy ra CI quần thể từ ba cặp chọn sẵn.
- **Video ONNX:** 6/6 video thật bị loại vì chất lượng, 2/12 giả bất đồng giữa khung. Có 10/18 kết quả thống nhất (55,56%); 2/10 vượt ngưỡng, bỏ sót 8/10, F1 có điều kiện 0,3333. Tính cả từ chối chỉ phát hiện 2/12 giả. Không có mẫu âm tính được chấm nên **AUC và FPR không xác định**. Điểm thấp không chứng minh video thật. Giải mã + phân tích local P50/P95: 926/1.891 ms (dấu chấm tách hàng nghìn).
- **Việc cần làm:** khóa trước nguồn có quyền sử dụng, chia theo người nói, cặp, cách giả và codec; báo độ bao phủ theo lớp. Dùng tập phát triển riêng để hiệu chỉnh, không hạ cổng hay đảo nhãn dựa vào các mẫu này.

## 3 · Can thiệp trước khi giao dịch

[Phép thử theo lượt](social-v8.json) dùng [kịch bản kỹ thuật](social_probe_v8.py), không thay hội thoại thật. Trên sáu chuỗi nguy cơ, số ca tích lũy lên HIGH_RISK qua lượt 1/2/3/4 là **0/2/6/6** khi giữ ngữ cảnh, so với **0/1/1/1** từng tin riêng. Tới lượt yêu cầu hành động là 6/6 so với 1/6. Không có đối chứng lên HIGH_RISK, nhưng **6/6** từng lên REVIEW: còn nguy cơ mệt mỏi vì cảnh báo. Không suy diễn hiệu quả can thiệp trên sinh viên.

Đồ thị NetworkX chỉ đếm cặp dấu hiệu đã cho phép trong tối đa 100 bản ghi SQLite đã kiểm toàn vẹn, tách từng vai trò, tối thiểu hai bản ghi, hiển thị tối đa 12 liên kết. Nhiều bản ghi có thể cùng hội thoại. Đây không phải số vụ độc lập, danh sách đối tượng hay lý do tự nâng mức rủi ro.

[Khảo sát](survey.md) và bộ chấm mù vận hành độc lập. Chưa có dữ liệu người thật để tính tác động, Cohen’s κ hoặc độ chính xác thực địa. Không đưa dữ liệu thử phần mềm vào nghiên cứu.
