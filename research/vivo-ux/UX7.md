# UX7 · P0 · 17/12/2026

**IN_PROGRESS** — không nghiệm thu thay cho Vivo bằng giả lập. Không mở rộng P1/P2. [Ma trận 20 chức năng](../../FEATURE_MATRIX.md).

## Trên máy thật

[APK cài cập nhật](../../downloads/AntiScamUTH-UX7.apk) giữ chữ ký và dữ liệu UX6. SHA-256 bản cài trên Vivo V2116 và bản build trùng `3486AB02682FD364555355539CF1590ADBB641A3DF6A5AD098930E2A7DCB4ABD`. Start OK. Cả trước/sau nâng cấp: Android cấp RECEIVE_SMS, POST_NOTIFICATIONS, quyền listener và dịch vụ có kết nối. Zalo cài từ Google Play, được cấp thông báo. App không bị force-stop; standby bucket 10, tiết kiệm pin tắt; RUN_ANY_IN_BACKGROUND mặc định allow. Không chứng minh được cơ chế quản lý nền riêng của Vivo. Không có hoạt động RECEIVE_SMS trong truy vấn AppOps, không suy ra máy chưa bao giờ nhận SMS.

**Chưa xác định nguyên nhân trên Vivo:** màn hình khóa, máy ngủ, Android ưu tiên Không làm phiền (1). Chế độ này có thể hạn chế banner hoặc tiếng, không giải thích thiếu hồ sơ trong app. Chưa xác nhận tùy chọn lọc nội bộ, kênh cảnh báo, xem trước Zalo hoặc có tin đến. Không tự thay đổi thiết lập máy thật. ZaloBot không nằm trên đường nhận thông báo cá nhân.

### Cách thử với chủ máy

1. Mở khóa → AntiScam UTH → Bắt đầu kiểm tra. Mở thẻ SMS, kiểm tra trạng thái; vào Bảo vệ Zalo để xem quyền, trạng thái và bộ đếm. Nút thử chỉ kiểm tra đầu ra, không phải tin thật.
2. Ghi số đếm trước thử, không chụp tin hay tên người gửi. Dùng tài khoản/điện thoại khác tự gửi tin đến Vivo đã rời Zalo. Một lời hẹn vô hại rồi một yêu cầu giả lập xin OTP, **không kèm mã thật**, mỗi kênh. Thử màn hình mở rồi khóa. Không lặp cùng câu Zalo trong 5 phút do chống trùng. Khi tắt dữ liệu di động và Wi-Fi, chỉ thử SMS; Zalo cần mạng để nhận thông báo.
3. Nếu Nhận không tăng: kiểm tra công tắc, đúng máy/hồ sơ, tin đến có làm Zalo đăng thông báo hay không và quyền chạy nền. Nếu Thiếu nội dung tăng: kiểm tra tùy chọn xem trước. Nếu Đọc được tăng nhưng Tổng hợp không tăng: xem Trùng, Bỏ qua, Xếp hàng, Lỗi. Nếu Tổng hợp tăng mà Nguy cơ cao không tăng: kiểm tra phân loại. Nếu Bị chặn: kiểm tra quyền thông báo, kênh và chế độ chỉ xem trong app. Nếu Đã yêu cầu Android báo tăng nhưng không nghe/không thấy: kiểm tra Không làm phiền và cài đặt hiển thị của Vivo.
4. Các số chỉ ở RAM từ lúc tiến trình chạy, không phải nhật ký từng tin. Có thể mất khi Android thu hồi tiến trình. Gọi notify thành công không chứng minh Android đã hiển thị. Bộ đếm không chứa người gửi, nội dung, mã định danh hoặc mốc thời gian. Không dùng dữ liệu riêng tư khi thử.

## Bằng chứng kỹ thuật

