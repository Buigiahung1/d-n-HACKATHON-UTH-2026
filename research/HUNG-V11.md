# V11 · Kiểm tra điều kiện kết luận và đánh đổi khi nghe hết clip

## Bổ sung · Hợp nhất tin nhắn, liên kết và hình ảnh

DONE 34/34 test đích (4 mới trong [test_fusion_v11](../api/test_fusion_v11.py), cùng test_v2, test_context, test_multimodal, test_intelligence, test_local_flow, test_secure, test_channels). Không cộng lại vào tổng tích hợp. [Phân tích](../api/server.py) và [ngữ cảnh](../api/campaign.py) không còn coi từ trong tên miền/đường dẫn là lệnh chuyển tiền, không mở URL, tách ngày khỏi ngay và bỏ đổi số bị phủ định. Liên kết chưa kiểm chứng chuyển REVIEW thay vì coi là an toàn. [Ảnh](../api/media.py) chấm QR và OCR riêng, không ghép mảnh chữ thành yêu cầu OTP, giữ cảnh báo mạnh hơn. Không đổi hợp đồng v1.

IN_PROGRESS báo nhầm: thử 8 câu tự soạn UTF-8 không phải test mù (hẹn, lịch học, chuyển khoản thông thường, nhắc bảo mật, biên nhận, phủ định đổi số, lời chúc), 7 REVIEW có tín hiệu spam (4 chỉ spam, 2 thêm biên nhận, 1 thêm chuyển khoản), 1 LOW_RISK, 0 HIGH_RISK. Không sửa ngưỡng hoặc xóa cảnh báo để làm đẹp chỉ số. Tín hiệu tin rác không đủ kết luận lừa đảo; vẫn cần đánh giá độc lập mức làm phiền và độ chính xác. Không chấm lại kịch bản đã khóa.

**DONE kiểm thử cục bộ; BLOCKED kiểm định ngoài.** Không đổi trọng số, ngưỡng, khóa cũ, API v1 hoặc chính sách xử lý giao dịch. Không huấn luyện/tải dữ liệu. Không có thư mục holdout độc lập được cấu hình tại E:/UTH-Holdout khi kiểm tra; không dùng lại LA hay mở VN eval. Không nhận diện danh tính.

## Bản vá đã kiểm chứng

- [Âm thanh](../api/voice.py): kiểm số frame, hữu hạn và biên độ từng kênh trước khi trộn. Hai kênh vượt biên ngược dấu trước đây có thể triệt tiêu để qua kiểm tra. Đường gọi trực tiếp cũng từ chối mảng nhiều chiều và NaN. Không thay LFCC hay cách cho điểm clip hợp lệ.
- [Video](../api/video.py): lỗi tạo session/chạy ONNX trả thiếu dữ liệu, không đưa nội dung ngoại lệ vào phản hồi. Kiểm chính xác một tensor điểm thực hữu hạn dạng N×1 như model local, trong [0,1], thay vì làm phẳng đầu ra tùy ý. Đầu ra sai không có medianSpoof.
- [Công cụ đánh giá](paired_audio_v9.py) thêm tỷ lệ bao phủ riêng hai lớp và lỗi trong số có kết luận; trả null nếu mẫu số bằng 0. [Test media](../api/test_media_v11.py) và [test mẫu số](test_paired_v11.py). 25/25 đạt, bao gồm 6 test mới, decoder và ONNX thật. Lệnh từ root:

    .venv/Scripts/python.exe -B -m unittest api.test_media_v11 research.test_paired_v11 api.test_media_v9 research.test_paired_audio_v9 api.test_uncertainty api.test_guards

## Chính sách ứng dụng, không phải so sánh mô hình nghiên cứu V6/V7

[Mã](paired_policy_v11.py) · [Kết quả tổng hợp](paired-policy-v11.json). Đối chiếu hash protocol và manifest PCM với [V8](SELECTIVE-V8.md): 935 đoạn VoiceSpoof-VN cm.dev đã xem, 39 ID, 128 giả/807 thật. Phân tích lại cùng clip với cặp LFCC đã khóa, không ASR. So chính sách cửa sổ đầu với hai cách sử dụng các cửa sổ của V9/V10; V10 không có thuật toán âm học riêng. Đây không phải test mù hay kiểm chứng ngoài corpus.

| Quy tắc âm học | Phát hiện / 128 giả | Cảnh báo / 807 thật | Bao phủ | Lỗi trên phần có kết luận |
|---|---:|---:|---:|---:|
| Cửa sổ đầu (mốc V8) | 85 | 72 | 77,11% | 10,96% |
| Đồng thuận toàn clip | 83 | 70 | 74,87% | 10,71% |
| Chuyển xem xét nếu có đoạn đủ điều kiện cảnh báo | 86 | 74 | 75,61% | 11,17% |

Chuyển xem xét không phải kết luận giả. So với cửa sổ đầu, phát hiện thêm 1 clip giả nhưng chuyển nhầm thêm 2 clip thật. CI95 bootstrap ghép cặp theo ID (2.000 lượt) cho chênh lệch phát hiện [0; +3,30] điểm phần trăm, và chuyển nhầm [0; +1,29]. Không đủ bằng chứng khẳng định cải thiện. 179 clip có nhiều cửa sổ, 20 ID: phát hiện 29→30/36, chuyển nhầm 25→27/143. Cửa sổ cuối có thể chồng lấp; không tính chúng là mẫu độc lập.

P50/95/99 phần âm học 7,54/22,06/42,79 ms, nhóm nhiều cửa sổ 17,85/43,41/51,73 ms. Không gồm đọc tệp, giải mã, ASR, HTTP hoặc webhook. Có 145 clip hai model bất đồng và 1 clip mâu thuẫn theo thời gian. Không nới tiêu chí để tăng bao phủ. Tệp kết quả chỉ tạo mới, không chứa nội dung âm thanh hay ID cá nhân.
