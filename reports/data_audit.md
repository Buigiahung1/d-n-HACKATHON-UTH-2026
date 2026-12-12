# Báo cáo kiểm tra chất lượng dữ liệu SMS

- Thời điểm tạo: `2026-12-12T18:19:19.480795+00:00`
- Thời điểm tải file gốc theo timestamp local: `2026-12-12T18:19:01.667901+00:00`
- Nguồn CSV: `https://raw.githubusercontent.com/trannguyenthaituan251209/vietnamese_sms_dataset/main/full_dataset.csv`
- README nguồn: `https://raw.githubusercontent.com/trannguyenthaituan251209/vietnamese_sms_dataset/main/README.md`
- SHA-256 nguồn: `710cd7b56ef1b4aa82e72c1be0f46a5c89a5fdce8382b30874b3cea494d16e3e`
- SHA-256 README nguồn: `bb8faa7a649d2c7a08da60c47bfdf416404836cd9194d06518c6f1b62ecb3ee7`
- Giấy phép tác giả công bố: **Creative Commons Attribution 4.0 International (CC BY 4.0)**
- Seed: `42`; ngưỡng gom nhóm character 5-gram Jaccard: `>= 0.80`
- Preprocessing spec: `1.1.0`; Python `3.13.7`; thư viện ngoài: không dùng

## Kiểm tra đầu vào và tiền xử lý

- Mẫu đọc hợp lệ: **2,991**; mẫu bị loại do thiếu/rỗng hoặc nhãn không hợp lệ: **0**.
- Cột bắt buộc `message`, `label`: **đạt**; nhãn hợp lệ chỉ gồm `0` và `1`.
- Phân bố lớp sau tiền xử lý: `0` = 2,193, `1` = 798.
- Số mẫu thiếu/rỗng: **0**; nhãn thiếu/không hợp lệ: **0**.
- `train_text` dùng cho train/inference được NFC hóa, chuẩn hóa xuống dòng/khoảng trắng và che email, điện thoại, tài khoản, OTP/mã xác nhận cùng giá trị query nhạy cảm trong URL. `compare_text` là biểu diễn riêng, tiếp tục chuẩn hóa URL/số thành token.

## Trùng lặp và gom nhóm

- Số mẫu trùng nguyên văn (phần dư sau mẫu đầu của mỗi khóa): **361**.
- Số mẫu trùng sau preprocessing (phần dư): **521**.
- Số nhóm sau liên kết các cặp Jaccard >= 0.80: **2,013**; nhóm lớn nhất: **75** mẫu.
- Nhóm mâu thuẫn nhãn bị cách ly: **4** nhóm / **10** mẫu; không tự sửa nhãn.

### Nhóm lớn cần rà soát

- `group_000063`: 75 mẫu; nhãn=[0]; split=train
- `group_000012`: 68 mẫu; nhãn=[0]; split=train
- `group_000376`: 61 mẫu; nhãn=[0]; split=test
- `group_000092`: 37 mẫu; nhãn=[0]; split=validation
- `group_000006`: 29 mẫu; nhãn=[0]; split=validation
- `group_000022`: 22 mẫu; nhãn=[0]; split=train
- `group_000325`: 20 mẫu; nhãn=[0]; split=train
- `group_000396`: 16 mẫu; nhãn=[0]; split=train
- `group_000077`: 12 mẫu; nhãn=[0]; split=train
- `group_000876`: 12 mẫu; nhãn=[0]; split=validation

### Cặp gần ngưỡng 0.80

Các cặp dưới đây nằm trong khoảng Jaccard 0.75–<0.85 và được lưu để rà soát; `same_group=true` nghĩa là đã được liên kết.

- source_row `84` ↔ `148`; Jaccard `0.849711`; groups `group_000084`/`group_000084`; same_group=`True`.
  - A: `Quy khach da su dung het luu luong cua Viettel++ va tiep tuc truy cap theo goi Mobile Internet dang su dung (neu co). Chi tiet LH 198 ([MONEY]). Tran trong.`
  - B: `Quy khach da dung het luu luong data cua CT Viettel++ va tiep tuc truy cap theo goi Mobile Internet dang su dung (neu co). Chi tiet LH 198 ([MONEY]). Tran trong.`
- source_row `2829` ↔ `2856`; Jaccard `0.849673`; groups `group_002794`/`group_002794`; same_group=`True`.
  - A: `Chào bạn, mình lỡ tay chuyển nhầm [MONEY] vào tài khoản của bạn. Bạn kiểm tra giúp và hoàn lại vào STK [NUMBER] Techcombank nhé, cảm ơn bạn nhiều.`
  - B: `Chào bạn, mình lỡ tay chuyển nhầm [MONEY] vào tài khoản của bạn. Bạn kiểm tra giúp và hoàn lại vào STK [NUMBER] BIDV nhé, cảm ơn bạn nhiều.`
