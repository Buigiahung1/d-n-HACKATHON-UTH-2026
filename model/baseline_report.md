# Baseline TF-IDF ký tự 3–5 gram + Logistic Regression

## Phạm vi và dữ liệu

- Chỉ đọc `train.csv` để fit và `validation.csv` để chọn cấu hình/ngưỡng.
- `test.csv` không được đọc, hash hoặc dùng trong quá trình phát triển.
- Chỉ cột `text` làm đặc trưng; `label` là nhãn. Không dùng `group_id`, `source_row`, `source_url`.
- Nhãn `1` được hiểu là **spam_or_scam**, không khẳng định mọi mẫu là lừa đảo đã xác minh.
- Seed: `42`; scikit-learn `1.7.2`; Python `3.13.7`.
- Hash train: `9461a23fbc7de1b5392b1456706caabfd3cee652b57dc01293f305ac2b5848b5`; hash validation: `6fb9419875ebbc1f56b571921809ccef2808095ba1e01edb048a2985d994d574`.

## Cấu hình được khóa

- `C=1.0`, `min_df=3`, `class_weight=balanced`, threshold=`0.5`.
- Pipeline: `TfidfVectorizer(analyzer='char', ngram_range=(3, 5), sublinear_tf=True)` → `LogisticRegression`.
- Tiêu chí: chọn F1 validation nhãn 1 cao nhất sau khóa threshold; nếu bằng nhau thì ưu tiên recall, rồi threshold gần 0.5.
- Cấu hình hiện tại đạt F1 validation `0.9536`, cao hơn cấu hình kế tiếp `C=10, min_df=3, class_weight=None` với F1 `0.9512`; không có lý do đổi cấu hình ở phiên bản dữ liệu hiện tại.
- Ngưỡng được chọn trên validation theo F1 nhãn 1, sau đó recall, rồi ưu tiên ngưỡng gần 0.5.

## Kết quả cấu hình

| C | min_df | class_weight | Val F1 @0.5 | Val F1 chọn | Precision | Recall | FP | FN | Threshold |
|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|
| 0.1 | 2 | None | 0.0960 | 0.8235 | 0.7320 | 0.9412 | 41 | 7 | 0.30 |
| 0.1 | 2 | balanced | 0.8390 | 0.8390 | 0.7568 | 0.9412 | 36 | 7 | 0.50 |
| 0.1 | 3 | None | 0.1260 | 0.8319 | 0.8319 | 0.8319 | 20 | 20 | 0.35 |
| 0.1 | 3 | balanced | 0.8453 | 0.8453 | 0.7671 | 0.9412 | 34 | 7 | 0.50 |
| 1.0 | 2 | None | 0.8465 | 0.9367 | 0.9407 | 0.9328 | 7 | 8 | 0.35 |
| 1.0 | 2 | balanced | 0.9383 | 0.9383 | 0.9194 | 0.9580 | 10 | 5 | 0.50 |
| 1.0 | 3 | None | 0.8505 | 0.9264 | 0.9554 | 0.8992 | 5 | 12 | 0.35 |
| 1.0 | 3 | balanced | 0.9536 | 0.9536 | 0.9576 | 0.9496 | 5 | 6 | 0.50 |
| 10.0 | 2 | None | 0.9211 | 0.9504 | 0.9350 | 0.9664 | 8 | 4 | 0.30 |
| 10.0 | 2 | balanced | 0.9356 | 0.9508 | 0.9280 | 0.9748 | 9 | 3 | 0.40 |
| 10.0 | 3 | None | 0.9251 | 0.9512 | 0.9213 | 0.9832 | 10 | 2 | 0.25 |
| 10.0 | 3 | balanced | 0.9310 | 0.9478 | 0.9077 | 0.9916 | 12 | 1 | 0.30 |

## Metrics với cấu hình/ngưỡng đã khóa

- Train: `P=0.9200, R=0.9928, F1=0.9550, TN=1486, FP=48, FN=4, TP=552`
- Validation: `P=0.9576, R=0.9496, F1=0.9536, TN=323, FP=5, FN=6, TP=113`
- Validation, chỉ một mẫu đại diện mỗi group: `P=0.9390, R=0.9506, F1=0.9448, TN=152, FP=5, FN=4, TP=77`
- Ma trận nhầm lẫn theo thứ tự nhãn `[0, 1]`: `[[TN, FP], [FN, TP]]`.
- Precision/recall/F1 được tính lại trực tiếp từ TN/FP/FN/TP; consistency check trong JSON phải là `true`.

### Cách chọn mẫu đại diện

