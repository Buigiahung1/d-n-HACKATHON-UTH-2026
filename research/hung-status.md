## 17/12 · V8 · DONE phép đo, FAILED chuyển miền
[So sánh ghép cặp](SELECTIVE-V8.md) trên 935 clip/39 ID VN chưa dùng: AUC sạch 0,9441 → 0,9621. [Pilot ngoài miền](PRODUCT-V8.md) cho thấy 6/6 âm thật đều báo nhầm. Không đổi model hoặc tinh chỉnh trên hai tập này. [Cổng chất lượng](../api/test_uncertainty.py) từ chối khi thiếu thành phần hoặc điểm không hợp lệ; không hạ mức cảnh báo của nội dung.

## 17/12 · V7 · DONE kiểm định nội bộ, BLOCKED xác nhận ngoài
[Phương pháp, bảng kết quả](PRODUCT-V7.md) · [CI](uncertainty-v7.json) · [drift](shift-v7.json). LA 20 dB AUC 0,5641 → 0,7073; recall 0,3300. Không chuyển sang phục vụ. [Test dấu hiệu đa kênh](../api/test_multimodal.py): xử lý tín hiệu QR/ASR và yêu cầu sau đó, không lưu văn bản trong ngữ cảnh. Chạy lại chỉ khi đổi logic hoặc có nguồn khác hợp lệ.

# Hưng · 16/12/2026

## V6 · 17/12 · Robustness có đối chứng

DONE [mã](noise_experts_v6.py) · [kết quả](noise-experts-v6.json) · [biểu đồ](domain-evidence-v6.png). Kiểm SHA giao thức và đối chiếu manifest của V4, giữ hai chuyên gia và bộ định tuyến như V5. Thêm một biến đổi nhiễu trắng cố định theo hash ở 12/16/18/22/24/28 dB cho từng clip train. Không dùng LA dev/eval. CI95 bootstrap theo người nói cho AUC V6, không phải CI cho chênh lệch. Chỉ có 5 speaker LA giữ lại. Đây là phát triển trên hai miền đã biết, không chứng minh khả năng sang nguồn thứ ba.

| Holdout A05/A06 | AUC V5 → V6 | CI95 V6 | Recall | FPR |
|---|---:|---:|---:|---:|
| VN sạch | .9890 → .9887 | .9636–.9950 | .9783 | .052 |
| VN 20 dB | .7664 → .8368 | .7983–.8912 | .7609 | .260 |
| LA sạch | .9485 → .9442 | .9193–.9714 | .574 | .020 |
| LA 20 dB | .5484 → .5641 | .4345–.6674 | .196 | .200 |

FAILED tiêu chí triển khai. μ-law LA AUC .7779 → .7561, resample VN .9036 → .8741. Không chọn theo điểm giữ lại. Không áp dụng calibration vào app: [5 fold](calibration-v4.json) có 3 fold thiếu mẫu giả; [4 fold có đủ hai lớp](calibration-balanced-v4.json) cải thiện ECE sạch nhưng không cải thiện Brier, điểm khi nhiễu vẫn kém. Kết quả cần dữ liệu ngoài chưa từng dùng và thêm người nói có đủ nhãn.

## V5 · Định tuyến hai chuyên gia theo âm học

DONE đối chứng [mã](experts_v5.py) · [kết quả](experts-v5.json). Bộ phân loại nguồn nhận LFCC chứ không nhận tên tập khi dự đoán; lấy trung bình xác suất spoof của hai chuyên gia theo xác suất nguồn. Kiểm tra lại SHA, manifest train/probe và từng AUC chuyên gia V4 trước khi ghi. Không thay mặc định. Cùng holdout phát triển V4; không xem đây là test độc lập.

| A05/A06 giữ lại | AUC Mix → định tuyến | EER | Recall | FPR | F1 | Lỗi chọn nguồn |
|---|---:|---:|---:|---:|---:|---:|
| VN sạch | .9859 → .9890 | .044 | .9565 | .054 | .8502 | .0084 |
| LA sạch | .7720 → .9485 | .128 | .540 | .012 | .6959 | .007 |
| VN 20 dB | .5437 → .7664 | .312 | .7065 | .342 | .3963 | .0338 |
| LA 20 dB | .5608 → .5484 | .454 | .184 | .182 | .2694 | .087 |
| VN μ-law | .7630 → .9377 | .1304 | .913 | .162 | .6537 | .0152 |
| LA μ-law | .6844 → .7779 | .294 | .168 | .026 | .2814 | .025 |

