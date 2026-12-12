# AntiScamUTH Zalo LocalAI V3 — research/test kit

**No Gemini.** V2 weights preserved; new URL classifier trained, V3 policy/connector tested locally. PhoBERT trainer and loader are included, **pretrained weights and fine-tuned checkpoint are not included** (container cannot resolve Hugging Face, no GPU/Transformers). Windows and live Zalo still require operator verification. Use a separate consenting test account. This is not a production-validated fraud classifier.

## 1. Windows quick start
Extract this new ZIP into `C:\Users\ADMIN\Desktop\dự án\Hakathon-UTH-2026` (new folder `antiscamuth_zalo_ai_v3`). No file in the old V1/V2 folders is overwritten. From project root:

```powershell
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action check
```
This runs Python and Node tests, a localhost integration fixture and small CUDA smoke test if available, writes `local_evidence/local-check-*.json`. Linux reference evidence is not proof of Windows execution. Python uses existing `.venv-dl`; Node 20+ needed. No dependencies installed by check.

## 2. PhoBERT
Install JDK 17 if `java -version` is missing (operator chooses, never automatically changes system). Setup prints progress before native steps. These are explicit network steps. From project root:

```powershell
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action setup
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action assets
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action smoke
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action train
```
If Hugging Face denies access, sign in at https://huggingface.co/vinai/phobert-base, accept any terms if required and use `.\.venv-dl\Scripts\hf.exe auth login`. Do not share the token. Do not proceed if a step fails. Assets pins upstream revision and hashes model + RDRSegmenter, caches locally. `-Task scenario` default (four-class synthetic VNPhish); optional `-Task sms` binary comparison. `-TextArchive 'C:\path\AntiScamUTH-Audit.zip'` if original project train/validation manifests unavailable; never reads test. Exact cleaned-row and group hashes match V2; same fit/dev indices frozen in references. The optional trainer saves checkpoints and learning curves, early stops, and reports on already-known validation, not a new independent test. Partial fine-tuning last two layers + classifier, dynamic padding, FP16, batch 2, gradient accumulation 16, weighted CE, AdamW. GPU smoke verifies actual classifier update; no checkpoint in smoke. If OOM use `-BatchSize 1`, preserve any previous run, do not overwrite completed checkpoint. No guarantee of full-model VRAM or stability. Keep enough disk for pretrained weights and checkpoints. Inference loads verified checkpoint on CPU only when requested. PhoBERT signal is additional review evidence, not authority to send messages or downgrade risk. No model download at inference.

## 3. Zalo real login and auto replies
**Use a separate test account**: zca-js is unofficial and can cause lockout; one web listener per account can conflict with existing sessions. Do not log in using the same account as a live bot. Do not share login QR, credentials or session data.

```powershell
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action setup-zalo
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action bot -EnableAutoReply -ReplyUnverified
```
Add `-WithPhoBERT` **only after successful training**. Default without `-EnableAutoReply` is shadow. `-ReplyUnverified` permits a generic link-verification reply, not an accusation; without it only high URL signals, credential and payment requests get automatic fixed replies. Launcher checks port 8004 and starts its own API; it only terminates its own subprocess. It reuses existing zca-js installation if present or uses pinned 2.2.0 in connector. Follow terminal: type YES, open private QR image locally, scan and approve on your own test phone, share the enrollment phrase privately with a consenting test contact, confirm ARM on PC. Only that one direct chat is processed; no groups/history/attachments or other chats. Automatic messages use fixed templates and never include private data or an input link. No money transfer, link navigation or deletion. Logs contain status and timing only. Ctrl+C stops. SDK acknowledgement is not delivered proof. See `research/LIVE_EVALUATION_PROTOCOL.md`. SDK not installed/tested against Zalo in this container.

## 4. Real-data evaluation
Use two independent human reviewers; obtain consent and redact locally. Use the header-only template in references, **not synthetic fixtures as real data**. Then run:

