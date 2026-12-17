# ANTISCAM UTH 3.0 – AUTONOMOUS FULL PROJECT UPGRADE

Workspace: E:\AntiScamUTH

Bạn chịu trách nhiệm trực tiếp thực hiện toàn bộ
công việc kỹ thuật của 4 thành viên Hưng, Tân,
Hào và Kim trong dự án AntiScam UTH 3.0.

Mục tiêu cạnh tranh giải Nhất IT Got Talent,
Bảng A – Nhóm 1: An ninh mạng, An toàn thông tin.

Hiện tại dự án tự đánh giá 72/100.
Mục tiêu nâng chất lượng lên 90–100/100 bằng
sản phẩm thực tế và minh chứng khoa học.

Nếu môi trường hỗ trợ subagents, hãy phân công
4 agent làm việc song song theo module độc lập.
Nếu không hỗ trợ, tự thực hiện lần lượt cả 4 nhiệm vụ.

Bạn là người điều phối, kiểm soát xung đột file,
API contract và chịu trách nhiệm tích hợp cuối cùng.

Không dừng sau khi lập kế hoạch.
Không yêu cầu tôi tự code từng module.
Trực tiếp triển khai, train, test, sửa lỗi và nghiệm thu.

==================================================
NGUYÊN TẮC CỐ ĐỊNH
==================================================

- Đọc AGENTS.md, NEXT_TASK.md, KNOWN_ISSUES.md
  và checkpoint liên quan.
- Không audit lại toàn bộ repository.
- Giữ nguyên frontend, backend, UI/UX hiện có.
- Không phá vỡ API v1.
- Không ghi đè model và checkpoint tốt nhất.
- Không tải lại dataset hoặc dependency hợp lệ.
- Không lưu dữ liệu lớn trên ổ C.
- Không xóa bản gốc ổ C.
- Không tự push, merge hoặc force push.
- Không dùng API AI trả phí.
- Không tạo kết quả giả hoặc hardcode demo.
- Mọi dữ liệu lớn, model, cache, SDK và file tạm
  ưu tiên lưu trên ổ E.

CẤU HÌNH MÁY:
Windows 11, i5-12450H, RAM 32GB,
RTX 4050 Laptop 6GB VRAM.

QUY TẮC ADMIN VÀ BAN GIÁM KHẢO:

- ADMIN và JUDGE luôn miễn phí.
- Không cần token sử dụng trong ứng dụng.
- Không nhập API key.
- Không kiểm tra số dư.
- Không trừ token.
- Không hiển thị ví token, thanh toán, bảng giá.
- Áp dụng cả khi COMPETITION_MODE=false.
- Không phụ thuộc API AI thương mại.
- Giữ nguyên xác thực, phân quyền và bảo mật.
- Zalo Bot Token nếu cần chỉ cấu hình tại backend.
- JUDGE không được truy cập quyền quản trị.
- Kiểm thử cả backend và giao diện thực tế.

==================================================
AGENT 1 – HƯNG: AI, ML & SCIENTIFIC RESEARCH
==================================================

Phụ trách toàn bộ AI và nghiên cứu học thuật.

1. DEEPFAKE AUDIO

Kết quả hiện tại:
- LFCC VoiceSpoof-VN AUC 87.31%.
- Wav2Vec2 AUC 83.21%.
- ASVspoof external AUC 35.95%.
- Recall noise 20dB 66.67%.

Điều tra và khắc phục domain shift.

Kiểm tra:
- Label mapping.
- Score orientation.
- Sampling rate.
- Preprocessing.
- Data leakage.
- Speaker imbalance.
- Shortcut learning.
- Recording artifacts.
- Feature distribution.
- Performance theo attack type.

Nâng cấp bằng các phương án phù hợp:
- LFCC + classifier cải tiến.
- Wav2Vec2 fine-tuning.
- AASIST pretrained.
- WavLM nếu đủ tài nguyên.
- Multi-domain training.
- Ensemble khi có minh chứng cải thiện.

Tăng dữ liệu training có kiểm soát.
Ưu tiên đa dạng speaker, source và attack type.

Data augmentation trên TRAIN ONLY:
- Background noise.
- Reverberation.
- Compression.
- Resampling.
- Volume variation.
- Time shifting.

Tối ưu GPU:
- Mixed precision.
- Gradient accumulation.
- Early stopping.
- Learning rate scheduler.
- Checkpoint resume.
- Dynamic padding.

Không sử dụng 1.200 mẫu external đã phân tích
làm tập test độc lập cuối cùng nếu đã dùng để tuning.

Đánh giá:
- In-domain.
- Cross-dataset.
- Zero-shot.
- Multi-domain.
- Unseen speaker.
- Unseen attack.
- Noise robustness.
- Compression robustness.