- source_row `911` ↔ `1063`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 50% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `760` ↔ `1024`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `840` ↔ `1063`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 50% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `760` ↔ `1041`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `781` ↔ `1024`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `911` ↔ `1024`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `781` ↔ `1041`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`
- source_row `911` ↔ `1041`; Jaccard `0.849057`; groups `group_000376`/`group_000376`; same_group=`True`.
  - A: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng TRUY CẬP INTERNET trong 15 ngày. CT áp dụng khi nạp`
  - B: `[TB] NẠP THẺ ONLINE - DATA XÀI NGAY! Tặng 20% giá trị tất cả thẻ nạp vào tài khoản viễn thông trong ngày [DATE]. Tiền KM sử dụng truy cập Internet trong 15 ngày. CT áp dụng khi nạp`

### Ví dụ dưới ngưỡng liên kết (0.75 <= Jaccard < 0.80)

Đây chỉ là các ứng viên để rà thủ công về khả năng cùng kịch bản; không được coi là gộp nhầm hay leakage đã xác minh.

- source_row `240` ↔ `241`; Jaccard `0.799296`.
  - A: `[TB] Data thả ga, chỉ với [MONEY]! 1. Soạn FB7 gửi 191: [MONEY]/7 ngày miễn phí data truy cập Facebook và nhắn tin Messenger 2. Soạn 1N gửi 191: [MONEY]/ngày có 5GB, [TIME] gọi ngo`
  - B: `[TB] Data thả ga, chỉ với [MONEY]! 1. Soạn YT7 gửi 191: [MONEY]/7 ngày miễn phí data truy cập YouTube 2. Soạn 1N gửi 191: [MONEY]/ngày có 5GB, [TIME] gọi ngoại mạng, miễn phí 10p/c`
- source_row `2411` ↔ `2764`; Jaccard `0.798742`.
  - A: `Con đang cấp cứu ở bệnh viện sau tai nạn, cần đóng viện phí gấp [MONEY]. Bố/mẹ chuyển vào STK [BANK_ACC] TPBank giúp con, số con bị hỏng rồi ạ.`
  - B: `Con đang cấp cứu ở bệnh viện sau tai nạn, cần đóng viện phí gấp [MONEY]. Bố/mẹ chuyển ngay vào STK [BANK_ACC] MB Bank giúp con, số con bị hỏng rồi.`
- source_row `1715` ↔ `1716`; Jaccard `0.797753`.
  - A: `(TB) Vui Xuân mới - Khuyến mại tới! VinaPhone tặng riêng Quý khách 20% giá trị thẻ nạp HÔM NAY [DATE]. Khuyến mại được sử dụng gọi/nhắn tin trong 15 ngày. Ưu đãi hấp dẫn khi nạp th`
  - B: `(TB) VinaPhone tặng riêng Quý khách 20% giá trị thẻ nạp vào NGÀY MAI [DATE]. Khuyến mại được sử dụng gọi/nhắn tin trong 15 ngày. Ưu đãi hấp dẫn khi nạp thẻ tại https://my.vnpt.com.`
- source_row `400` ↔ `599`; Jaccard `0.796407`.
  - A: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai ngay Ban nhe.`
  - B: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel se HET HAN HOM NAY [DATE]. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai n`
- source_row `431` ↔ `435`; Jaccard `0.796407`.
  - A: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel se HET HAN HOM NAY [DATE]. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai n`
  - B: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai ngay Ban nhe.`
- source_row `435` ↔ `599`; Jaccard `0.796407`.
  - A: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai ngay Ban nhe.`
  - B: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel se HET HAN HOM NAY [DATE]. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai n`
- source_row `400` ↔ `431`; Jaccard `0.796407`.
  - A: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai ngay Ban nhe.`
  - B: `[TB] Dung quen Ban dang co voucher MIEN PHI [MONEY] khi nap dien thoai Viettel se HET HAN HOM NAY [DATE]. Mo app hoac truy cap https://km.vtmoney.vn/314y/uudai2 de su dung uu dai n`
- source_row `818` ↔ `841`; Jaccard `0.795918`.
  - A: `VNeID: Ma OTP [OTP] co hieu luc trong [TIME], su dung de xac thuc cho yeu cau dang ky tai khoan. Vi ly do bao mat, tuyet doi khong duoc cung cap ma OTP nay cho bat ky ai. Tran tron`
  - B: `VNeID: Ma OTP [OTP] co hieu luc trong [TIME], su dung de xac thuc cho yeu cau lay lai mat khau. Vi ly do bao mat, tuyet doi khong duoc cung cap ma OTP nay cho bat ky ai. Tran trong`
