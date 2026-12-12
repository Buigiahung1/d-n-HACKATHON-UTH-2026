# Baseline model

Baseline hiện tại: character TF-IDF 3–5 gram + Logistic Regression.

## Ranh giới dữ liệu

`run_baseline.py` chỉ đọc:

- `data/processed/train.csv` để fit pipeline;
- `data/processed/validation.csv` để so sánh cấu hình và khóa threshold.

`test.csv` không được đọc, hash hoặc dùng trong quá trình phát triển. Chỉ cột `text` đi vào pipeline; `label`, `group_id`, `source_row` và `source_url` không phải đặc trưng.

## Chạy lại

Từ thư mục repository:

```powershell
python model/run_baseline.py
```

Script ghi:

- `artifacts/tfidf_logreg_baseline.joblib`: Pipeline đã fit trên train;
- `baseline_config.json`: cấu hình vectorizer/classifier/threshold đã khóa;
- `baseline_results.json`: bảng grid, metrics, hashes, phiên bản thư viện và lỗi validation;
- `baseline_report.md`: báo cáo đọc được cho review.

Inference local:

```powershell
python model/run_inference.py --text "Không gửi OTP 123456 cho bất kỳ ai"
```

Artifact là bundle gồm pipeline, threshold, cấu hình và `preprocessing_spec_version`. Script inference kiểm tra version trước khi dự đoán; không ghi lại nội dung SMS.

Grid gồm `C={0.1,1,10}`, `min_df={2,3}`, `class_weight={None,balanced}`. Cấu hình và threshold được chọn bằng F1 nhãn 1 trên validation; nhãn 1 là `spam_or_scam`, không phải khẳng định lừa đảo đã xác minh.

Preprocessing spec hiện tại: `1.1.0`, định nghĩa trong `scripts/sms_preprocessing.py`; Android cần port cùng đặc tả và kiểm thử parity.
