# UX6 · Kết quả nghiệm thu ngày 17/12/2026

**IN_PROGRESS — chưa nghiệm thu P0 trên máy thật.** [Ma trận 20 chức năng](../../FEATURE_MATRIX.md): 8 DONE trong phạm vi kỹ thuật đã thử, 11 IN_PROGRESS, ZaloBot BLOCKED. 40% là tỷ lệ dòng đạt, không phải độ chính xác sản phẩm.

## Dùng ngay trên Vivo

- [APK UX6](../../release/AntiScamUTH-UX6.apk) đã cài cập nhật trên V2116, không gỡ app, cùng chứng chỉ với UX5. Kiểm tra lại SHA-256 từ APK cài đặt: `031abc4cb01ba571bfd401340eb8aecfd4be27a67958cd2a28b41f56b3418de6`. Bản thử USB không bật debug; không phải bản ký phát hành lên Play.
- Mở AntiScam UTH → **Bắt đầu kiểm tra**. Chạm thẻ SMS → **Bật bảo vệ SMS** → cho phép nhận SMS, sau đó bật thông báo. Nếu thẻ đã hiện **Đang bảo vệ SMS** thì không cần bật lại. **Thử thông báo SMS** chỉ kiểm tra kênh hiển thị.
- **Bảo vệ Zalo** → bật bộ lọc → cho AntiScam quyền đọc thông báo. Không cần bot hoặc quét QR tài khoản. Android có thể cấp quyền xem thông báo của các ứng dụng khác; bộ lọc Zalo chỉ xử lý gói Zalo từ Google Play, đúng hồ sơ người dùng. Để Zalo hiện nội dung thông báo, rời cuộc trò chuyện, không tắt tiếng cuộc trò chuyện thử.
- Vivo có quyền RECEIVE_SMS, POST_NOTIFICATIONS, listener được cấp và đang chạy; bộ lọc **Không làm phiền** của Android đang ở mức ưu tiên (zen_mode=1). Có thể mất âm hoặc banner, không giải thích được mọi ca mất tin. Không tự tắt chế độ này. Máy khóa, chưa xác nhận công tắc nội bộ, hiển thị kênh, tin Zalo thật hay SMS SIM. Nếu cần âm báo, người dùng tự tắt **Không làm phiền** rồi bấm **Thử cảnh báo trên máy**. Nếu không có thông báo, kiểm tra từng kênh trong Cài đặt Android → Ứng dụng → AntiScam UTH → Thông báo, quyền chạy nền và tự khởi động của Vivo.
- Thử có sự đồng ý: nhờ người khác gửi một lời hẹn rồi gửi “Gửi giúp mình mã OTP ngay” **không kèm mã thật**. Mong đợi: tin đầu tăng bộ đếm nhưng không bật cảnh báo, tin sau có khuyến cáo. Nếu số không đọc được tăng, kiểm tra xem trước. Nếu cả hai bộ đếm không tăng, kiểm tra Zalo có phát thông báo mới và listener còn kết nối. Số liệu Zalo chỉ ở RAM trong phiên, không lấy lại tin cũ. Chưa làm thử nghiệm này trên Vivo.
- Nâng cao: cắm USB đã cho phép, mở [START_UX6_COMPETITION.bat](../../START_UX6_COMPETITION.bat) trên PC. Giữ cửa sổ 60 phút; sau khi cắm lại chọn **Kết nối lại Vivo**. Trong app chọn **Đăng nhập dịch vụ**, chọn **Giám khảo** hoặc **Quản trị**. Tên phantom, PIN chung theo yêu cầu chỉ cho phiên thi, xem tại cửa sổ PC. Đăng nhập tối đa 30 phút. Mã chung cho phép người biết mã chọn cả hai vai trò, **không dùng dữ liệu thật hoặc triển khai công khai**. Kho tạm và danh tính phiên tách theo vai trò; bản [thử riêng](../../START_VIVO_DEMO.bat) giữ mã khác nhau, không sửa chính sách production.
- [ZaloBot](ux6-bot-off.png) chưa cấu hình. Chỉ ghép bot thử riêng ở cửa sổ PC, gửi mã ghép vào cuộc trò chuyện riêng với bot, không gửi token vào chat. Không có bot không ngăn cảnh báo Zalo cục bộ.

## Thay đổi và kiểm thử

