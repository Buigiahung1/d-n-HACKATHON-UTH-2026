# AntiScam UTH 3.0 · Bàn giao mã nguồn V8 cho ChatGPT

**Phạm vi:** ảnh chụp mã nguồn đang làm việc tại ổ E, ngày 17/12/2026. Đây không phải gói demo chạy ngay. Quá trình đóng gói chỉ đọc tệp, không huấn luyện, không chạy bộ test ứng dụng, không thay model. Các số liệu là kết quả **đã ghi nhận** của phiên V8, không phải phép đo mới.

## Bắt đầu phiên tiếp theo

1. Giải nén vào thư mục mới. Dùng thư mục chứa tài liệu này làm root. Kiểm tra [SHA-256 từng tệp](SOURCE_SHA256SUMS.txt) nếu cần; danh sách không tự băm chính nó.
2. Đọc [AGENTS](AGENTS.md), **đầu** [NEXT_TASK](NEXT_TASK.md), [PROGRESS](PROGRESS.md), [KNOWN_ISSUES](KNOWN_ISSUES.md) và [OVERNIGHT_REPORT](OVERNIGHT_REPORT.md). Mốc V8 ở trên thay các trạng thái lịch sử bên dưới. [Kết luận nghiên cứu](research/PRODUCT-V8.md) và [manifest](MODEL_MANIFEST.json) đủ để phân tích kết quả khi không có model lớn. Chỉ xem thêm [kế hoạch](MASTER_PLAN.md) và diff liên quan khi cần. Không audit lại, không tự nâng cấp.
3. Giữ API v1, phân quyền phía máy chủ, rate limit và chính sách USER. Admin/Judge miễn phí trong cả hai chế độ; Judge không phải Admin. Không yêu cầu nhập khóa API hoặc token sử dụng trong app. Chỉ AI local; không gọi AI trả phí, không mở URL đầu vào. Không lưu PII, không suy người lừa đảo chỉ từ spam hay đồ thị. Không gửi tin nhắn thật nếu chưa được phép.
4. Không dùng test để chọn ngưỡng, không tự tạo dữ liệu nghiên cứu. Không tải lại dataset, thiết lập lại SDK hoặc ghi đè checkpoint tốt. Dữ liệu lớn và cache chỉ trên E. Không xóa bản ổ C, không push/merge. Nếu có yêu cầu thay đổi mới, dùng [hướng dẫn demo](DEMO_GUIDE.md), kiểm thử đích và ghi rõ kết quả nào chưa chạy.

## Bản đồ nguồn

| Khu vực | Điểm vào |
|---|---|
| AI và SMS | [model](model/), [huấn luyện](model/train_group_cv.py), [voice](api/voice.py), [quality](api/quality.py), [video](api/video.py), [thực nghiệm V7](research/routed_v7.py), [đánh giá ghép cặp](research/selective_v8.py) |
| Android, iOS | [app](app/), [Gradle](build.gradle.kts), [cài Android](research/android_install.py), [iOS](ios/), [Xcode](ios-device/) |
| Web / Mini SOC | [SOC và PDF](api/soc.html), [web Python](web_python/), [preview](kim-preview/), [frontend tích hợp](zalo-integration/AntiScamUTH-Zalo/apps/frontend/) |
| Backend / bot | [API](api/secure.py), [ngữ cảnh](api/campaign.py), [đồ thị](api/intelligence.py), [vault](api/vault.py), [Zalo v2](api/zalo_v2.py), [Go](zalo-integration/AntiScamUTH-Zalo/go/), [workers](zalo-integration/AntiScamUTH-Zalo/workers/) |
| Đo lường | [A/B](research/survey.md), [chấm mù](research/blind_workbooks.py), [thử tải](research/webhook-followup.md), [kết quả theo lượt](research/social-v8.json), [trạng thái nghiên cứu](research/) |

## Kết quả và giới hạn cần nhớ

- Audio V6 → V7 trên 935 clip/39 ID giữ riêng **cùng miền**: AUC 0,9441 → 0,9621; 20 dB 0,7709 → 0,8157. Lọc chất lượng đơn lẻ không giảm lỗi ở 20 dB. [Phân tích](research/SELECTIVE-V8.md).
- [Pilot SWAN-DF](research/swan-v8.json) chỉ ba cặp phụ thuộc, chín track âm thanh duy nhất; AUC V7 0,3333, báo nhầm cả sáu âm thật. Video phát hiện 2/12 giả, sáu clip thật đều bị từ chối; không có FPR/AUC video. Giữ nguyên model mặc định, không dùng lại tập này làm test mới.
- V8 đã ghi nhận API 50 + research 43 test Python, Android 23 test đạt. Go có 7 hồi quy đích với khóa fixture; chưa phải toàn bộ Go với DPAPI. P95 53,40 ms là ứng viên thử nghiệm trên 300 yêu cầu hai worker, không phải SLA thực tế.
- Chưa có dữ liệu A/B của 100 người hoặc 200 hội thoại đã đồng thuận. Chưa nghiệm thu điện thoại/SIM, Zalo live, máy thứ hai, độ trễ production hoặc khái quát hóa ngoài miền. Không biến fixture thành số liệu thật.

## Cách sử dụng gói nguồn

- Mã và test giữ nguyên. Có [khóa thư viện Python 3.11](research/requirements-win311.lock), [Go modules](zalo-integration/AntiScamUTH-Zalo/go/go.mod) và go.sum, [Node lock](zalo-integration/AntiScamUTH-Zalo/workers/zalo/zalo-js/package-lock.json), Gradle Wrapper và cấu hình build. Không có môi trường cài sẵn. Máy gốc dùng JDK 17 và Android SDK 35. Nếu cần build trên máy mới, đặt ANDROID_HOME hoặc tạo local.properties riêng trỏ tới SDK hợp lệ.
- Không có thông tin đăng nhập thật. Chỉ giữ .env.example làm mẫu cấu hình trống cho trường bí mật; biến Zalo thuộc backend. Không nhầm chuỗi mô phỏng của unit test, tên biến token hoặc nhãn giao diện với khóa sử dụng được. Đường dẫn hồ sơ Windows và mật khẩu minh họa trong các bản sao Markdown đã được làm sạch.
- Không có APK, release, SDK, bộ công cụ cài đặt, cache, DB runtime, tệp xác thực, dữ liệu huấn luyện hoặc model lớn. Các đường dẫn tới chúng trong báo cáo, script, lock và manifest lịch sử vẫn dành cho máy gốc. Bằng chứng thống kê JSON/Markdown, log nghiên cứu ngoài cache, biểu đồ và tài liệu vẫn có. Không dùng manifest lịch sử làm bảng băm của gói này.
- [MODEL_MANIFEST.json](MODEL_MANIFEST.json) chỉ rõ tệp có trong ZIP và tệp cần nguồn gốc được phép. V6/V7 không có hai checkpoint phục vụ riêng. Chỉ dùng bản gốc đáng tin, đối chiếu SHA-256 trước khi nạp. Không tự động unpickle, gọi mạng hay chạy launcher khi chỉ cần phân tích mã. Lệnh kiểm tra toàn hệ thống ở workspace đầy đủ cần các thành phần đã chủ ý loại bỏ.