IN_PROGRESS tổng quát hóa. Phân biệt nguồn sạch dễ hơn nhận diện giả mạo, có thể khai thác đặc trưng thu âm. Δ AUC LA sạch so với chuyên gia LA đơn lẻ chỉ +.0126 (CI95 [−.0042, .0358], 5 speaker), chưa chứng minh hơn chuyên gia. Trường JSON routed_minus_local chứa CI định tuyến trừ chuyên gia, không phải trừ Mix. Nhiễu 20 dB LA vẫn gần ngẫu nhiên. Không dùng mô hình này xác minh danh tính; chưa đủ điều kiện triển khai. Bước kế tiếp: nguồn thứ ba chưa tham gia huấn luyện, đánh giá chất lượng và từ chối theo miền chưa biết.

## V4 · Tách đồng thời người nói và mã tấn công trong train

DONE phép đo [mã](domains_v4.py) · [kết quả](domains-v4.json) · [kiểm thử](test_domains_v4.py) 2/2. FAILED phương án trộn trực tiếp. Chỉ đọc train: seed 20261216, giữ lại 43/171 người VN (38 có mặt sau lấy mẫu), 5/20 LA; loại A05, A06 khỏi mọi lần fit. Không có PCM trùng theo SHA-256 4 giây đầu, không trùng speaker trong từng miền. Mã giống nhau không chứng minh cùng thuật toán; khác hệ mã speaker không chứng minh khác người. Đối chứng HistBoost cùng cấu hình cố định, ngưỡng 0,5, sạch + một biến đổi trên mỗi đoạn train, cân khối lượng theo nguồn × nhãn. Train 14.408 VN + 2.760 LA; probe 1.000 VN + 1.500 LA. Mỗi cột AUC dưới đây chỉ xét hai mã giữ lại so với toàn bộ thật cùng nguồn (VN: 92/500, LA: 500/500). Không phải đánh giá ngoài trên corpus mới.

| Nguồn / biến đổi | VN-only | LA-only | Mix | CI95 Δ Mix − chuyên gia cùng nguồn |
|---|---:|---:|---:|---:|
| VN sạch | .9955 | .0900 | .9859 | [−.0533, −.0043] |
| VN 20 dB | .8210 | .2821 | .5437 | [−.3227, −.0464] |
| VN μ-law | .9523 | .1608 | .7630 | [−.2314, −.1138] |
| VN 8 kHz → 16 kHz | .9480 | .1938 | .7157 | [−.2621, −.0952] |
| LA sạch | .4123 | .9359 | .7720 | [−.2903, −.0531] |
| LA 20 dB | .5836 | .5122 | .5608 | [−.0097, .1121] |
| LA μ-law | .5256 | .7858 | .6844 | [−.2546, −.0024] |
| LA 8 kHz → 16 kHz | .5557 | .5809 | .5510 | [−.1570, .0872] |

Bootstrap ghép cặp theo người 2.000 lần, bỏ lượt thiếu lớp; 5 người LA chưa đủ cho CI ổn định. Khi tấn công đã thấy, AUC Mix sạch LA .9973 nhưng mã giữ lại chỉ .7720; trên VN 20 dB FPR Mix 64%. Không dùng Mix thay API. Các đoạn này có thể từng tham gia nghiên cứu train khác, không phải test kín. Không đọc lại LA eval hoặc điều chỉnh theo eval.

- DONE [đối chứng augmentation](clean-ablation-v3.json) trên VN dev, [mã](clean_ablation_v3.py) kiểm lại hash train. Hist sạch → thêm biến đổi: AUC sạch 0,9515 → 0,9374; 20 dB 0,7497 → 0,8053; μ-law 0,8581 → 0,8666; ngắn 0,9091 → 0,8998. Cải thiện nhiễu nhưng giảm trên sạch và ngắn. Không cập nhật model mặc định.