Chọn mẫu có `source_row` nhỏ nhất trong mỗi `group_id` của validation. Cách này xác định, không dùng nội dung để chọn và không đụng tới test.
Số mẫu đại diện: **238** trên 238 nhóm.
So với validation đầy đủ: FP `5` → `5`, FN `6` → `4`.

## Đối chiếu phiên bản dữ liệu và hash

- Hash hiện tại khớp `split_manifest.json`: train=`True`, validation=`True`.
- Hash cũ khác vì preprocessing spec `1.0.0` chưa che các chuỗi số độc lập dài 8–20 chữ số; spec `1.1.0` che chúng thành `[NUMBER]`. Raw source SHA-256 không đổi, nhưng train_text/compare_text và kết quả split có thể đổi, nên train/validation hash và model hash phải đổi.
- Manifest hiện tại được tạo lúc `2026-12-12T18:19:19.480795+00:00` với spec `1.1.0`.

## Khoảng cách và lỗi validation

- Chênh lệch F1 train − validation: `0.0014`.
- Chênh lệch recall train − validation: `0.0432`.
- Các ví dụ dưới đây là excerpt đã masking; không in giá trị PII thực.

### False positive tiêu biểu

- row `1626`, group `group_001626`, score `0.786413`: `Steam: Dùng mã QGGF7 để thay đổi thông tin tài khoản của bạn`
- row `277`, group `group_000277`, score `0.74208`: `[NUMBER] Ngân hàng vietcombank, [NAME] [MONEY]`
- row `742`, group `group_000742`, score `0.67628`: `Đăng ký nhận [MONEY], chơi game ngắm gái đẹp, website: https://[NUMBER].vip`
- row `1686`, group `group_001686`, score `0.671635`: `Mã WhatsApp của bạn: 302-610 Đừng cho ai biết mã này`
- row `800`, group `group_000800`, score `0.670302`: `Mang mũ bảo hiểm cho am`

### False negative tiêu biểu

- row `2228`, group `group_002228`, score `0.333856`: `Cam on QK [NUMBER] da tham gia chuong trinh Khao sat Vang /Trang, vui long tham gia khao sat danh gia va nhan diem tich luy tai https://khaosat1913.com. LH Hotline: [NUMBER]`
- row `2960`, group `group_002960`, score `0.35566`: `Qua cong tac dieu tra tim kiem tai dia phuong chung toi da co du dieu kien va co so de nho Cong An vao cuoc ho tro dieu tra trong qua trinh lien he Ong/Ba [NAME] [DATE] va nguoi than lien tuc/tat nguon khoa may tron tranh nghia vu thanh toa`
- row `2363`, group `group_002363`, score `0.46516`: `[PXLN TIN VAY] Nho Ho Tro KH [NAME] hop dong [NUMBER]. Co Khoan Vay Tin Chap da chuyen NO QUA HAN nhung van CO TINH KHONG Thanh Toan. Nho nhan KH Thanh Toan GAP tien ky T3 [NUMBER] de khong anh huong den No Xau Ngan Hang Nha Nuoc va lien qu`
- row `2887`, group `group_002732`, score `0.475367`: `Spa Mai ưu đãi 70% gói chăm sóc da dịp lễ, tặng kèm 2 buổi trị liệu. Gọi [NUMBER] đặt lịch ngay hôm nay.`
- row `2975`, group `group_002975`, score `0.483165`: `Soi Dong Cung WorldCup [NUMBER]. Tai App Va Dang Ki Tang Mien Phi [MONEY]: https://v8abwc.com/0xe`

## Giới hạn

- Validation đã được dùng để chọn cấu hình và ngưỡng; không nên xem kết quả validation như ước lượng cuối cùng trên dữ liệu chưa thấy.
- Chưa đọc test và chưa có kết quả test trong báo cáo này.
- Nhãn 1 là spam_or_scam theo dataset, không phải nhãn lừa đảo đã xác minh cho từng tin nhắn.
- Model bundle, config và inference script cùng yêu cầu preprocessing spec `1.1.0`; inference sẽ từ chối khi version không khớp.
- Android còn cần port NFC/whitespace normalization, masking OTP/mã xác nhận tiếng Việt-Anh, phone/account/email, URL query nhạy cảm và số định danh dài; cần test parity với các ca trong model/tests.

## Tái tạo

```powershell
python model/run_baseline.py
```

Model artifact: `model/artifacts/tfidf_logreg_baseline.joblib`; SHA-256: `8637533d0683cdab06dc09895a0c2ad16e6a39441641c4e8164bb59f5976ceca`.
