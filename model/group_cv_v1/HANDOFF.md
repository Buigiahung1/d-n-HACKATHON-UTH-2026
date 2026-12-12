# group_cv_v1 handoff

Bundle đã khóa với preprocessing spec `1.1.0`, threshold `0.30` và cấu hình `char 3–5 gram`, `min_df=3`, `C=10`, `class_weight=balanced`.

## SHA-256

| File | SHA-256 |
|---|---|
| `model.joblib` | `7613339540c732b7e9185780a5d70b3bead69ce25584c5f63c12f36c0f2f0033` |
| `android_weights.json.gz` | `ea579647d0261308df29e36ca18937e1fd4b3fea87ae0dcc25d6b12775e1d638` |
| `android_fixtures.json` | `bd30c1ed912984570b030eef41044d600a760e8032941d6cbc1c5349b1d84aa2` |

## Kim chạy đánh giá cuối

Chạy từ thư mục repository sau khi cấu hình đã được nhóm duyệt.

```powershell
python -B model/evaluate_test.py
```

Script kiểm tra model hash, test hash trong manifest, threshold, preprocessing spec và config đã khóa. Script chỉ load model và đánh giá, không fit lại hoặc chọn threshold. Kết quả ghi vào `model/group_cv_v1/test_evaluation.md`.

## Tân tích hợp Android

1. Copy `android_weights.json.gz` vào `app/src/main/assets/`.
2. Dùng `AndroidSmsScorer.kt` để load bundle một lần khi khởi tạo model.
3. Port `preprocess_message` spec `1.1.0` vào Android trước khi gọi scorer. Giữ NFC, whitespace, masking OTP/mã xác nhận, phone/account/email, URL query nhạy cảm và số định danh dài.
4. So sánh Android với `android_fixtures.json` về text sau preprocessing, xác suất và label. Threshold là `0.30`.
5. Đo kích thước asset, RAM và latency trên thiết bị thật trước khi tích hợp luồng SMS.

Python dùng trọng số xuất ra đã khớp sklearn trên 447 mẫu validation, với sai khác xác suất tối đa khoảng `1.2e-15`. `AndroidSmsScorer.kt` cùng preprocessing `1.1.0` trên Android vẫn cần được chạy và đối chiếu thực tế. Bộ kiểm tra này không dùng test.csv.
