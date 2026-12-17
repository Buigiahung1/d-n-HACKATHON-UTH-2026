## 2026-12-16 | E: bản làm việc chính — chưa đủ điều kiện xóa C

- COPY VERIFIED trước khi sửa launcher: 59.823 file / 16.464.079.226 byte, 7.235 thư mục; SHA-256 hai phía khớp toàn bộ. Giữ nguyên C. Chỉ dùng E cho cache, dữ liệu, log và checkpoint mới. Bằng chứng: E:/AntiScamUTH-migration/verification.json, sha256.jsonl, post-migration.json, relocated-launchers.json.
- E: hai SQLite quick_check OK; pip check OK; API 18/18 và model 6/6. Inference thật: SMS HIGH_RISK, audio VN REVIEW, có điểm LFCC và Matched; Whisper local, CUDA. Go 28/29 package có test đạt; TestWebhookMediaPathP95Under100ms báo 127,1602 ms / 20 request, yêu cầu <100 ms; chạy riêng trượt 3/3. Xem go-final.log và webhook-latency.log. Android chưa build (SDK), Zalo live chưa có token.
- ASVspoof 2019 LA đã tiếp tục từ byte 762314752 trên E, đủ 7640952520 byte, MD5 khớp Zenodo 30c98f11d8b2bc21f2c257bfd78bb5c5. SHA-256 208a7e4e3913f8c75ae1afd19bf32a5b29ae68435e9e30e23e5e98b6a155e4ec. Không tải lại. External LA dev 1200 mẫu / 20 speaker: AUC clean LFCC 0,3595, Matched 0,3418. Nhãn và phương pháp khớp protocol; không đảo điểm, không tune, không thay baseline. Xem EXTERNAL-ASV.md và ROBUSTNESS.md trong research.
- Tiếp theo: profile đường ghi webhook, giữ độ bền SQLite và ngưỡng kiểm thử, chạy lại Go; nghiên cứu lệch miền bằng train/dev VN, không dùng LA dev chọn model. Chưa train mới sau yêu cầu migration. Các ghi chú tạm dừng phía dưới là lịch sử.

**Ưu tiên mới**: [checkpoint migration ổ E](MIGRATION-CHECKPOINT.md). Tạm dừng ASV và train; không xóa bản C.

1 · SMS: api/server.py, evaluate_v2.py, study.py, test_context.py. 7/7 pass; research/sms-study.json ghi lỗi theo chỉ số, không lưu nội dung. ML/điều kiện 12 FP 1 FN. Weighted 10 FP 2 FN; ΔF1 CI95 [-.0102,.0182]. Giữ baseline. Tiếp: audio.

2 · Audio: voice, train_voice, train_wav, evaluate_voice, test_voice. LFCC 236/64/64/236 tái hiện; Wav 223/77/77/223. Chưa có source lineage hoặc external. Tiếp: bot.

3 · Bot: zalo_v2, test_channels. Contract nội bộ qua; thiếu token, CDN chính thức đã xác minh, endpoint HTTPS. Tiếp: SOC.

4 · SOC: secure, vault, media, soc.html, test_secure. Trình duyệt local SMS → HIGH_RISK → RESOLVED. Android UthApp/QrReader và ZXing: chưa build, Gradle báo thiếu SDK. Tiếp: xác minh thiết bị.

5 · Nghiên cứu: PHASES, OPERATIONS, JSON, requirements. 16/16 unittest trong 17.331s, pip check qua. Không dùng test cuối. Chưa có external validation hay nhãn multimodal.