```powershell
.\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action evaluate -EvaluationCsv 'C:\private\reviewed_zalo.csv'
```
Optional `-WithPhoBERT` after training; `-TextArchive` as above. This records aggregate scores and group bootstrap CI, excludes disagreements and cross-source near-duplicate groups. It cannot authenticate consent or annotations. No actual real dataset included. No tuning on evaluated corpus.

## 5. API contract
`POST http://127.0.0.1:8004/analyze` with Authorization Bearer token, JSON `{ "text": "..." }`. `GET /health`. API always returns `auto_send:false` because authorization is in connector, not model; the separate connector uses fixed actions/templates after opt-in. URL V3 high selected for risk flag; V2 score retained as additional review evidence. All unverified URLs remain unverified even if both scores low. API token generated per launcher session and never printed. Optional manual API: set `ANTISCAM_LOCAL_TOKEN` to random >=24 chars in shell and run `service.py --port 8004`. No external model API or network during inference.

## 6. Research and limitations
See `research/REPORT_V3.md`, `models/url_v3_report.json` and V2 historical report. URL V3 was trained on verified original train-only rows, exact old split, five configurations. Official test was not reopened; known validation reused, not independent. Fit-to-dev gap remains. V3 URL uses structural n-grams and lexical features with character TF-IDF + LR; standalone inference parity measured. Old model remains as secondary evidence. All model weights except PhoBERT included. V3 has no multi-turn trained model; real conversational data missing. No absolute anti-bypass guarantee. Sources/licences and V2 protocol preserved in `research/README_V2_HISTORICAL.md`. VNPhish is CC BY-NC research only; do not assume commercial redistribution rights. Sources: https://huggingface.co/vinai/phobert-base ; https://github.com/VinAIResearch/PhoBERT ; https://github.com/RFS-ADRENO/zca-js .

`reproduce_v2_legacy.py`, `train_url.py`, `train_text.py` are historical reproduction scripts that may open old official tests; **do not run during V3 model development**. `train_url_v3.py` is the current URL research script; requires original archive, output new folder. `phobert_train.py` is current training script. No raw datasets or login artifacts included.

## Hướng dẫn chạy nhanh trên Windows

### 1. Yêu cầu hệ thống

- Python 3.11
- Node.js
- PyTorch
- Java JDK 17 (dành cho PhoBERT)
- Môi trường Python .venv-dl

### 2. Kiểm tra hệ thống

    .\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action check

### 3. Cài đặt Zalo SDK

    .\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action setup-zalo

### 4. Khởi động bot Zalo

    .\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action bot

Nhập YES, mở ảnh QR theo đường dẫn Terminal và quét bằng Zalo.
Dùng tài khoản thử nghiệm thứ hai gửi mã UTH-CONSENT.
Nhập ARM để cấp quyền cho cuộc trò chuyện thử nghiệm.

### 5. Bật tự động phản hồi

    .\antiscamuth_zalo_ai_v3\run-v3.ps1 -Action bot -EnableAutoReply -ReplyUnverified

### 6. Tích hợp API

- Local API: http://127.0.0.1:8004
- Endpoint: POST /analyze
- Không sử dụng Gemini API.

### 7. Công nghệ AI

- TF-IDF và Logistic Regression
- Deep Learning Char-CNN
- URL Phishing Classification
- Hybrid Safety Engine
- Vietnamese Text Normalization
- Data Augmentation
- Group-aware Data Splitting

### 8. Kết quả và giới hạn

- 41 trường hợp kiểm thử Windows đã PASS.
- Đã đăng nhập và phân tích tin nhắn Zalo thật.
- Chưa xác nhận đầy đủ khả năng tự động gửi phản hồi.
- PhoBERT chưa fine-tune do lỗi tải trọng số HTTP 429.
- Chỉ sử dụng tài khoản và cuộc trò chuyện được cấp quyền.
- Không chia sẻ token, cookie, session hoặc mã QR.