2. SMS & CONVERSATION AI

Giữ nguyên baseline hiện tại.

So sánh:
- TF-IDF + Logistic Regression.
- Rule Engine.
- Weighted Fusion.
- Hybrid.
- PhoBERT nếu phù hợp.
- Context-aware Hybrid.

Cải thiện xử lý tiếng Việt, teencode,
Unicode, phủ định, mạo danh người thân,
OTP, chuyển tiền và hội thoại nhiều lượt.

Phân biệt spam, scam và benign.

3. MULTIMODAL RISK FUSION

Kết hợp text, audio, transcript, OCR, QR,
URL và trạng thái xác minh danh tính.

Áp dụng quality-aware fusion và calibration.
Không cộng xác suất tùy tiện.
Không coi module lỗi là an toàn.

Trả về:
LOW_RISK / REVIEW / HIGH_RISK / INSUFFICIENT_DATA.

Giải thích bằng chứng và khuyến nghị cụ thể.

4. NGHIÊN CỨU KHOA HỌC

Hoàn thiện:
- Research gap.
- Research questions.
- Hypothesis.
- Proposed methodology.
- Dataset provenance và license.
- Group-aware splitting.
- Cross-validation.
- Ablation study.
- External validation.
- Error analysis.
- Statistical significance nếu phù hợp.
- Confidence interval 95%.
- Threats to validity.
- Reproducibility.

Xuất biểu đồ thật:
- ROC curve.
- Precision-Recall curve.
- Confusion matrix.
- Learning curve.
- EER comparison.
- Noise robustness.
- Cross-dataset comparison.
- Ablation results.

Mục tiêu nghiên cứu:
SMS F1 >= 95%.
SMS Recall >= 98%.
SMS FPR <= 3%.
Audio in-domain AUC >= 0.93.
Audio external AUC >= 0.80.
Audio in-domain EER <= 10%.
Recall noise 20dB >= 80%.

Không ép số liệu để đạt mục tiêu.

==================================================
AGENT 2 – TÂN: ANDROID & MOBILE SECURITY
==================================================

Phụ trách hoàn thiện ứng dụng Android.

1. Kiểm tra và cấu hình:
- Android SDK 35.
- Android SDK Command-line Tools.
- JDK.
- Gradle.
- Android Build Tools.
- Platform Tools.
- ANDROID_HOME.

Ưu tiên SDK và cache tại E:\AndroidSDK.
Tải dependency chính thức còn thiếu nếu được phép.

2. Hoàn thiện chức năng:

- SMS detection khi được cấp quyền.
- Nhập tin nhắn thủ công.
- QR camera và thư viện.
- Phân tích URL.
- OCR tiếng Việt.
- Android Share Intent.
- Nhận ảnh, audio và video từ ứng dụng khác.
- Kết nối Deepfake Audio API.
- Hiển thị giải thích rủi ro.
- Lịch sử phân tích.
- Cảnh báo và hướng dẫn ứng cứu.

3. OFFLINE PROTECTION:

- SMS inference trên thiết bị nếu khả thi.
- URL lexical analysis.
- QR decoding.
- OCR local.
- Xử lý khi mất Internet.
- Không tự động gửi dữ liệu riêng tư ra ngoài.

4. FAMILY PROTECTION:

- Liên hệ tin cậy.
- Xác minh danh tính độc lập.
- Nút gọi lại người thân.
- Chia sẻ cảnh báo có sự đồng ý.
- Chế độ giao diện dễ dùng cho người lớn tuổi.

5. MOBILE SECURITY:

- Android Keystore.
- Least privilege.
- Secure storage.
- File validation.
- Timeout.
- Session isolation.
- Không lưu OTP, password.
- Không nghe lén hoặc đọc tin nhắn trái phép.

6. NGHIỆM THU:

- Build APK thật.
- Chạy unit test.
- Chạy Android lint.
- Kiểm tra emulator hoặc thiết bị thật nếu có.
- Kiểm tra API backend trên cùng mạng LAN.
- Xuất APK và hướng dẫn cài đặt.
- Báo rõ đường dẫn APK.

Không đánh dấu nghiệm thu thiết bị thật
nếu chưa thực sự kiểm thử.

==================================================
AGENT 3 – HÀO: FRONTEND, MINI SOC & UI/UX
==================================================

Phụ trách toàn bộ trải nghiệm người dùng
và minh chứng trực quan.

1. UI/UX

Giữ nguyên nhận diện thương hiệu và logo.
Nâng cấp giao diện chuyên nghiệp, hiện đại,
dễ sử dụng và nhất quán.

- Responsive desktop/mobile.
- Light/Dark mode nếu phù hợp.
- Loading và empty state.
- Error handling.
- Accessibility.
- Hiển thị trạng thái mất kết nối.
- Không hiển thị kết quả AI giả.