- DONE — [đa cửa sổ](window_v3.py): kiểm tra độ dài 64000, 64001, 96000 đạt; khóa hash/ngưỡng LFCC cũ, đối chiếu PCM và tách train. [600 VN dev](window-v3.json), 874 cửa sổ: trung bình xác suất đầu/giữa/cuối thay vì 4s đầu tăng AUC 0,8731 → 0,8742, lỗi 128 → 126. Chỉ 137 đoạn >4s, AUC 0,7492 → 0,7577. Lợi ích nhỏ, chưa đổi API.
- DONE — [thí nghiệm boosting](hist_cv_v3.py) trên cache train VN (20.042, 171 speaker), không xuất model. Tiêu chí: AUC hơn [LR đã lưu](lfcc-speaker-cv-2026-12-16.json) ở từng fold sạch và biến đổi. [Đạt cả 4 fold](hist-cv-v3.json), cùng seed, phân tầng speaker, đã so khớp số mẫu và số spoof từng fold. Trung bình fold sạch 0,9275 → 0,9788; biến đổi 0,8668 → 0,9212. Không phải recall 20 dB hay bằng chứng xuyên nguồn. Không so trực tiếp với Boost VN dev.
- IN_PROGRESS — cần đối chứng nguồn độc lập trước triển khai. Không đọc LA dev/eval, không chọn ngưỡng, không thay baseline. Chạy từ root: `.venv/Scripts/python.exe -B research/hist_cv_v3.py research/hist-cv-repeat.json` (đầu ra phải mới). Script đa cửa sổ mặc định từ chối ghi đè.

## Vòng tiếp theo – so sánh ghép cặp, không thay bản phục vụ

DONE phép đo; FAILED mục tiêu tổng quát hóa. [Giao thức đã khóa](paired-lock-v3.json) trước khi chấm: [mã](paired_v3.py), SHA model trong RAM, đặc trưng train và tiền xử lý, ngưỡng 0,5 cố định cả hai. Cùng 20.042 VN train sạch + một biến đổi mỗi clip. Đây là LR đối chứng huấn luyện cùng giao thức, không phải LFCC v1. Không trùng speaker train/dev VN; loại PCM trùng theo hash 4 giây đầu và kiểm tra speaker LA eval không trùng 1.200 LA dev cũ. Không có mapping danh tính xuyên corpus, không loại được mọi biến thể. Không đọc VN eval.

| Tập / mô hình | AUC | EER | Precision | Recall | F1 | FPR | FNR |
|---|---:|---:|---:|---:|---:|---:|---:|
| VN dev LR | .8405 | .2667 | .7080 | .9133 | .7977 | .3767 | .0867 |
| VN dev Hist | .9374 | .1500 | .7602 | .9300 | .8366 | .2933 | .0700 |
| LA eval LR | .2636 | .6750 | .2656 | .3938 | .3172 | .7799 | .6063 |
| LA eval Hist | .4191 | .5406 | .3316 | .5948 | .4258 | .8590 | .4052 |

- [VN dev](paired-vn-v3.json), 600 clip/39 speaker. Bootstrap theo speaker ghép cặp 1.000 lần, bỏ lượt chỉ một lớp, Δ AUC Hist−LR CI95 [0,0524; 0,1789] (986 hợp lệ). Hist 20 dB recall 87,67% nhưng FPR 44%; μ-law AUC 0,867. Không so recall khác ngưỡng như bằng chứng cải tiến. P50/95/99 ms riêng classifier 200 lượt CPU một luồng: LR 0,073/0,087/0,172; Hist 0,250/0,273/0,349.
- [LA cm.eval](paired-la-v3.json) zero-shot 2.300 clip/67 speaker, 960 spoof, seed 42 tối đa 20 mỗi speaker × nhãn; không phải toàn bộ benchmark. 1.000 lượt hợp lệ, Δ AUC CI95 [0,1259; 0,1856], Hist CI95 [0,3866; 0,4522] dưới ngẫu nhiên. AUC Hist từng nhóm so với toàn bộ thật: A09 0,0064 đến A18 0,8565, 13 nhóm; nhạy với thành phần attack/speaker. Đã kiểm tra tổng spoof theo nhóm và hash script. EER chỉ mô tả; không đảo điểm, không triển khai, không dùng tập này để chọn mô hình/ngưỡng hoặc gọi lại là chưa thấy.
