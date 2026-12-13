# AntiScam UTH

## Hệ thống phát hiện tin nhắn, liên kết và mã QR có dấu hiệu lừa đảo

AntiScam UTH hỗ trợ phân tích SMS, URL và QR trên Android, đồng thời lưu bằng chứng và lịch sử kiểm tra theo từng nhánh phân tích.

## 1. Vấn đề thực tế

Các hình thức lừa đảo hiện nay thường kết hợp:

- Tin nhắn giả mạo ngân hàng, công an, shipper hoặc tuyển cộng tác viên.
- Link phishing có tên thương hiệu trong subdomain hoặc path.
- QR bị thay đổi để chuyển hướng thanh toán.
- Số điện thoại bị giả mạo hoặc bị dùng làm kênh liên hệ.
- QR bị rung, mờ hoặc chụp trong điều kiện khó đọc.

Một số tín hiệu không đủ để kết luận an toàn:

- Số điện thoại đúng định dạng chưa chắc an toàn.
- QR hợp lệ CRC chưa chứng minh người nhận tiền đáng tin cậy.
- URL không có trong blacklist chưa có nghĩa là an toàn.
- Tên ngân hàng trong URL không đồng nghĩa URL thuộc ngân hàng.

## 2. Giải pháp tổng thể

```text
SMS / QR image / URL
          ↓
Chuẩn hóa và che dữ liệu nhạy cảm
          ↓
SMS analyzer | URL analyzer | QR/payment analyzer
          ↓
Evidence + Signal + AnalysisResult
          ↓
AnalysisCoordinator
          ↓
CaseRiskAggregator
          ↓
Hồ sơ, lịch sử, cảnh báo và notification
```

Hệ thống phân biệt các loại nguy cơ:

- `spam_or_scam`
- `phishing_url`
- `malware_url`
- `malware_file`

Và các mức cảnh báo:

- `HIGH`
- `CAUTION`
- `NO_SIGNAL`
- `INSUFFICIENT`

`NO_SIGNAL` chỉ có nghĩa là chưa phát hiện dấu hiệu trong phần đã kiểm tra, không phải kết luận an toàn.

## 3. Luồng QR thật

QR không còn dùng kết quả mẫu cố định.

1. Camera nhận frame thật hoặc người dùng chọn ảnh thật.
2. Decoder đọc payload.
3. Ảnh có nhiều QR sẽ yêu cầu người dùng chọn lại.
4. Payload được phân nhánh:
   - QR URL → URL analyzer.
   - QR văn bản → SMS analyzer.
   - QR thanh toán → parser EMV-TLV/CRC.
   - QR không hỗ trợ → `INSUFFICIENT`.
5. Người dùng xác nhận trước khi lưu hồ sơ.
6. Hệ thống không tự mở link và không tự thực hiện giao dịch.

QR thanh toán hợp lệ CRC chỉ được ghi nhận là đúng cấu trúc hoặc toàn vẹn dữ liệu; chưa xác minh người nhận.

## 4. Dữ liệu và model

### 4.1. Model SMS

Dùng Vietnamese SMS Dataset công khai, đã ẩn danh:

- Train: 2.394 SMS.
- Test: 597 SMS.
- License: CC BY 4.0.
- Số điện thoại được thay bằng `[PHONE]`.
- Nhãn nguồn: hợp lệ hoặc rác/lừa đảo.

Model sử dụng character TF-IDF 3–5 gram và Logistic Regression cân bằng lớp.

| Chỉ số | Kết quả |
|---|---:|
| Accuracy | 88,27% |
| Precision | 71,15% |
| Recall | 93,67% |
| F1-score | 80,87% |
| False-positive rate | 13,67% |
| False-negative rate | 6,33% |

Confusion matrix:

```text
                 Thực tế hợp lệ   Thực tế spam/lừa đảo
Model hợp lệ          379                 10
Model spam             60                148
```

Model có recall cao, phù hợp làm bộ lọc cảnh báo SMS. Nhãn nguồn có thể gộp spam và scam nên không gọi là model phát hiện lừa đảo thuần túy.

### 4.2. Model URL

Dùng PhishVN sau khi làm sạch:

- 53.116 dòng ban đầu.
- Loại 16.855 bản ghi trùng.
- Còn 36.261 URL.
- Tách theo registrable domain.
- Không dùng `is_https`, source, tier, label hoặc split làm feature.
- Không truy cập URL độc để lấy feature.

| Chỉ số | Kết quả |
|---|---:|
| Precision | 94,70% |
| Recall | 35,12% |
| F1-score | 51,24% |
| False-positive rate | 1,44% |
| False-negative rate | 64,88% |

Model ít cảnh báo nhầm nhưng bỏ sót nhiều phishing URL. Vì vậy URL analyzer chỉ là một tín hiệu cảnh báo, không kết luận link an toàn.

### 4.3. Model QR ảnh tổng hợp

Dùng BanglaQR-Quish:

- 50.000 ảnh.
- Train: 35.000.
- Validation: 5.000.
- Test: 10.000.
- Chia theo QR gốc để tránh leakage.
- CNN grayscale nhẹ, train from scratch.