2. EXPLAINABLE AI

Mỗi kết quả hiển thị:
- Mức độ rủi ro.
- Nguyên nhân.
- Bằng chứng liên quan.
- Quality indicator.
- Thành phần đã kiểm tra.
- Thành phần chưa kiểm tra được.
- Hành động khuyến nghị.

Không hiển thị xác suất giả.

3. MINI SOC

Hoàn thiện dashboard sử dụng dữ liệu thật:

- Tổng lượt phân tích.
- Cảnh báo theo mức nghiêm trọng.
- Sự cố theo thời gian.
- Phân loại hành vi lừa đảo.
- Timeline sự cố.
- Liên kết các dấu hiệu cùng vụ việc.
- Model monitoring.
- Latency và tỷ lệ lỗi.
- Bộ lọc và tìm kiếm.
- Trạng thái xử lý.

Luồng:
NEW -> INVESTIGATING -> RESOLVED / DISMISSED.

4. EVIDENCE VAULT UI

- Xem bằng chứng được phân quyền.
- Kiểm tra SHA-256.
- Lịch sử xử lý.
- Hiển thị trạng thái toàn vẹn.
- Xuất báo cáo PDF thật.
- Che thông tin nhạy cảm.

5. INCIDENT RESPONSE

Giao diện hướng dẫn khi:
- Bấm link đáng ngờ.
- Cung cấp OTP hoặc mật khẩu.
- Chuyển tiền.
- Cài APK đáng ngờ.
- Nghi ngờ bị mạo danh Deepfake.

6. TÀI LIỆU DỰ THI

Sử dụng số liệu thật để tạo:
- Poster khoa học.
- Slide thuyết trình 10–15 trang.
- Sơ đồ kiến trúc.
- Biểu đồ thực nghiệm.
- Kịch bản demo 3–5 phút.
- Bài thuyết trình.
- Hình ảnh minh chứng từ ứng dụng đang chạy.
- Cập nhật 50 câu phản biện.

Không sử dụng số liệu chưa xác minh.

==================================================
AGENT 4 – KIM: BACKEND, ZALOBOT & SECURITY
==================================================

1. ZALOBOT THẬT

Hoàn thiện Zalo Bot API chính thức.

Kiểm tra:
- getMe.
- getWebhookInfo.
- getUpdates.
- sendMessage.
- Webhook authentication.

Sử dụng long polling khi demo local.
Webhook khi triển khai phù hợp.

Tích hợp:
- Context Engine nhiều lượt.
- SMS AI.
- Risk Fusion.
- URL.
- QR.
- OCR.
- Audio và media theo quyền API thực tế.

Bổ sung:
- Session isolation.
- Message queue.
- Idempotency.
- Deduplication.
- Retry.
- Timeout.
- Rate limiting.
- Health check.
- Structured logging đã ẩn dữ liệu nhạy cảm.

Chỉ xử lý nội dung người dùng chủ động gửi.

Nếu thiếu token Zalo backend, đánh dấu BLOCKED,
hoàn thiện adapter và tiếp tục nhiệm vụ khác.

2. WEBHOOK PERFORMANCE

Hiện tại P95 75–85ms khi chạy riêng,
từng tăng lên 211ms khi tranh chấp I/O.

Tối ưu:
- Blocking I/O.S
- Database contention.
- Queue.
- Background worker.
- Cold start.
- Concurrent processing.

Đo P50, P95, P99.
Chạy Go test không cache với -count=1.
Không sửa assertion hoặc tăng ngưỡng để đạt test.

3. BACKEND SECURITY

Áp dụng kiểm soát phù hợp theo OWASP
API Security Top 10 và MASVS.

- Authentication.
- Authorization.
- RBAC.
- Input validation.
- File upload validation.
- Parameterized queries.
- Request timeout.
- Resource limits.
- Secret management.
- Data minimization.
- Cross-user isolation.
- Secure session.

Chỉ thực hiện kiểm thử phòng thủ trong
môi trường local được kiểm soát.

4. DIGITAL FORENSICS

Nâng cấp Evidence Vault:
- AES-256-GCM.
- SHA-256.
- Key management.
- Timestamp.
- Chain of custody.
- Audit log phát hiện chỉnh sửa.
- Kiểm tra toàn vẹn.
- Chính sách lưu và xóa dữ liệu.
- Xuất PDF có kiểm chứng.

5. BLIND EVALUATION

Hoàn thiện công cụ đánh giá 200 hội thoại:
- Mẫu Excel thu thập dữ liệu.
- Hướng dẫn ẩn danh.
- Hai người đánh giá độc lập.
- Cohen's Kappa.
- Phân xử bất đồng.
- Group split theo vụ việc.
- Script evaluate.
- Báo cáo confidence interval 95%.

