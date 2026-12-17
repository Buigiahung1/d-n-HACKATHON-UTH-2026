# V8 · Thẩm định nội bộ, không phải nguồn ngoài mới

**DONE phép đo, FAILED tiêu chí triển khai.** [Khóa trước](selective-lock-v8.json) · [mã đánh giá](selective_v8.py) · [số liệu](selective-v8.json) · [biểu đồ](selective-v8.png) · [kiểm thử](test_selective_v8.py). Giữ API và model mặc định. Không dùng V8 để chọn ngưỡng hay gọi lại là test chưa thấy.

## Dữ liệu và kiểm soát rò rỉ

- Đọc tên phân vùng và ID người nói trước; khóa mã, cache, hai bộ ước lượng, ngưỡng 0,5, biên từ chối 0,1 và điều kiện trước khi chấm audio/nhãn. V6/V7 trước chỉ xuất thống kê, không có trọng số phục vụ để nạp. Tái dựng trong RAM từ cache train có SHA-256 đã xác minh và đối chiếu từng chỉ số sạch VN/LA của lần trước, không ghi đè model. Không dùng corpus thứ ba, không dùng LA dev/eval làm test mới, không mở audio VN cm.eval.
- VoiceSpoof-VN **cm.dev chính thức**, khác 600 clip dev cũ thuộc cm.train. Trong 192 ID/10.437 clip, loại 126 ID thuộc train và 27 ID thuộc dev cũ (có ảnh hưởng phát triển/chọn model). Giữ toàn bộ 935 đoạn/39 ID: 807 thật, 128 giả; 36 ID có thật, 14 ID có giả. Không trùng ID với pilot (cả Wav2Vec), robust cache hoặc 38 ID probe V7. Hai nhóm 38 người **khác nhau**. Nhóm 38 ID dự phòng đã có tên trong protocol cm.train nhưng không dùng fit/validation chứa 934 clip. Một ID không có tên trong cm.train có đúng một đoạn thật, V6 và V7 đều báo nhầm; không thể tính AUC riêng.
- Kiểm tra ID clip, SHA-256 PCM mono 16 kHz tối đa 4 giây đầu với manifest cũ, cache VN và 1.200 LA dev; đối chiếu LFCC sạch với cả hai miền trong cache V7; 0 trùng trong phạm vi đó, 0 lỗi giải mã. Không thể loại trừ cùng người khác ID, nguồn câu gốc, bản biến đổi hoặc dữ liệu lịch sử thiếu manifest PCM từng clip. Không có căn cứ coi các ID này là người chưa từng gặp trong mọi hệ thống. Hai miền VN/LA đều đã dùng để huấn luyện.

## Đối chứng cùng clip, cùng ngưỡng

| Điều kiện | AUC V6 → V7 | CI95 Δ AUC | EER V7 | Recall V7 | FPR V7 | F1 V7 |
|---|---:|---:|---:|---:|---:|---:|
| Sạch | .9441 → .9621 | [.0079, .0464] | .1172 | .9453 | .1822 | .6111 |
| Nhiễu trắng 20 dB | .7709 → .8157 | [.0003, .0685] | .2734 | .8359 | .3358 | .4229 |
| μ-law | .8430 → .8758 | [.0015, .0474] | .2109 | .8906 | .3160 | .4588 |
| ≤1 giây | .8832 → .8989 | [−.0046, .0288] | .1983 | .8281 | .2131 | .5222 |

Bootstrap 2.000 lần theo ID, ghép cặp, khoảng riêng từng phép đo, không điều chỉnh đa so sánh. Trên riêng 38 ID dự phòng, CI 20 dB [−.0012, .0698] chứa 0; không khẳng định cải thiện chắc chắn. AUC không đo tỷ lệ báo nhầm tại ngưỡng phục vụ. Precision V7 sạch chỉ .4515, khi nhiễu .2831.

## Khi nào nên từ chối?

Ở 20 dB, V7 trên 935 đoạn:

| Chính sách | Giữ lại | Lỗi trong số giữ | Phát hiện / toàn bộ 128 giả |
|---|---:|---:|---:|
| Không lọc | 100% | 31,23% | 83,59% |
| Cờ chất lượng hiện tại | 89,95% | 32,34% | 71,88% |
| Biên điểm | 66,52% | 24,44% | 60,94% |
| Cả hai | 58,72% | 25,50% | 50,00% |

Chất lượng hiện tại không nhận biết tốt nhiễu trắng: cùng 87 cờ ngắn và 11 cờ dải động thấp như ở điều kiện sạch. Đoạn ≤1 giây bị từ chối toàn bộ khi lọc chất lượng, nên rủi ro có điều kiện không xác định, không phải 0%. Điểm càng xa 0,5 không mặc nhiên đáng tin. Brier sạch .1152 → .1025, ECE10 .1686 → .1686; ở 20 dB Brier .2103 → .1967, ECE10 .3129 → .2990. Không hiệu chỉnh lại trên cm.dev; không trình bày điểm như xác suất lừa đảo. Chính sách lọc thử nghiệm chưa tích hợp vào giao diện.

**Tiếp theo:** nguồn mới có quyền sử dụng, metadata tách nguồn/người nói và kiểm soát codec; chỉ học hiệu chỉnh hoặc ngưỡng từ train tách riêng. [Kiểm thử](test_selective_v8.py) chạy bằng `.venv/Scripts/python.exe -B -m unittest research.test_selective_v8`; [vẽ lại](figure_selective_v8.py) chỉ đọc JSON, từ chối ghi đè PNG. Không chạy lại phép đo đã khóa.