| Chỉ số | Kết quả |
|---|---:|
| Accuracy | 81,60% |
| Precision | 85,81% |
| Recall | 75,72% |
| F1-score | 80,45% |
| False-positive rate | 12,52% |
| False-negative rate | 24,28% |

Theo kiểu tấn công:

| Kiểu tấn công | Recall | F1 |
|---|---:|---:|
| Provider URL injection | 99,33% | 99,66% |
| Payment redirection | 51,54% | 68,02% |

Model nhận diện URL injection tốt hơn payment redirection. Không dùng kết quả này để tuyên bố QR thanh toán an toàn.

## 5. Benchmark QR ảnh chuyển động

Đã tạo database registry cho benchmark **Real Motion-Blurred QR Photographs**:

- Tổng: 955 ảnh.
- Translation: 241.
- Zoom: 239.
- Rotation: 239.
- Free-hand: 236.

Database lưu `pair_id`, session, loại chuyển động, đường dẫn ảnh, hash payload chuẩn và trạng thái benchmark.

File:

- `model/qrguard/real_motion_qr.sqlite`
- `model/qrguard/real_motion_benchmark.py`

Benchmark này đánh giá khả năng giải mã payload chính xác, không đánh giá QR có lừa đảo hay không.

## 6. Kiểm tra số điện thoại

Hệ thống không tự tạo số thật rồi gán nhãn an toàn hoặc lừa đảo.

Ba trạng thái tra cứu:

- `reported_warning`: có cảnh báo kèm nguồn.
- `official_contact_match`: khớp danh sách liên hệ chính thức.
- `unknown`: chưa đủ dữ liệu.

`unknown` không đồng nghĩa với an toàn.

Bộ synthetic dùng để kiểm thử workflow:

- `model/phoneguard/phone_context_v1/phone_lookup_synthetic.csv`

Không lưu số thuê bao thật. Số thật trong SMS nguồn đã được thay bằng token `[PHONE]`.

## 7. Bảo vệ dữ liệu

- Che URL, token, OTP, email và số định danh trước khi lưu.
- Giữ dữ liệu gốc trong bộ nhớ tạm khi cần phân tích.
- Không truy cập URL người dùng trong baseline.
- Không tải payload mã độc.
- Không coi blacklist là model học máy.
- Không ghi log đầy đủ userinfo, path, query hoặc fragment nhạy cảm.
- Tách dữ liệu model khỏi dữ liệu tra cứu.
- Không lưu số điện thoại thật trong bộ synthetic.

## 8. Kiểm thử kỹ thuật

Đã kiểm thử:

- Giải mã QR từ ảnh pixel.
- Giải mã QR từ frame camera/YUV.
- Ảnh QR đảo màu.
- Ảnh có nhiều QR.
- QR URL.
- QR văn bản chứa URL.
- QR thanh toán đúng và sai CRC.
- QR không hỗ trợ.
- Model URL Python/JavaScript/Android parity.
- Lưu hồ sơ QR và cập nhật revision.
- Che dữ liệu nhạy cảm.
- SMS fallback khi model lỗi.
- API contract cũ.
- Android unit tests: 24/24 đạt.
- Android APK debug build thành công.

## 9. Giới hạn

- Chưa có dataset lớn gồm số thuê bao Việt Nam thật với nhãn đã xác minh và license huấn luyện.
- Model SMS học nội dung tin nhắn, không xác minh chủ thuê bao.
- Model URL có recall thấp và có thể bỏ sót phishing.
- BanglaQR-Quish là ảnh tổng hợp, chưa đại diện hoàn toàn cho ảnh chụp đời thực.
- Chưa nghiệm thu camera Android trên thiết bị thật vì chưa có thiết bị kết nối.
- Chưa build iOS native vì môi trường hiện tại không có macOS/Xcode.
- Model chưa được promote lên production.
- Không công bố một chỉ số accuracy toàn hệ thống; SMS, URL và QR là các bài toán khác nhau.

## 10. Kịch bản demo

1. Nhập SMS giả mạo yêu cầu OTP và link.
2. Hệ thống che OTP/link trong dữ liệu lưu.
3. SMS analyzer phát hiện tín hiệu nội dung.
4. URL analyzer phân tích riêng URL.
5. Mở QR camera hoặc chọn ảnh.
6. Quét QR URL thật.
7. Hiển thị domain và giới hạn kiểm tra.
8. Quét QR thanh toán.
9. Hiển thị cấu trúc/CRC nhưng không tuyên bố người nhận an toàn.
10. Mở hồ sơ để xem từng bằng chứng và engine đã chạy.

## 11. Câu kết

> AntiScam UTH không đưa ra kết luận an toàn tuyệt đối từ một tín hiệu đơn lẻ. Hệ thống kết hợp phân tích SMS, URL và QR, lưu bằng chứng theo từng nhánh, che dữ liệu nhạy cảm và hiển thị “chưa đủ thông tin” khi chưa có cơ sở kết luận.

## Nguồn tham khảo

- Vietnamese SMS Dataset: https://github.com/trannguyenthaituan251209/vietnamese_sms_dataset
- PhishVN: https://data.mendeley.com/datasets/b97hxbxtpd/5
- BanglaQR-Quish: https://data.mendeley.com/datasets/pz95pr8pyd/1
- QR motion benchmark/code: https://github.com/zengzhi2015/qr-deblur