Không tạo dữ liệu giả thay cho hội thoại thật.

==================================================
P1 – THỰC HIỆN KHI P0 ĐÃ ỔN ĐỊNH
==================================================

DEEPFAKE VIDEO:
- Pretrained model phù hợp.
- DeepfakeBench.
- Face detection.
- Multi-frame analysis.
- Temporal consistency.
- Audio-video consistency nếu khả thi.
- Quality assessment.
- C2PA verification nếu hỗ trợ.

MALWARE GUARD:
- ClamAV.
- YARA.
- SHA-256.
- APK metadata.
- Android permission analysis.
- File type validation.
- Quarantine an toàn.

Chỉ sử dụng EICAR và fixture vô hại để test.
Không thực thi mã độc hoặc tải malware thật.

==================================================
TÍCH HỢP VÀ NGHIỆM THU TOÀN HỆ THỐNG
==================================================

Sau khi thực hiện 4 nhóm nhiệm vụ,
tích hợp thành một hệ thống thống nhất.

Android/ZaloBot/Web
-> Secure API
-> Orchestrator
-> AI Models
-> Risk Fusion
-> Explainable AI
-> Cảnh báo
-> Mini SOC
-> Evidence Vault
-> Incident Response.

Kiểm thử:
- Unit test.
- Integration test.
- End-to-end test.
- Regression test.
- Performance test.
- Robustness test.
- Privacy test.
- Authorization test.

Không đánh dấu DONE nếu chưa có minh chứng.

Tạo hoặc hoàn thiện:

E:\AntiScamUTH\SETUP.bat
E:\AntiScamUTH\START_ANTISCAM.bat
E:\AntiScamUTH\START_ZALO_BOT.bat
E:\AntiScamUTH\START_DEMO.bat
E:\AntiScamUTH\CHECK_MODELS.ps1
E:\AntiScamUTH\RUN_TESTS.ps1
E:\AntiScamUTH\RUN_BENCHMARK.ps1
E:\AntiScamUTH\CHECK_STORAGE.ps1

START_DEMO.bat phải hỗ trợ một lần nhấp:
- Kiểm tra môi trường.
- Kiểm tra model.
- Khởi động backend.
- Khởi động Mini SOC.
- Khởi động ZaloBot nếu có cấu hình.
- Hiển thị trạng thái dịch vụ.
- Thông báo rõ thành phần chưa sẵn sàng.
- Không train hoặc tải dataset khi khởi động.

==================================================
QUẢN LÝ TÀI NGUYÊN VÀ TỐI ƯU TOKEN
==================================================

- Chỉ một tác vụ training GPU nặng tại một thời điểm.
- Không để các agent sửa cùng một file đồng thời.
- Chia quyền sở hữu module rõ ràng.
- Dùng chung API contract.
- Mỗi agent chỉ đọc context cần thiết.
- Không gửi toàn bộ source giữa các agent.
- Không tạo agent trùng nhiệm vụ.
- Không đọc log training từng batch.
- Không chạy lại nhiệm vụ DONE vô lý.
- Sử dụng checkpoint và cache hợp lệ.
- Không viết lại tài liệu dài không cần thiết.
- Lưu kết quả chi tiết vào file.
- Ưu tiên báo cáo dưới 150 từ mỗi giai đoạn.

Nếu subagents làm tăng tiêu hao token không cần thiết,
sử dụng một agent thực hiện tuần tự 4 nhóm nhiệm vụ.

==================================================
ĐÁNH GIÁ CUỐI CÙNG
==================================================

Tự phản biện dự án dựa trên minh chứng thật.

Thang điểm nội bộ:
- An ninh mạng: 25.
- Nghiên cứu khoa học: 25.
- Sáng tạo: 20.
- Ứng dụng thực tế: 15.
- Kỹ thuật: 10.
- Demo: 5.

Báo cáo:
- Điểm trước và sau.
- Những chức năng hoàn thành.
- Những chức năng chưa hoàn thành.
- Metrics thực tế.
- Số test pass/fail.
- Đường dẫn APK.
- Đường dẫn khởi chạy demo.
- Đường dẫn poster, slide và báo cáo.
- Blocker cần người dùng hỗ trợ.
- Các hạn chế còn tồn tại.

Không tự nâng điểm.
Không che giấu lỗi.
Không bịa kết quả.

BẮT ĐẦU THỰC HIỆN NGAY CẢ 4 NHÓM NHIỆM VỤ.

Không dừng sau khi lập kế hoạch.
Không dừng chỉ vì một module gặp blocker.
Tiếp tục các công việc độc lập còn khả thi.
Tự sửa lỗi và kiểm thử lại.
Lưu checkpoint sau mỗi giai đoạn.
Ưu tiên hoàn thiện P0 trước P1.