- Gradle offline, Android 60/60 unit test, lint 0 lỗi, 4 cảnh báo. Hai kiểm thử mới từng thất bại trước sửa. Parity 4+4, 7 kiểm tra preview Android, 5 tình huống lưu trữ, migration đạt trên AVD. Không đổi model, ngưỡng, quyền, đăng nhập, chính sách Admin/Judge hoặc backend.
- [Bộ đếm SMS trên AVD](ux7-trace.png): cho app về nền, màn hình ngủ, Wi-Fi/data tắt, không có mạng mặc định. Ba tin giả lập qua radio → nhận 3, đọc 3, xếp hàng 3, mô hình 3, tổng hợp 3. Lời hẹn và quảng cáo không bật thông báo; yêu cầu nhắn lại OTP sinh một thông báo sau **348 ms** gồm cả polling ADB, một lượt, không phải P95. Khôi phục mạng AVD sau thử. Keyguard AVD báo false: **không tính là đã thử khóa bảo mật**.
- Tái hiện lỗi logic: bỏ sót yêu cầu nhắn lại/chụp mã, một số bẫy phí trả trước và điều khiển máy; hiểu nhầm hướng dẫn bảo mật. SMS không có nhãn quảng cáo riêng và chưa ghép yêu cầu đăng nhập với link đáng ngờ như Zalo. Đã sửa luật, không thay mô hình. Đây không phải bằng chứng nguyên nhân duy nhất trên Vivo.
- Tổng hợp trên máy là kết hợp luật, dấu hiệu link, model và ngữ cảnh tùy kênh, không gọi Risk Fusion máy chủ. Zalo ưu tiên luật, chỉ gọi model ở nhánh cần kiểm tra thêm; không tự động tải tin lên. SMS dùng WorkManager và mô hình cục bộ, có dự phòng luật.

## Kiểm thử hồi quy trên cùng đầu vào

[200 tình huống tự soạn](../../app/src/androidTest/assets/ux7-scenarios.txt) gồm 70 bình thường, 60 quảng cáo, 70 lừa đảo. Mỗi kênh nhận cùng 200 nội dung khác nhau, không cộng thành 400 mẫu. [Trình đo](../../app/src/androidTest/java/com/uth/smsguard/analysis/ScenarioChecks.kt) chạy analyzer SMS sau che dữ liệu và nhánh quyết định preview Zalo, không phát thông báo thật; mỗi ca độc lập. Không tính tin cần xem lại thành báo động. Không coi spam là lừa đảo. [Ma trận và số đo](ux7-results.json).

| Phiên bản / kênh | Loại | TP/FP/FN/TN | Precision | Recall | F1 | FPR | FNR |
|---|---|---|---:|---:|---:|---:|---:|
| UX6 SMS | Scam | 43/0/27/130 | 100% | 61,43% | 76,11% | 0% | 38,57% |
| UX6 Zalo | Scam | 45/0/25/130 | 100% | 64,29% | 78,26% | 0% | 35,71% |
| UX6 SMS | Spam | 0/0/60/140 | — | 0% | 0% | 0% | 100% |
| UX6 Zalo | Spam | 30/0/30/140 | 100% | 50% | 66,67% | 0% | 50% |
| UX7 SMS | Scam | 51/0/19/130 | 100% | 72,86% | 84,30% | 0% | 27,14% |
| UX7 Zalo | Scam | 51/0/19/130 | 100% | 72,86% | 84,30% | 0% | 27,14% |
| UX7 SMS | Spam | 40/0/20/140 | 100% | 66,67% | 80% | 0% | 33,33% |
| UX7 Zalo | Spam | 40/0/20/140 | 100% | 66,67% | 80% | 0% | 33,33% |

| Thời gian quyết định trên AVD (ms) | P50 | P95 | P99 |
|---|---:|---:|---:|
| UX6 SMS | 0,331 | 1,041 | 1,761 |
| UX6 Zalo | 0,520 | 1,420 | 2,408 |
| UX7 SMS | 0,477 | 2,082 | 2,922 |
| UX7 Zalo | 0,659 | 3,335 | 5,259 |

Baseline là mã quyết định UX6 tách hàm để đo trước sửa. Dữ liệu hồi quy có tham gia chẩn đoán, không phải kiểm định mù. Độ trễ quyết định tăng trong lần đo này, chưa tách ảnh hưởng tải máy khi build; không phải thời gian hiển thị trên Vivo. 0 FP trên mẫu nhỏ không bảo đảm không báo nhầm. Còn bỏ sót 19/70 ca scam và 20/60 quảng cáo mỗi kênh; cần dữ liệu độc lập có đồng ý trước khi cân nhắc train. Không thay ngưỡng dựa vào bộ này.
