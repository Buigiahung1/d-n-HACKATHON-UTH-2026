# AntiScam UTH 2.0 · kiểm chứng tiếp theo (2026-12-16)

## 1. Tín hiệu nào đáng nâng mức cảnh báo?
Khoảng trống trong hệ thống cũ: coi sự hiện diện của URL/OTP như yêu cầu hành động. Giả thuyết H1: phân tách thông báo giao dịch và yêu cầu khẩn làm giảm báo nhầm so với hybrid cũ mà giữ recall ≥98%. Không có nhãn scam riêng hoặc lịch sử thật, nên không thể kiểm định tác dụng của hội thoại nhiều lượt. Không sửa nhãn.

[Chi tiết và toàn bộ 443 lỗi theo cấu hình](sms-study.json): errors = [nhánh, chỉ số bản ghi CSV từ 0 không gồm header, loại, score, mã dấu hiệu]; không phải 443 tin khác nhau. cm theo TN FP FN TP, prrf và CI theo precision, recall, F1, FPR. Dương = REVIEW/HIGH_RISK, không dùng làm quyết định chặn; không có INSUFFICIENT_DATA ở hai policy trên validation. Khi áp dụng ngoài mẫu phải báo coverage riêng. Rule cũ chỉ xét 3 mã OTP_REQUEST, TRANSFER, LINK_UNVERIFIED. Legacy có 295 REVIEW + 1 HIGH, mới 130 REVIEW + 0 HIGH. Không có bằng chứng về precision HIGH.

|Nhánh|Ngưỡng|TN/FP/FN/TP|P|R|F1|FPR|ROC-AUC|AP|
|---|---:|---|---:|---:|---:|---:|---:|---:|
|ML|.30|316/12/1/118|.9077|.9916|.9478|.0366|.99457|.98475|
|Rule|nhị phân|174/154/49/70|.3125|.5882|.4082|.4695|—|—|
|Legacy|nhị phân|151/177/0/119|.4020|1|.5735|.5396|—|—|
|Điều kiện|nhị phân|316/12/1/118|.9077|.9916|.9478|.0366|—|—|
|ML chỉnh ngưỡng|.36|318/10/2/117|.9213|.9832|.9512|.0305|.99457|.98475|
|Weighted|.30|318/10/2/117|.9213|.9832|.9512|.0305|.99457|.98475|
|Stack|.16|317/11/2/117|.9141|.9832|.9474|.0335|.99472|.98495|

AP = diện tích PR kiểu average precision. Không suy AUC xếp hạng từ quyết định nhị phân. Brier ML .02716, weighted .04156, stack .02523 (nhãn hỗn hợp, không phải xác suất scam). P50/P95 ms ML 1.135/2.976, legacy 1.161/2.694, điều kiện 1.641/3.274, không gồm HTTP. Context gọi đường legacy để giữ tín hiệu, có chi phí quét lại.

151/177 FP legacy có LINK_UNVERIFIED (131 chứa http, 1 www, 19 khác; 146 chỉ có mã link), 12 spam, 4 transfer, 1 urgency, 4 warning, 11 không mã; có giao nhau. WARNING không tự kích hoạt nhưng OTP trần và fallback thiếu chữ từng tự REVIEW. FN ML dòng index 330 score .110827 chỉ có link. Weighted mất thêm index 442 (ML .306234); không dùng ngoại lệ theo ID/domain. Chính sách mới vẫn cảnh báo yêu cầu OTP hoặc chuyển tiền khẩn; lời phủ định và biên nhận không tự ghi đè ML. Không diễn giải LOW là URL sạch.

Train: giữ weights sản phẩm, tạo dự đoán OOF 5 StratifiedGroupKFold seed 42 với config đã chọn của v1, fit LR L2 C=1 trên score + 6 cờ; không fit vectorizer trên fold giữ lại. Không phải nested CV vì config v1 đã chọn từ trước. Weighted = 0.8 × score ML + 0.2 × chỉ báo hành vi mạnh, chỉ là score đối chứng; không có HIGH nên chỉ co thang điểm. Grid .01–.99 bước .01, ưu tiên R≥.98 rồi F1, FPR, P, gần .30. Validation lặp lại để phát triển, CI bootstrap cặp 2.000 lần theo 238 nhóm với ngưỡng cố định, không bao gồm bất định do chọn ngưỡng. ΔF1 weighted–ML [-.0102,.0182], stack–ML [-.013,.0111]. H1 phù hợp mô tả trên validation; không hơn ML. Chưa đạt đồng thời 4 mục tiêu. Không đổi baseline. Cần đánh giá ngoài nguồn đã khóa, nhãn scam/spam/benign do hai người gán độc lập, phân nhóm campaign.

## 2. Tín hiệu giọng giả có bền vững không?
[Manifest và số đo](voice-study.json). VoiceSpoof-VN, chỉ dùng cm.train: 48.705 dòng, 257 ID, 34.991 spoof, 13.714 bonafide. 3 ID chiếm 27.356 spoof. SHA-256 archive trong manifest là fingerprint tải lần đầu, không phải chữ ký của tác giả. Chia ID bằng shuffle seed 42 và modulo 6 trước lấy mẫu; giữ riêng holdout và không đọc official eval. Pilot cân bằng 1.200 mỗi lớp train (104 speaker), 300 mỗi lớp dev (39 speaker); bỏ 1 mẫu ValueError. Không trùng ID, tên utterance hoặc hash PCM mono 16kHz tối đa 4s giữa train/dev. Không có mapping source gốc: biến thể VC cùng nguồn hoặc cùng câu nói có thể còn trùng. Không chứng nhận source-disjoint. Chỉ dùng nghiên cứu phi thương mại, không phân phối audio.

