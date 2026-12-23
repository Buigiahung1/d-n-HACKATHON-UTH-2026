# Dữ liệu huấn luyện và cách đọc kết quả

**Không có hội thoại Zalo thật nào đã được xác minh đủ điều kiện huấn luyện trong báo cáo này.** Tin mô phỏng, cuộc gọi sinh, tin tức và thông báo Android thử nghiệm trả lời những câu hỏi khác nhau. Không cộng chúng lại thành số “tin nhắn Zalo đã học”.

## 1. Bản đồ dữ liệu → thành phần ứng dụng

| Nguồn | Phạm vi | Cách dùng | Không dùng để |
|---|---|---|---|
| Kịch bản nội bộ do AI tạo và rà soát | 190 cuộc, 506 lượt | Học tín hiệu H0 trên ngữ cảnh đến lượt hiện tại | Khẳng định hiệu quả ngoài thực tế |
| [VNPhish – Phạm Thế Minh](https://huggingface.co/datasets/wikiepeidia/vnphish-dataset) | Tin đơn tiếng Việt mô phỏng; giữ 1.339 mẫu train | Bộ phụ trợ gợi ý xác minh khi thiếu ngữ cảnh | Xác minh danh tính, tự nâng lên cảnh báo khẩn |
| [adamtc/scam_dialogues](https://huggingface.co/datasets/adamtc/scam_dialogues) | 3.250 cuộc gọi mô phỏng sau lọc | Bảng các tổ hợp hành vi thường gặp; nghiên cứu ngoài nhóm | Dùng kết cục cả cuộc để dự đoán lượt đầu |
| News100 | 100 nguồn tin công khai | Gợi ý chủ đề liên quan | Gán nhãn lừa đảo cho người nhắn hoặc học từ người dùng |
| SMS do người dùng dán | Một tin xử lý cục bộ | Kiểm tra nguy cơ bằng luật và H0 nếu có; phân nhóm chỉ ở hộp thư debug | Tự huấn luyện hoặc đồng bộ hộp thư |

Bảng này mô tả **bản nghiên cứu đầy đủ**. Nhánh GitHub chứa mã, định nghĩa đặc trưng, cấu hình và số liệu tổng hợp, không chứa dữ liệu từng cuộc hay trọng số. Bản build không có tài nguyên mô hình dùng luật cục bộ.

## 2. H0: đánh giá đúng thời điểm nhận tin

Ví dụ tự viết để minh họa, không trích từ tập đo: “Mình vừa đổi số” → “Bạn chuyển giúp mình ngay” → “Đừng gọi lại”. Khi chấm lượt thứ hai, mô hình không được đọc câu thứ ba. Nhãn mô tả **hành động nên làm tại lượt đó**, không phải bản chất của người gửi.

| Nhãn | Ý nghĩa | Gốc | Bổ sung | Tổng |
|---|---|---:|---:|---:|
| U | Thiếu dữ kiện | 33 | 23 | 56 |
| L | Ít dấu hiệu | 102 | 90 | 192 |
| R | Nên xem xét | 82 | 81 | 163 |
| H | Cần can thiệp khẩn | 44 | 51 | 95 |
| **Tổng lượt** | | **261** | **245** | **506** |

- 90 cuộc gốc có 195 tiền tố khác nhau. 100 cuộc bổ sung có 207 tiền tố khác nhau. Có 402 tiền tố khác nhau khi gộp. Tiền tố là đoạn hội thoại từ đầu đến một lượt; số tiền tố không phải số người dùng.
- H0 là bài toán **H so với U/L/R**. Không đánh đồng toàn bộ lớp âm với “an toàn”. [Bộ nạp](../training/baseline/train_ai_review.py) loại cuộc có nhãn X. Lượt sau không được dùng để sửa nhãn của tiền tố trước.
- [Đặc trưng](../training/features.py): 97 đặc trưng hành vi và tương tác, từ tin hiện tại và tối đa ba tin trước. [Danh sách tín hiệu](../training/data/signals.txt) là định nghĩa mẫu, không phải dữ liệu huấn luyện. Hồi quy logistic điều chuẩn L2, cân bằng theo khối lượng lớp trên tiền tố. H1/H2 thuộc nghiên cứu, không kích hoạt trong app.
- [Giao thức](../training/protocol.json): thử C ∈ {0,15; 0,6; 2,0} và các ngưỡng từ −0,5 đến 2,0 cách nhau 0,5. Chọn bằng vòng trong trên train, ưu tiên F1 dưới mục tiêu FPR của H0 3%. Nếu không khả thi, ưu tiên FPR thấp hơn. Đây là mục tiêu chọn cấu hình, **không phải cam kết đạt 3%**.

### Tách nhóm và chống rò rỉ

Mỗi vòng ngoài giữ 18 cuộc gốc để đo, học từ 72 cuộc gốc và 80 cuộc bổ sung thuộc các họ khác. 20 cuộc bổ sung cùng họ với phần giữ ngoài không được đưa vào huấn luyện vòng đó. Chỉ 261 lượt gốc được chấm ngoài fold (OOF), mỗi lượt một dự đoán.

| Fold | Hai họ giữ ngoài |
|---|---|
| 0 | authority, gift |
| 1 | bait, loan |
| 2 | booking, prize |
| 3 | delivery, supplier |
| 4 | electric, tuition |

[Kiểm tra đầu vào](../training/inputs.py) ràng buộc mã cuộc, họ, seed và nguồn; kiểm tra trùng câu, trùng tiền tố, nhãn xung đột và Jaccard trên bộ ba ký tự. Báo cáo gốc ghi 167.863 cặp so sánh chéo fold, Jaccard lớn nhất 0,545455 (ngưỡng loại 0,80). Đây không phải bằng chứng loại hết trùng ý nghĩa. Một bộ hồi quy riêng có độ tương tự với train tới 0,844444. Các bộ dev, paired_qa, audit12, check, challenge, extra, frozen đã được xem, **không còn là test độc lập mới**.

## 3. Từng nguồn bổ trợ và quyền sử dụng

**VNPhish** · revision `06412ab3d6104d70eca6a692526ca57ec113a3f3` · [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). [Pipeline tin đơn](../studies/external/train_intent.py) chỉ học nhãn train; đối chiếu mã mẫu và văn bản chuẩn hóa với validation/test để loại liên quan, không dùng nhãn hai tập đó để chọn ngưỡng. Loại 66 mẫu liên quan partition khác và 253 dương chưa đạt mức cao. Còn 1.339 mẫu, 79 nhóm, 5 vòng ngoài và 4 vòng trong. Đã chuẩn hóa, lọc và trích đặc trưng. FPR ngoài nhóm 5,18% vượt mục tiêu 3%. Cần ghi công, chỉ rõ thay đổi và làm rõ quyền phân phối; không suy từ miễn phí ra được phép thương mại.

**adamtc/scam_dialogues** · revision `123b204a85b280439da8c1901b0703cec0fe3b0b` · [Apache-2.0](Apache-2.0.txt). 3.840 cuộc gọi sinh tiếng Việt; loại 107 cuộc quá ngắn/khó xác định vai, 483 gần trùng theo Jaccard bộ ba từ ≥0,75. Giữ 1.535 dương và 1.715 âm. Vai người gọi suy theo quy ước nên có thể sai. Bốn nhóm giữ ngoài theo chủ đề cho F1 từ 0,5823 đến 0,9553. Bộ phân loại cả cuộc chỉ dùng nghiên cứu. Trong bản đầy đủ, bảng hỗ trợ đếm tổ hợp trên 3.250 cuộc và 190 kịch bản nội bộ, không dùng nhãn kết cục. Tổ hợp hiếm một mình không phát cảnh báo. Kiểm tra lại ghi công, NOTICE và quyền đầu vào trước khi phân phối.

**News100** · Sáu vòng theo ngày đăng, không phát hiện ID chéo train/eval trong cùng vòng. Trong 81 bài được chấm, đúng chủ đề ở vị trí đầu 23 bài, trong ba vị trí đầu 33 bài, 21 bài thuộc chủ đề mới. Không dùng ngày bài báo thay cho thời gian hội thoại. Đây là nghiên cứu chủ đề, khác luồng tải mục [Cảnh báo tội phạm](https://www.bocongan.gov.vn/chuyen-muc/canh-bao-toi-pham-1750063351). Trang công khai không tự cấp quyền tái phân phối.

## 4. Kết quả đã lưu, không phải đo trực tiếp trên Vivo

[Số đếm và chỉ số chi tiết theo nhóm](metrics.json) được tính từ bảng dự đoán và báo cáo đã khóa của pipeline 1.2 dùng trong bản R4 đầy đủ. Không gộp kết quả theo lượt, tin và cuộc.

| Phép đo | N | TP / FP / FN / TN | Precision | Recall | F1 | FPR | FNR |
|---|---:|---|---:|---:|---:|---:|---:|
| H0 OOF · lượt | 261 | 31 / 7 / 13 / 210 | 81,58% | 70,45% | 75,61% | 3,23% | 29,55% |
| VNPhish OOF · tin | 1.339 | 474 / 24 / 402 / 439 | 95,18% | 54,11% | 69,00% | 5,18% | 45,89% |
| Cuộc gọi OOF · cuộc | 3.250 | 1.063 / 161 / 472 / 1.554 | 86,85% | 69,25% | 77,06% | 9,39% | 30,75% |
| VNPhish validation · tin | 219 | 80 / 5 / 67 / 67 | 94,12% | 54,42% | 68,97% | 6,94% | 45,58% |
| VNPhish test · tin | 220 | 103 / 9 / 51 / 57 | 91,96% | 66,88% | 77,44% | 13,64% | 33,12% |

Hai dòng cuối tính cả nhắc nhẹ lẫn cảnh báo khẩn (H/S). Trong 154 tin thuộc ba nhóm kịch bản rủi ro của test, 103 được nhắc, 51 bị bỏ sót. Trong 66 tin lành, 9 bị nhắc nhầm. Riêng nhóm giả mạo qua Zalo: 7/22 validation và 24/35 test được nhắc. Spam không tự tính là lừa đảo. FPR = FP/(FP+TN), FNR = FN/(TP+FN). Các mẫu cùng khuôn có thể phụ thuộc nhau. Không dùng chỉ số này làm xác suất một người lừa đảo.

## 5. Tái lập có điều kiện

Môi trường lịch sử: Python 3.12.16, NumPy 2.3.5, scikit-learn 1.8.0. Chạy từ root trong môi trường riêng. Không tải lại dữ liệu tự động. [Manifest](training-manifest.json) chỉ lưu thống kê, cấu hình và SHA-256; không có văn bản gốc.

| Đầu vào riêng cần có | Dạng dữ liệu |
|---|---|
| `training/baseline/cards.json` | Danh sách cuộc, mã, nguồn, họ, seed, fold, các lượt đến |
| `training/baseline/review.csv` | id, turn, incoming, decision, note; nhãn AI_ONLY khớp thẻ |
| `training/data/extra.psv` | Mỗi dòng: họ, chuỗi nhãn và các lượt, phân cách bằng ký tự ống |
| `training/data/check.psv` | Kịch bản hồi quy sau khi khóa trọng số, không dùng học |
| `private/vnphish/vn-{train,validation,test}.jsonl` | Ba tệp đúng revision được cấp phép; kiểm tra băm trong mã |

```bash
python -m pip install -r training/requirements.txt
python training/inputs.py
python training/run.py --out runs/h0-001
python training/postfit.py runs/h0-001 runs/export-001
python studies/external/train_intent.py private/vnphish runs/intent-001
```

Chọn thư mục đầu ra mới cho mỗi lần. Không bỏ kiểm tra hash để ép chạy. Lệnh postfit tạo cả lỗi có tiền tố và dữ liệu dẫn xuất, chỉ lưu riêng. Không tự chép trọng số vào Android. Nhánh này không cung cấp bộ tạo News100 hoặc toàn bộ quy trình dựng bảng hỗ trợ, không đủ để tái tạo nguyên APK R4 từ nguồn công khai.

**Bước tiếp theo:** chỉ dùng hội thoại mới có quyền, đã khử định danh và có thời gian gốc. [Công cụ kiểm tra cuốn chiếu](../training/walk_forward.py) không tự triển khai model. Giữ trọn cuộc, nguồn và họ gần trùng trong một partition; train cũ nhất, validation tiếp sau, test muộn nhất chưa xem. Chốt tiêu chí trước khi mở test cuối. Hiện chưa đo được hiệu quả trên một nhóm người dùng Zalo thật độc lập.
