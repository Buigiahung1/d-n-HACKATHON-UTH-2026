# Kiểm định chéo corpus · ASVspoof 2019 LA

**Không đạt khả năng khái quát hóa.** AUC sạch của cả hai pipeline thấp hơn 0,5 trên đối chứng độc lập này. Không đảo điểm, đổi nhãn, chọn lại ngưỡng hoặc huấn luyện theo kết quả này. Không dùng điểm giọng để xác minh danh tính. Đây không phải benchmark external tiếng Việt hoặc test cuối của VoiceSpoof-VN.

Nguồn: Todisco, M., et al. (2019). [ASVspoof 2019: The 3rd Automatic Speaker Verification Spoofing and Countermeasures Challenge database](https://doi.org/10.5281/zenodo.6906306) [Data set]. Zenodo. ODC-By 1.0; giữ LICENSE_text.txt tại audio-cache/asv-license.txt. Tệp LA.zip được lưu thành audio-cache/ASV2019-LA.zip, 7.640.952.520 byte, MD5 do Zenodo cung cấp 30c98f11d8b2bc21f2c257bfd78bb5c5, SHA-256 cục bộ 208a7e4e3913f8c75ae1afd19bf32a5b29ae68435e9e30e23e5e98b6a155e4ec.

[Khóa trước khi đo](external-lock.json) · [Kết quả và manifest](external-asv.json) · [Mã đánh giá](../api/external.py). Chỉ dùng cm.dev; shuffle seed 42, tối đa 40 mẫu mỗi speaker × nhãn. Trong 24.844 dòng protocol có 2.548 thật và 22.296 giả. Mẫu đánh giá 1.200 đoạn (800 thật, 400 giả), 20 speaker, chỉ 10 có spoof. Tỷ lệ này không phản ánh tần suất thực tế. Tất cả 1.200 ID, speaker, attack và nhãn khớp protocol, 0 PCM trùng trong mẫu hoặc với manifest train/dev VN theo SHA-256 của tối đa 4 giây đầu sau giải mã mono 16 kHz. Không trùng chuỗi ID speaker, nhưng khác hệ mã không chứng minh khác người. Không có mapping nguồn để loại mọi biến thể. A04 có 79 mẫu, là mã không thấy ở VN; không khẳng định thuật toán mới chỉ từ ID.

| Model | Điều kiện | AUC [CI95] | EER | P | R | F1 | FPR | FNR | TN/FP/FN/TP |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
|LFCC|Sạch|.3595 [.2824,.4282]|.5875|.2632|.3625|.3049|.5075|.6375|394/406/255/145|
|LFCC|20 dB|.4960 [.4217,.5634]|.4925|1.0000|.0075|.0149|0|.9925|800/0/397/3|
|LFCC|μ-law|.3733 [.2994,.4375]|.5850|.2727|.4950|.3517|.6600|.5050|272/528/202/198|
|LFCC|≤1s|.3718 [.3151,.4159]|.6044|.2533|.5825|.3530|.8588|.4175|113/687/167/233|
|Matched|Sạch|.3418 [.2995,.3873]|.6175|.2330|.5300|.3237|.8725|.4700|102/698/188/212|
|Matched|20 dB|.3110 [.2714,.3505]|.6300|.2419|.5200|.3302|.8150|.4800|148/652/192/208|
|Matched|μ-law|.3605 [.3024,.4216]|.6100|.2579|.5700|.3551|.8200|.4300|144/656/172/228|
|Matched|≤1s|.5083 [.4546,.5589]|.4819|.2873|.6925|.4062|.8588|.3075|113/687/123/277|

Score cao = spoof. Ngưỡng .686921 (LFCC), .562587 (Matched). EER là thống kê ROC, không dùng để dịch ngưỡng vận hành. CI percentile 1.000 bootstrap speaker seed 42, thứ tự mảng trong JSON là AUC/EER/P/R/F1/FPR/FNR. Latency P50/P95 sau decode: LFCC 8,54/12,76 ms; tổng LFCC và thêm cây 8,87/13,16 ms (không phải thời gian riêng cây, không gồm Whisper). Precision 1,0 khi nhiễu chỉ do ba dự đoán dương, không phải bằng chứng chất lượng.

Giả thuyết cần kiểm tra bằng train/dev nguồn khác: lệch codec, ngôn ngữ, kênh thu, chênh lệch phân bố speaker giữa lớp. Cần kiểm thử tập speaker có đủ hai nhãn bằng protocol định trước, giữ nguyên báo cáo này. Không dùng corpus này làm tập chọn mô hình trong lần so sánh tiếp.