LFCC: tiền nhấn .97, frame 25 ms, hop 10 ms, FFT 512, 40 bộ lọc tuyến tính, 20 hệ số DCT; trung bình, độ lệch chuẩn và độ lệch chuẩn sai phân. StandardScaler chỉ fit train, LR C=1, ngưỡng gần EER dev .686921, positive spoof. EER gần đúng từ điểm ROC gần giao nhất, tính lại theo điều kiện; P/R/F1 giữ ngưỡng sạch.

|Dev|EER|AUC|P|R|F1|TN/FP/FN/TP|
|---|---:|---:|---:|---:|---:|---|
|Sạch|.2133|.8731|.7867|.7867|.7867|236/64/64/236|
|≤1 giây|.2600|.8040|.7811|.6900|.7327|242/58/93/207|
|Nhiễu Gaussian 20 dB|.3267|.7654|.8750|.1867|.3077|292/8/244/56|
|μ-law|.2600|.8324|.7386|.7533|.7459|220/80/74/226|

LFCC riêng P50/P95 1.82/2.90 ms. Smoke test một file dev Whisper tiny CPU int8 + LFCC khoảng .97s, không phải benchmark ASR. Chưa đo WER. Không suy diễn spoof = scam, không coi giọng thật là bằng chứng danh tính. Chưa có corpus ghép lời thoại lừa đảo và spoof, nên không tuyên bố multimodal tăng hiệu quả. Nếu thiếu ASR, LFCC hoặc dữ liệu không đủ, không trả LOW. VSASV yêu cầu chia sẻ thông tin tài khoản; ASVspoof hướng tới đăng ký license. Chưa chấp thuận thay người dùng.

## 3. Fine-tune có tốt hơn LFCC?
[Training log](wav-study.json) · [Đánh giá lại](voice-comparison.json). Wav2Vec2 Base LibriSpeech 960h, SHA256 1275F890A623B31B9915295DC01D5049C93DC6DE8813406C16DFAB9B6BD36056. Giữ cố định 11 lớp đầu, cache FP16. Fine-tune lớp cuối và head mean/std pooling, dropout .2, AdamW 1e-5/3e-4, weight decay .01, clip 1, batch 16 tích lũy 4, seed 42, CUDA 12.8 RTX 4050. Tối đa 10 epoch, patience 2; đạt đủ 10, chọn epoch 9 theo dev BCE .5004 (epoch 10 tăng .5166). Đỉnh tensor allocated 974.4 MiB, không phải tổng bộ nhớ driver. Ngưỡng .566618. So sánh pipeline, không cô lập kiến trúc: wav dùng 2s lặp/cắt, LFCC tối đa 4s.

|Wav dev|EER|AUC|P|R|F1|TN/FP/FN/TP|
|---|---:|---:|---:|---:|---:|---|
|Sạch|.2567|.8321|.7433|.7433|.7433|223/77/77/223|
|≤1s|.3000|.7820|.6686|.7867|.7228|183/117/64/236|
|20 dB|.3533|.7497|.6157|.9667|.7523|119/181/10/290|
|μ-law|.2700|.8169|.7059|.8400|.7671|195/105/48/252|

P50/P95 batch 1 sau decode: LFCC 6.17/18.45 ms, Wav 62.55/89.33 ms. Bootstrap cặp 39 speaker, 1.974/2.000 lần có hai lớp: CI95 AUC LFCC [.7863,.9249], Wav [.7076,.9075], Δ Wav–LFCC [-.0909,-.0079]. Chỉ bằng chứng dev vì dùng cùng tập chọn epoch; chưa kết luận độc lập. Nhiễu đẩy hai model theo hướng trái ngược, F1 khi nhiễu không chứng minh Wav tốt hơn vì 181 FP. Dùng LFCC như tín hiệu phụ, không tự khóa giao dịch.

## Nguồn sơ cấp
- Pham, A. H., Vi, Q. D., & Dang, A. (2025). [VoiceSpoof-VN](https://github.com/coronatusvi/ASVspoof2025_VN) [Data set]. GitHub.
- HuSTeP Lab. (n.d.). [VSASV](https://huggingface.co/datasets/hustep-lab/VSASV-Dataset) [Data set]. Hugging Face.
- ASVspoof. (n.d.). [Databases](https://www.asvspoof.org/database).
- Baevski, A., Zhou, Y., Mohamed, A., & Auli, M. (2020). [wav2vec 2.0: A framework for self-supervised learning of speech representations](https://arxiv.org/abs/2006.11477). NeurIPS. [Torchaudio weights, MIT](https://docs.pytorch.org/audio/2.8/generated/torchaudio.pipelines.WAV2VEC2_BASE.html).
- Radford, A., Kim, J. W., Xu, T., Brockman, G., McLeavey, C., & Sutskever, I. (2023). [Robust speech recognition via large-scale weak supervision](https://proceedings.mlr.press/v202/radford23a.html). ICML.
- Zalo. (n.d.). [Webhook](https://docs.zaloplatforms.com/docs/BOT/webhook), [setWebhook](https://docs.zaloplatforms.com/docs/BOT/apis/setWebhook), [sendMessage](https://docs.zaloplatforms.com/docs/BOT/apis/sendMessage).