- source_row `2743` ↔ `2904`; Jaccard `0.79562`.
  - A: `Để nhận tiền hoàn thuế [MONEY], bạn cần chuyển trước phí xử lý [MONEY] vào STK [NUMBER] (MB Bank) chủ TK THẢO. Sau 15p tiền sẽ về.`
  - B: `Để nhận tiền hoàn thuế [MONEY], bạn cần chuyển trước phí xử lý [MONEY] vào STK [NUMBER] (VPBank) chủ TK NAM. Sau 15p tiền sẽ về.`
- source_row `1300` ↔ `1312`; Jaccard `0.795367`.
  - A: `(TB) CO HOI nhan ngay [MONEY] vao TKC cho thue bao [NUMBER] khi dang ky va gia han thanh cong lien tiep 4 ngay dich vu MeClip. Soan DK PLV8 gui 888 de dang ky va nhan them quyen lo`
  - B: `(TB) TANG NGAY [MONEY] vao TKC cho thue bao [NUMBER] khi dang ky va gia han thanh cong lien tiep 6 ngay dich vu Meclip. Moi soan DK PLV8 gui 888 de dang ky va nhan them quyen loi k`

## Chia tập theo nhóm

- Mục tiêu: train 70%, validation 15%, test 15%; seed cố định `42`; không oversample/tạo mẫu tổng hợp.
- Phương pháp: `randomized_greedy_stratified_group`, 128 lần khởi tạo xác định; nhóm không bị tách. Nếu một lớp có dưới 3 nhóm, không ép lớp đó xuất hiện ở cả 3 tập.
- **train**: 2,090 mẫu, 1,429 nhóm; nhãn 0=1,534, nhãn 1=556; nhóm 1 mẫu=1,203, nhóm nhiều mẫu=226; nhóm lớn nhất=75; trùng dư theo train_text=346.
- **validation**: 447 mẫu, 238 nhóm; nhãn 0=328, nhãn 1=119; nhóm 1 mẫu=179, nhóm nhiều mẫu=59; nhóm lớn nhất=37; trùng dư theo train_text=112.
- **test**: 444 mẫu, 342 nhóm; nhãn 0=325, nhãn 1=119; nhóm 1 mẫu=326, nhóm nhiều mẫu=16; nhóm lớn nhất=61; trùng dư theo train_text=63.
- Kiểm tra group_id giao giữa các tập: **KHÔNG**.
- Trùng exact theo `train_text` giữa các tập: `{"train-validation": 0, "train-test": 0, "validation-test": 0}`.
- Cặp Jaccard >= 0.80 giữa các tập theo `compare_text`: `{"train-validation": 0, "train-test": 0, "validation-test": 0}`.
- Các cặp gần trùng đã được gom trước khi chia; vì vậy một nhóm không bị tách qua train/validation/test.

## File đầu ra và hash

- `model/data/processed/train.csv` — SHA-256 `9461a23fbc7de1b5392b1456706caabfd3cee652b57dc01293f305ac2b5848b5`
- `model/data/processed/validation.csv` — SHA-256 `6fb9419875ebbc1f56b571921809ccef2808095ba1e01edb048a2985d994d574`
- `model/data/processed/test.csv` — SHA-256 `493ebf6214ed57e8d261b6b014adade8e4919cbc2f483f1542299f6a7876868d`
- `model/data/processed/quarantine_conflicts.csv` — SHA-256 `a0ea0bc1199a51907efd0460973052330d4a34c3f173a3c789a88adfc52f9be6`
- Manifest: `model/data/processed/split_manifest.json`
- Các file CSV đầu ra có cột `text`, `label`, `group_id`, `source_row`, `source_url`; `text` là train_text đã chuẩn hóa. `compare_text` không được xuất và không dùng làm đặc trưng.

## Giới hạn còn lại

- Character 5-gram Jaccard không nhận biết mọi biến thể cùng kịch bản; paraphrase, thay đổi thứ tự câu hoặc khác chính tả có thể vẫn lọt qua.
- Các nhóm gần ngưỡng và nhóm lớn cần rà soát thủ công trước khi chốt test; pipeline chưa tuyên bố dữ liệu hoàn toàn không leakage.
- Masking dùng regex bảo thủ để giữ yêu cầu/phủ định và ngữ nghĩa tin nhắn; không thể bảo đảm nhận diện 100% PII. Cần port đúng đặc tả `sms_preprocessing.py` sang Android và kiểm thử parity.
- Chưa train và chưa fit TF-IDF theo đúng phạm vi công việc hiện tại.
