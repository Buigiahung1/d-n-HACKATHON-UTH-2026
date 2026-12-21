# AntiScam UTH · Zalo S6 cho Android

**PhanTom UTH · Hackathon UTH 2026** · Bản thử nghiệm cho Android 8.0 trở lên.

AntiScam UTH hỗ trợ người dùng nhận ra yêu cầu đáng ngờ trước khi gửi mã xác thực, mở liên kết hoặc chuyển tiền. Bản **Zalo S6** xử lý phần nội dung xem trước mà Android cung cấp cho thông báo Zalo mới. Khi luật phát hiện dấu hiệu đủ mạnh, app đề nghị dừng và xác minh qua kênh tin cậy. App không truy cập lịch sử Zalo và không kết luận một người là kẻ lừa đảo.

| Phần dự án | Phạm vi trên nhánh này | Bắt đầu ở đâu |
|---|---|---|
| **Zalo S6** | Mô-đun Android Kotlin/Compose độc lập, có APK debug cài song song. Không cần backend, đăng nhập, API trả phí hay token. | Hướng dẫn bên dưới. |
| **Android UX7** | Bản tích hợp đã công bố được giữ nguyên ở gốc: kiểm tra SMS/nội dung, cảnh báo, chia sẻ và các luồng nâng cao. | [Hướng dẫn UX7](../README.md#1-cài-đặt-trên-điện-thoại) · [Ma trận 20 chức năng](../FEATURE_MATRIX.md). |
| **Backend/Mini SOC** | Các mô-đun của bản tích hợp cũ, không nằm trong APK S6. Tình trạng nghiệm thu khác nhau tùy chức năng. | [Demo UX7/FULL](../DEMO_GUIDE.md) · [Hợp đồng API](../API_CONTRACT.md). |

## 1. Cài và dùng S6

1. Mở [APK debug S6](downloads/AntiScamUTH-Zalo-S6.step6-debug.apk) trên GitHub và chọn tải tệp gốc. Đối chiếu [SHA-256](downloads/SHA256SUMS.txt). Đây là bản ký debug để thử nội bộ, không phải bản phát hành Google Play.
2. Cài **AntiScam Zalo • AI S6**. Mã ứng dụng `com.uth.smsguard.zalorealtime.step6` khác UX7 và các bản thử trước. Không cần gỡ bản cũ. Chỉ bật một bản bảo vệ Zalo khi đo để tránh nhận hai cảnh báo.
3. Trong **Bảo vệ**, chọn **Bật bảo vệ**, rồi cấp quyền đọc thông báo cho **Bảo vệ Zalo • AI S6** trong Cài đặt Android. Quay lại app và cho phép phát thông báo khi được hỏi. Ưu tiên chỉ cấp quyền trên thiết bị thử và tự thu hồi khi xong.
4. Bấm **Thử cảnh báo** để kiểm tra quyền phát và kênh thông báo. Đây chỉ là thông báo thử, **không** kiểm tra khả năng nhận preview hoặc suy luận.
5. Nếu muốn thử H0, vào **Cài đặt → Kiểm tra hoạt động → Bật AI thử** và đợi thấy trạng thái đã nạp. Kết quả AI chỉ xuất hiện trong app dưới dạng gợi ý xác minh. Kết quả này không tự phát cảnh báo khẩn. **Lịch sử** chỉ giữ loại cảnh báo đã gửi Android trong bộ nhớ phiên.
6. Kết thúc bằng **Tắt AI thử và xóa phiên**, **Xóa lịch sử**, hoặc **Tắt bảo vệ**; thu hồi quyền đọc thông báo nếu không tiếp tục thử. Tắt S6 không thay quyền hay dữ liệu của UX7.

### Tự kiểm bằng tin giả lập có đồng ý

| Ca thử | Cách quan sát/kỳ vọng |
|---|---|
| Tin sinh hoạt hoặc lời nhắc không chia sẻ OTP | Không phát cảnh báo khẩn. Không dùng OTP thật, thông tin tài khoản hoặc dữ liệu người ngoài. |
| Một yêu cầu gửi mã xác thực giả lập | Nếu Android cung cấp preview có nội dung, luật có thể cảnh báo; kiểm tra bộ đếm đã nhận, đã xét và đã gửi. |
| Chuỗi đổi nơi nhận → nhờ chuyển tiền → cản gọi xác minh | Gửi trong cùng cuộc/thực thể thử, trong cửa sổ hai phút. Kiểm tra số lượt đủ khóa ghép. Nếu Android thiếu định danh ổn định, app chỉ chấm từng tin. |
| Ẩn preview hoặc thu hồi quyền phát | Không suy ra tin an toàn. Theo dõi trạng thái thiếu nội dung/thiếu quyền và phân biệt quyết định khẩn với lệnh phát đã được Android nhận. |

Hai bên tham gia thử phải đồng ý. Để Zalo chạy nền trên máy nhận; không dùng nội dung thật để quay hoặc chia sẻ minh chứng.

## 2. Luồng xử lý và giới hạn quyền riêng tư

1. [Listener Android](app/src/main/java/com/uth/smsguard/platform/inbox/ZaloListener.kt) lọc package Zalo, quyền, tuổi thông báo và bản cập nhật trùng. Không dùng tên hiển thị để nối cuộc.
2. [Luật ngữ cảnh](app/src/main/java/com/uth/smsguard/platform/inbox/ZaloContextPolicy.kt) và [kiểm tra cấu trúc URL](app/src/main/java/com/uth/smsguard/kim/LinkInspector.kt) làm việc tại máy; không mở URL đầu vào. Luật là đường duy nhất phát cảnh báo khẩn cho tin đến.
3. [H0](app/src/main/java/com/uth/smsguard/platform/inbox/LearnedRisk.kt) đọc trọng số cục bộ sau khi người dùng bật thử. Tối đa ba lượt trước cùng khóa ổn định được biểu diễn bằng tín hiệu số, không phải chuỗi tin. [Chủ đề News100](app/src/main/java/com/uth/smsguard/platform/inbox/NewsTopics.kt) chỉ để tham khảo; không quyết định thông báo.
4. App không khai báo `INTERNET`, không xin SMS/token và không lưu nội dung preview xuống đĩa. Thông báo cảnh báo chỉ chứa lời khuyên cố định và ẩn nội dung ở màn hình khóa. Quyền đọc thông báo của Android vẫn là quyền rộng; app lọc trước khi phân tích.

## 3. Build cho lập trình viên

Dùng **JDK 17**, **Android SDK Platform 35** và Gradle Wrapper. Đặt `ANDROID_HOME` tới SDK hoặc tạo `local.properties` riêng trong thư mục này. Không commit cấu hình máy, khóa ký hoặc cache.

```powershell
Set-Location android-zalo-s6
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Lần đầu dùng máy mới cần tải phụ thuộc và chấp nhận giấy phép SDK theo công cụ của Android. Khi cache đã đầy đủ, thêm `--offline`. APK tự build nằm tại `app/build/outputs/apk/debug/app-debug.apk`; chữ ký/hash có thể khác file tải kèm do dùng khóa debug của máy.

```powershell
Get-FileHash .\downloads\AntiScamUTH-Zalo-S6.step6-debug.apk -Algorithm SHA256
adb devices
adb install .\downloads\AntiScamUTH-Zalo-S6.step6-debug.apk
```

Chỉ chạy ADB với thiết bị thử đã cấp quyền. Nếu có nhiều thiết bị thì chỉ định `adb -s <serial>`. Không gỡ hay cập nhật app cũ để giải quyết xung đột.

## 4. Đã kiểm chứng

- Build `lintDebug` và `assembleDebug` thành công; lint 0 lỗi, 2 cảnh báo. 31 kiểm thử JUnitCore trên lớp Gradle đã biên dịch đạt. Trên máy build gốc, riêng worker `testDebugUnitTest` gặp lỗi môi trường `ClassNotFoundException: VS`; không tính task đó là đạt.
- 11 kiểm thử Python của gói S6 đạt. H0 Python–Kotlin giống quyết định trên 606 lượt replay mô phỏng; sai lệch biên tối đa khoảng `1.78e-15`. Đây là **parity triển khai**, không phải đánh giá hiệu quả ngoài đời.
- APK kèm theo có chữ ký v2 và đúng ba assets phát hành. Trên AVD API 35 đã cài song song, thử quyền đọc/phát, bật và nạp H0/News100, tắt H0, phát cảnh báo thử riêng và thu hồi quyền đọc. AVD không có Zalo.
- Theo báo cáo phát triển S6 trên **261 lượt mô phỏng đã biết**, H0 bắt 31/44 lượt H với 7 dương giả/217 lượt không H, so với baseline 7/44 và 7/217. Số cuộc không H có dương giả tăng từ 3/57 lên 7/57. H là nhãn hành động của AI trên mô phỏng, không xác nhận lừa đảo; STEP5 không phải test độc lập.

## 5. Chưa hoàn thiện và cách khắc phục

| Ưu tiên | Khoảng trống | Việc cần làm và tiêu chí |
|---|---|---|
| P0 | **Chưa chạy Zalo thật trên Vivo** | Thử có đồng ý trên hai máy: tin thường, yêu cầu OTP giả, chuỗi đổi nơi nhận, ẩn preview, thu hồi quyền, chạy nền. Ghi số tin gửi/nhận/đọc được/xét/gửi Android và đã thấy biểu ngữ. Không lưu nội dung. |
| P0 | **Chưa đo độ trễ thực** | Tách p50/p95 từ callback tới lúc lệnh phát trả về khỏi thời gian xuất hiện biểu ngữ. Đính kèm số mẫu và kịch bản; không thay bằng mẫu từ nút thử hoặc replay. |
| P1 | **Chưa xác nhận ghép đủ ngữ cảnh trên máy thật** | So tin đơn với chuỗi hai người gửi và thông báo gộp; xem hệ điều hành có cung cấp khóa ổn định hay không. Nếu sửa xử lý gộp, kiểm thứ tự, khử trùng và không ghép khác người gửi. |
| P1 | **Chưa đủ bằng chứng nâng vai trò H0** | Dùng tập có đồng ý, ẩn danh và người chấm độc lập, giữ cohort mới chưa xem. Đo nhầm theo cuộc, bỏ sót và lượt báo đầu so với luật. Không đổi ngưỡng từ STEP5 hoặc các ca đã xem. |
| P2 | **H1/H2 chưa đạt** | Không đóng gói hoặc bật các đầu dự báo. Chỉ xét lại sau khi xử lý đúng đuôi chưa quan sát, đánh giá đủ nhóm mới và kiểm soát báo nhầm. |
| P2 | **Chưa phát hành sản xuất** | Nghiệm thu TalkBack/cỡ chữ lớn, tải nền, quy trình ký và cài cập nhật trước khi phân phối rộng. |

Nhánh này được tách từ bản UX7 đã công bố. Mã legacy vẫn ở vị trí cũ; thay đổi S6 nằm riêng trong thư mục này, không thay model hoặc thiết lập backend.