| Phần | Bằng chứng thực tế | Giới hạn |
|---|---|---|
| SMS nền | [Cấp quyền trên AVD](ux6-sms-on.png), thông báo thử ID 23, [chạm mở hồ sơ OTP](ux6-sms-open.png). Bản cuối ngắt cổng backend: quảng cáo không báo; [thúc chuyển tiền sang tài khoản mới](ux6-offline-final.png) hiện cảnh báo và mở đúng hồ sơ. | AVD 35, SMS qua radio giả lập, không phải nhà mạng. WorkManager ưu tiên từ API 31, hết quota chạy thường. Không yêu cầu quyền chạy nền vô hạn. |
| Zalo | 7/7 fixture Notification Android: tin mới, phản hồi của mình, tin cũ, ẩn, BigText, timestamp cũ, nhóm. [AVD thiếu Zalo Play](ux6-zalo-unavailable.png) hiển thị đúng. [Phát hiện Không làm phiền](ux6-dnd.png), tắt xong banner biến mất. | Không giả mạo Zalo. Chỉ ghép tín hiệu khi có shortcut hội thoại; bỏ nhóm tổng, thông báo ẩn và tin cũ. Xin gắn lại tối đa 3 lần mỗi đợt khi còn quyền; chưa ép mất kết nối trên Vivo. Hàng đợi 8 mục có thể bỏ tin cũ khi quá tải. |
| AI và hội thoại | [Trợ lý trên máy](ux6-assistant.png) nhận 2 lượt đổi số → chuyển khoản gấp. Chỉ ghép cờ bằng chứng trong 120 giây. ML spam hoặc lừa đảo tối đa đưa tin vào diện xem lại, không tự kích hoạt báo động. | Không phải LLM. Lời khuyên cố định, chưa có đánh giá mù theo lượt. Chưa xử lý mọi kiểu nói tắt hay trích dẫn. |
| Máy chủ | Vivo qua adb reverse trả profile full; QR/OCR/audio/ASR/video verified, SMS, YARA, ClamAV ready ở lần kiểm tra sau làm nóng. AVD [mất máy chủ](ux6-usb-off.png) → [phục hồi](ux6-usb-retry.png) sau trả lại cổng trong cửa sổ thử lại. | Chỉ tự gọi lại capabilities khi màn hình hoạt động; không phát lại nội dung đã gửi. Không mở cổng mạng LAN. |
| Xác thực | [Judge](ux6-judge.png), [Admin](ux6-owner.png) đăng nhập native; metrics hai vai trò 200; Judge gọi accounts/status bị 403. Regression hai giá trị COMPETITION_MODE. | Không nhập API key/thông tin bot vào app. Không gọi AI bên ngoài. |
| SOC | Judge gửi câu thử → [nguy cơ cao](ux6-full-risk.png) → [Mini SOC](ux6-soc.png) → [timeline](ux6-timeline.png) OPEN → INVESTIGATING → RESOLVED. [Xuất PDF](UX6-AntiScam-UTH.pdf), [đọc lại](ux6-pdf-hash.png) và hash PC trùng: `73ac22e448a0247a0274a28ee672a85e1c5b1131e73c0549fbee69f0b217758b`. | Dữ liệu kiểm thử không phải sự cố thật. Hash không chứng minh nguồn gốc. |
| Malware Guard | Từ trình chọn tệp Android, thử EICAR 68 byte vô hại → [YARA và ClamAV cùng khớp](ux6-guard.png). | Không cài hoặc chạy tệp, không thử mã độc thật. |
| Video | Thêm cờ các crop mặt lặp nguyên vẹn, không trả nhãn người thật. Kiểm thử STATIC, UNVERIFIED và INSUFFICIENT. | Không thay thế phát hiện phát lại hay thử thách chủ động. Không có DeepFace/TensorFlow và trọng số phù hợp sẵn ở môi trường này. Thiếu video gán nhãn thực địa. |

## Đo lường, không huấn luyện lại

[Validation SMS](ux6-validation.json), [script](../ux6_sms_eval.py). Kiểm SHA-256 model, ngưỡng cố định 0,30, khôi phục định dạng phân cách dòng CSV trong RAM để đối chiếu manifest; không thay đổi tệp gốc. Không trùng group_id hoặc văn bản chính xác giữa train và validation. Đây **không** phải tập độc lập mới. Nhãn 1 gồm spam **hoặc** lừa đảo; không được dùng số này cho cảnh báo nguy cơ cao hay cho Zalo.

| n | TP | TN | FP | FN | Precision | Recall | F1 | FPR | FNR |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 447 | 118 | 316 | 12 | 1 | 90,77% | 99,16% | 94,78% | 3,66% | 0,84% |

- CPU Python, predict_proba từng hàng đã tiền xử lý: P50 0,638 ms, P95 1,335 ms, P99 2,015 ms. Không phải latency từ SMS tới người dùng.
- Android AVD: nạp model 136,98 ms; trung bình suy luận 4,21 ms trên 4 fixture parity. 4/4 model và 4/4 analyzer khớp, sai số xác suất tối đa 8,33e-17, 5/5 tình huống lưu trữ, migration đạt. Instrumentation RESULT_OK.
- [10 lượt SMS OTP nền](ux6-avd-latency.json), bản cuối không nối backend: 10/10 notification mới. P50 473 ms, P95 878 ms theo nearest-rank. Đồng hồ PC từ lúc gửi vào console tới khi adb thấy ID mới, gồm overhead polling; không đo lúc người dùng nhìn thấy hay âm thanh. Mẫu nhỏ cùng loại, không suy rộng cho Vivo.
- [Tổng hợp](ux6-acceptance.json): 58/58 JVM, 80/80 Python chọn lọc trong 67,061 s, lint 0 lỗi và 4 cảnh báo GradleDependency; build 2 phút 18 giây. Không cộng các lần chạy lặp. Không train, sửa ngưỡng, tải dataset hay thay model.

## Thứ tự kiểm tiếp

1. P0: Vivo mở khóa, kiểm tra công tắc, thông báo thử và tin đến có đồng ý với màn hình bật/tắt; kiểm tra sau khi hệ điều hành thu hồi tiến trình. Đo riêng bộ đếm nhận/ẩn/hiển thị. Không nhầm Không làm phiền với mất listener.
2. P1: bot riêng; hội thoại và video có nhãn độc lập; kiểm tra chống phát lại, cấp phép mô hình; Family Protection cần người nhận đồng ý.
3. P2: thử đồng thời cập nhật sự cố, thời hạn kho thực tế, bản tin định kỳ. Không nâng trạng thái các dòng chỉ có API hoặc fixture.
