# AntiScam UTH · đánh giá sau migration

**Câu hỏi.** Hiệu năng chống nhiễu tăng do nhiều audio hơn, thay đổi phân phối train hay thay classifier? Có giữ được khi đổi corpus? Không suy từ thử nghiệm giọng giả sang phát hiện ý định lừa đảo.

## Thiết kế
Giữ 600 mẫu dev cũ (39 speaker, chỉ 4 speaker có spoof) và giữ nguyên holdout, không truy cập eval. Chỉ lấy thêm cm.train từ VoiceSpoof-VN theo ID đã chia; round-robin speaker × mã tấn công, giữ 2.400 mẫu pilot, 20.000 bản ghi cuối gồm 9.122 thật và 10.878 giả. Loại trùng SHA-256 PCM mono 16 kHz 4 giây đầu và kiểm tra cách ly ID, speaker, PCM. Không có lineage để loại trừ mọi biến thể cùng nguồn. Nhãn 1 là spoof. Dùng lại cache trong audio-cache, không train lại để chuyển ổ.

LFCC vẫn dùng 4 giây đầu, không pad; chuẩn hóa đặc trưng trên train. Ghép bản gốc với một biến đổi được chọn bằng hash utterance không dùng nhãn: nhiễu trắng 10/20/30 dB, đáp ứng phòng mô phỏng, μ-law, resampling, gain, roll hoặc clipping. Không phải tiếng ồn môi trường thu thật. Trọng số nghịch căn số mẫu mỗi speaker × lớp, cân lại theo lớp. Mốc boost thay LR bằng HistGradientBoostingClassifier (120 vòng, tối đa 15 lá, L2=1). Matched thêm một view nhiễu 15–25 dB cho mỗi mẫu train, giữ tổng trọng số. Chỉ dùng dev sạch để chọn ngưỡng gần EER cho mỗi ứng viên. Các phép biến đổi trên dev chỉ là phép đo độ bền. SNR probe mới được tạo theo ID, khác chuỗi RNG cũ: baseline 22% chứ không phải 18,67%; không trộn hai chuỗi.

|Phương án|N train|AUC sạch|EER sạch|F1 sạch|Recall 20 dB|
|---|---:|---:|---:|---:|---:|
|LFCC gốc|2400|.8731|.2133|.7867|.2200|
|+ augment|2400|.8509|.2433|.7567|.2833|
|+ trọng số|2400|.8669|.2133|.7867|.5100|
|LR 5k|5000|.8728|.2200|.7800|.5367|
|LR 10k|10000|.8712|.2267|.7733|.5400|
|LR 20k|20000|.8679|.2300|.7700|.5100|
|Boost|20000|.9515|.1267|.8733|.6667|
|Matched|20000|.9489|.1333|.8667|.6867|

[Biểu đồ](robustness.png) · [So sánh](robust-results.json) · [Matched](matched-results.json) · [Wav2Vec2](wav-robust.json).

Tăng số mẫu LR chưa cải thiện nhất quán. Boost sạch TN/FP/FN/TP = 262/38/38/262; ở 20 dB 232/68/100/200. CI95 AUC sạch [.9193,.9737], ΔAUC vs baseline [.0455,.1397], CI recall 20 dB [.2500,.7117]. Bootstrap 1.000 lần theo speaker, 986 lần có đủ hai lớp; cùng dev đã dùng chọn ngưỡng, nên đây chỉ là bằng chứng thăm dò. Thứ tự CI: AUC, EER, P, R, F1, FPR, FNR. Matched dùng cùng nhiễu lịch sử đạt 215/300 so với 56/300 baseline, nhưng FP tăng 8 → 79. Không đạt đủ các mục tiêu, không tự chuyển sang kết luận an toàn.

Wav2Vec2: giữ cùng 2.400 ID và backbone, view augmentation xác suất 0.5 cộng cosine schedule, mixed precision, tích lũy 4, patience 2. 48,58s, 1.411 MiB tensor đỉnh. AUC sạch .7751, EER .3067, recall 20 dB .4567; không tốt hơn bản trước. Hai thay đổi đi cùng nên không quy kết tác dụng riêng. Giữ đoạn 2s lặp/cắt để so sánh với cache cũ, không phải dynamic padding. Khác biệt pretraining tiếng Anh, độ dài quan sát, số speaker và phương pháp giả giọng là giả thuyết, chưa xác định quan hệ nhân quả. Chưa chạy AASIST. Nghiên cứu không xem model mới là chứng cứ xác minh người gọi. Hai điểm LFCC hiển thị riêng, bất đồng hoặc chất lượng kém làm giảm độ tin cậy, không cộng xác suất.

## SMS và chế độ dự thi
[Paired](sms-paired.json): ML và context trùng 447/447, không có cặp bất đồng để chạy McNemar. Weighted và ML chỉnh ngưỡng cũng trùng nhau; so với ML gốc đổi 3 dòng, đúng thêm 2 sai thêm 1, McNemar exact p=1 (giả định độc lập từng dòng không chắc đúng). Bootstrap 2.000 theo group: Δ tỷ lệ lỗi [-.01044,.00513]. Đặt chi phí FP=1, FN=1/5/20: ML gốc 13/17/32, weighted 12/20/50. Giữ ML gốc. Brier và reliability trong JSON; chỉ nhãn hỗn hợp.

Backend Go đọc cấu hình, miễn ADMIN và ID USER trong COMPETITION_JUDGE_IDS khi bật; không nâng role, không thay số dư để giả lập. Gateway AI trả phí bị chặn. Dịch vụ local dùng UTH_OWNER và UTH_JUDGE riêng; judge chỉ phân tích và xem timeline riêng, không được retain, resolve, đọc evidence. UTH_VIEWER không có quyền phân tích. Khi tắt mode, token judge local bị từ chối; USER trên Go tiếp tục cơ chế số dư cũ. Khởi động lại sau thay đổi môi trường. Token Zalo chỉ cấp qua biến môi trường; chạy .venv/Scripts/python.exe -m api.zalo_probe để gọi getMe, không gửi token vào chat. Zalo live và Android chưa xác minh. Android thiếu SDK: chạy research/android-sdk.ps1 và tự xem xét giấy phép chính thức; debug USB dùng adb reverse tcp:8091 tcp:8091. Không cấp tài khoản admin cho giám khảo.

## Đối chứng độc lập đã khóa
[Lock](external-lock.json) · [ASVspoof 2019, Zenodo](https://doi.org/10.5281/zenodo.6906306), ODC-By. LA cm.dev được dùng như đối chứng ngoài nguồn cho model chỉ fit VoiceSpoof-VN, không phải test cuối tiếng Việt. Chỉ giải nén từng bản ghi trong RAM. Kiểm tra hash PCM và ID, không suy ra cùng/khác danh tính chỉ từ mã corpus. Mã attack trùng hay khác không chứng minh cùng hay khác thuật toán. VSASV và SEA-Spoof yêu cầu quyền, chưa dùng. Không điều chỉnh theo kết quả external. Chạy api.external chỉ sau khi xác minh archive, không ghi đè báo cáo trước. [Nguồn gốc và hạn chế pilot](PHASES.md).