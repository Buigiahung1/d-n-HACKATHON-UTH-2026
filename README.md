# AntiScam UTH · Hackathon UTH 2026

**Tương thích:** tối thiểu Android 8.0/API26, target API36; không giới hạn hãng máy. Xem [bảng thiết bị và giới hạn chạy nền](docs/ANDROID_COMPATIBILITY.md). Các trạng thái chưa thử không phải cam kết tương thích. Hướng dẫn quyền/pin có trong Cài đặt → Tương thích Android và chạy nền.

Ứng dụng Android giúp người dùng **dừng lại và xác minh trước khi làm theo yêu cầu đáng ngờ**. Ví dụ, khi nhận tin nhờ gửi mã xác thực, người dùng cần biết *vì sao nên dừng* và *nên kiểm tra bằng cách nào*, thay vì chỉ nhìn một con số rủi ro.

**R4 · 1.4.0 (14)** · Android 8.0 trở lên · Kotlin · Xử lý tin trên thiết bị · Bản nghiên cứu, chưa phát hành đại trà

[Dataset và cách train](docs/DATASET.md) · [Kết quả theo tập](docs/metrics.json) · [Lỗi, cách khắc phục và lộ trình](docs/ROADMAP.md)

> **Phạm vi nhánh:** mã Android, bộ luật, test, mã nghiên cứu H0 và bộ phụ trợ tin đơn. Không đưa dữ liệu từng tin, trọng số, khóa ký hoặc APK lên Git. Khi clone và build, app chạy bằng luật, không có suy luận bằng trọng số hoặc gợi ý chủ đề News100. Mục Tin mới trực tuyến hoạt động độc lập. Không dùng số liệu của bản đầy đủ để quảng bá bản chỉ có luật.

**Bắt đầu:** [Clone và build](#5-build-và-kiểm-thử) · [Cài APK và kiểm thử bảo mật](docs/LOCAL_VERIFICATION.md) · [Huấn luyện H0](docs/DATASET.md) · [Điều kiện phân phối](docs/DISTRIBUTION.md).

## 1. Chức năng

| Mục | Người dùng làm gì? | Ứng dụng xử lý ra sao? |
|---|---|---|
| Tài khoản | Đăng ký bằng bí danh, đăng nhập lại hoặc đăng xuất | Tài khoản cục bộ, duy trì phiên khi mở lại. Không dùng tài khoản Zalo. Không phân luồng quản trị, không token, không tính phí hoặc giới hạn lượt. |
| Zalo | Bật bảo vệ và cấp quyền đọc/phát thông báo | Chỉ xét bản xem trước có thể đọc của Zalo trong cùng hồ sơ. Hiện mức, lý do và cách kiểm tra. Tên hiển thị nếu có và phù hợp, không được xem là bằng chứng danh tính. |
| Kiểm tra tin nhắn | Nhập văn bản, chia sẻ văn bản thuần hoặc chọn một đoạn để kiểm tra | Một tin hoặc tối đa 8 lượt cùng người gửi, tổng 4.096 ký tự. Không mở đường dẫn trong tin. Không nhập thông tin thật. |
| Lịch sử | Xem hoặc xóa cảnh báo của phiên | Giữ tối đa 30 kết quả trong bộ nhớ, không tạo kho tin nhắn hoặc danh bạ. Phản hồi chỉ là số đếm, không tự train. |
| Kiểm tra SMS nghi lừa đảo | Dán một tin → Kiểm tra nguy cơ | Che chữ số, kiểm tra tại máy, hiển thị mức cảnh báo, lý do khi có dấu hiệu và cách xác minh. Không cần quyền đọc SMS. Sửa hoặc xóa tin sẽ bỏ kết quả cũ. |
| Hộp thư SMS (debug) | Đồng bộ SMS đến → cấp quyền rồi bấm lại | Chỉ hiện giờ và nhãn cục bộ. Có thể sửa nhóm trong phiên: tự xưng cơ quan nhà nước, dịch vụ/nhà mạng, spam, nghi lừa đảo hoặc chưa rõ. Không đồng bộ nền. Release không đọc hộp thư. |
| Tin mới | Xem tiêu đề, ngày, lần cập nhật, mở bài chính thức | Sau khi đồng ý, tải [chuyên mục của Bộ Công an](https://www.bocongan.gov.vn/chuyen-muc/canh-bao-toi-pham-1750063351) qua HTTPS khoảng 12 giờ/lần khi có mạng và Android cho phép. Có cập nhật thủ công, báo lỗi và bản lưu ngoại tuyến. |
| Cài đặt | Ẩn tên, chọn kênh thông báo, xem Chi tiết, tắt quyền, đăng xuất hoặc xóa tài khoản | Mặc định không đưa tên vào cảnh báo hệ thống. Đăng xuất tắt bảo vệ và lịch tin. Xóa tài khoản có xác nhận và chỉ áp dụng cho tài khoản đang dùng. |

Giới hạn quyền và đồng bộ SMS: [SMS_POLICY](docs/SMS_POLICY.md).

### Tin người lạ đến nhưng không có cảnh báo

“Đã nhận” ở **máy gửi** không đồng nghĩa với việc Zalo đăng thông báo trên **máy nhận**. R4 chỉ xét bản xem trước do Android chuyển đến, không mở cuộc trò chuyện, đọc lịch sử hay tự lấy nội dung từ bộ nhớ tạm.

1. Ở thẻ Zalo, xem **Đã nhận / Đọc được / Đã xét** trong phiên. Nếu không tăng, chọn **Mở tùy chọn thông báo Zalo** khi đang chờ, hoặc **Cài đặt → Tùy chọn trong Zalo**. Trong Zalo, kiểm tra **Cá nhân → Cài đặt → Thông báo → Báo tin nhắn mới** và chuông của cuộc trò chuyện. Kiểm tra thêm **Cài đặt → Kênh Zalo trên Android** trong R4. [Trợ giúp chính thức của Zalo](https://help.zalo.me/huong-dan/chuyen-muc/nhan-tin-va-goi/khac-phuc-loi-nhan-tin/khac-phuc-loi-thong-bao-zalo/).
2. Để Zalo ở nền khi kiểm tra. Nếu không có thông báo hoặc nội dung bị ẩn, R4 không thể tự đọc tin hay biết tên. Không cần bật hiện nội dung trên màn hình khóa. Khi số nhận tăng nhưng không cảnh báo, xem **Cài đặt → Chi tiết** để phân biệt ẩn, bỏ qua, trùng, đã xét và bị chặn. Một thông báo có thể chứa nhiều tin.
3. Nếu cần kiểm tra ngay, chọn văn bản và chia sẻ tới AntiScam hoặc dán riêng phần tin cần kiểm tra vào ô trống. Khối văn bản được kiểm tra tại máy sau khi che chữ số. Khi gõ tay, bấm **Kiểm tra ngay**. Không nhập mã thật. Kết quả thủ công không được tính là cảnh báo tự động.

### Ý nghĩa màu

- 🟢 **Xanh:** chưa thấy dấu hiệu rõ trong phần đọc được. Không bảo đảm an toàn.
- 🟡 **Vàng:** cần xác minh thêm. Gọi lại bằng số đã lưu, không dùng số do tin đáng ngờ cung cấp.
- 🔴 **Đỏ:** nên dừng thao tác, không chuyển tiền, chia sẻ mã hay cài ứng dụng theo yêu cầu.
- ⚪ **Xám:** thiếu dữ kiện, nội dung bị ẩn, xử lý chưa đầy đủ hoặc có thể là quảng cáo. Spam không đồng nghĩa với lừa đảo.

Xanh và xám không đồng nghĩa với việc điện thoại phải phát thông báo. Tên, màu và điểm mô hình không chứng minh ai là kẻ lừa đảo.

## 2. Dùng thử trong vài phút

1. Mở app, tạo bí danh thử và mật khẩu riêng. Không dùng mật khẩu Zalo.
2. Trong **Zalo → Kiểm tra tin nhắn**, thử câu “Gửi mã OTP cho mình ngay” **không kèm mã thật**. Đọc lý do và lời khuyên. Thử thêm câu phòng tránh “Đừng gửi mã xác nhận cho ai” để so sánh ngữ cảnh.
3. Muốn thử tự động, chọn **Bật bảo vệ → Đồng ý**, cấp quyền đọc thông báo và cho phép phát cảnh báo. Rời cuộc trò chuyện để Zalo có thể phát thông báo. Nhờ người đã đồng ý gửi tin thử.
4. Nếu không thấy cảnh báo, kiểm tra **Cài đặt → Chi tiết** và [bảng chẩn đoán](docs/ROADMAP.md). Thử riêng khi app mở, ở nền và khi khóa máy.
5. Muốn dừng xử lý, chọn **Tắt bảo vệ** và thu hồi quyền đọc trong Android. Tắt cập nhật định kỳ riêng ở **Tin mới**.

## 3. Kiến trúc

```mermaid
flowchart TD
    A[Thông báo Android] --> B{Đúng Zalo, đúng hồ sơ, có quyền và đã bật?}
    B -->|Không| C[Bỏ qua]
    B -->|Có| D[Lọc tin cũ, trùng, tự gửi và bản xem trước ẩn]
    D --> E[Luật hành vi và kiểm tra liên kết tại máy]
    D -. Khi có tài nguyên .-> F[H0 và gợi ý bổ trợ]
    E --> G[Quyết định, lý do, cách xác minh]
    F --> G
    G --> H[Giao diện và cảnh báo khi cần]
    I[SMS dán thủ công] --> J[Che chữ số và kiểm tra nguy cơ tại máy]
    K[Người dùng đồng ý tải tin] --> L[HTTPS đến Bộ Công an]
    L --> M[Danh sách tin và bộ nhớ đệm]
```

| Thành phần | Trách nhiệm |
|---|---|
| [MainActivity](zalo-app/src/main/java/com/uth/smsguard/MainActivity.kt) · [Accounts](zalo-app/src/main/java/com/uth/smsguard/Accounts.kt) | Điều hướng, quyền, đăng nhập và phiên cục bộ |
| [ZaloListener](zalo-app/src/main/java/com/uth/smsguard/platform/inbox/ZaloListener.kt) · [Delivery](zalo-app/src/main/java/com/uth/smsguard/platform/inbox/Delivery.kt) | Tiếp nhận, lọc, chống lặp và xử lý sự kiện đến trễ |
| [Decision](zalo-app/src/main/java/com/uth/smsguard/platform/inbox/Decision.kt) · [ZaloContextPolicy](zalo-app/src/main/java/com/uth/smsguard/platform/inbox/ZaloContextPolicy.kt) | Kết hợp bằng chứng; thiếu mã ghép thì xét từng tin, không ghép bằng tên |
| [LearnedRisk](zalo-app/src/main/java/com/uth/smsguard/platform/inbox/LearnedRisk.kt) | Đọc tài nguyên tùy chọn; H0 dùng tối đa 4 lượt. AI không tự nâng thành cảnh báo khẩn. |
| [Features](zalo-app/src/main/java/com/uth/smsguard/Features.kt) · [Bulletins](zalo-app/src/main/java/com/uth/smsguard/Bulletins.kt) | Màu, SMS, kiểm tra đường dẫn bài và lịch tin tức |
| [Training](training/) · [giao thức](training/protocol.json) | Nghiên cứu offline bằng Python, tách khỏi tiến trình Android |

## 4. Dataset và kết quả chính

H0 dùng **190 hội thoại mô phỏng, 506 lượt**. Trong đó 90 cuộc gốc dùng đánh giá ngoài fold, 100 cuộc bổ sung chỉ góp vào train theo nhóm tương ứng. Bộ học 97 đặc trưng từ phần tin có thể nhìn thấy tại thời điểm quyết định. Không dùng tương lai của cuộc hội thoại để dự đoán lượt đầu.

| Phép đo lịch sử của bản đầy đủ | Precision | Recall | F1 | Báo nhầm | Bỏ sót |
|---|---:|---:|---:|---:|---:|
| H0 ngoài fold, 261 lượt | 81,58% | 70,45% | 75,61% | 7 | 13 |
| VNPhish test, 220 tin mô phỏng, tính cả nhắc nhẹ và khẩn | 91,96% | 66,88% | 77,44% | 9 | 51 |

Hai dòng khác đơn vị đo. **Chưa có tập Zalo thật độc lập đủ điều kiện.** Xem [hồ sơ dataset](docs/DATASET.md) để biết nguồn, quyền, phân bố nhãn, tách fold, kiểm tra rò rỉ, kiểm thử theo thời gian và cách train.

## 5. Build và kiểm thử

Cần JDK 17, Android SDK Platform 36, Android SDK Build Tools 35.0.0 và Android Studio hoặc terminal. Cấu hình `ANDROID_HOME` hoặc `sdk.dir` trong `local.properties` riêng. Gradle Wrapper 8.11.1, Android Gradle Plugin 8.9.1, Kotlin 2.0.21. Lần build đầu cần mạng để tải công cụ. Không cần backend hay Python để chạy app.

```powershell
git clone --single-branch --branch feature/antiscam-uth-r4-ui-docs https://github.com/Buigiahung1/d-n-HACKATHON-UTH-2026.git
cd d-n-HACKATHON-UTH-2026
.\gradlew.bat :app:assembleDebug
```

APK kết quả: `zalo-app/build/outputs/apk/debug/app-debug.apk`. Trên Linux/macOS thay `.\gradlew.bat` bằng `./gradlew`. Module `:app` trỏ tới [zalo-app](zalo-app/) qua [settings.gradle.kts](settings.gradle.kts). Không cài đè bản R4 đầy đủ bằng bản tự build thiếu model. Khóa debug của máy khác có thể không tương thích; không gỡ app để ép cài.

**Kiểm thử không cần tài nguyên riêng** (PowerShell):

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*AccountTest' --tests '*SessionBoundaryTest' --tests '*FeatureTest' --tests '*ContextTest' --tests '*DeliveryTest' --tests '*LiveCheckTest' --tests '*PreviewTest' --tests '*ProductTest' --tests '*IngressGateTest' --tests '*VivoProbeTest'
```

**Kiểm thử đầy đủ:** ba lớp CoverageTest, DecisionTest, FieldRegressionTest cần bộ tài nguyên khớp. Chỉ khi được phép, đặt `uth2_signals.txt`, `uth2_weights.txt`, `support12.txt`, `intent12.txt` và `topics.bin` vào `zalo-app/src/main/assets/` (được Git bỏ qua). Chạy `.\gradlew.bat :app:testDebugUnitTest :app:lintRelease`. Không vô hiệu hóa test để che lỗi thiếu tài nguyên. [DeviceCheck](zalo-app/src/androidTest/java/qa/uth/DeviceCheck.kt) chỉ dành cho máy ảo thử nghiệm riêng, không cài trên điện thoại cá nhân.

## 6. Minh chứng và giới hạn

**Bản giao diện 23/12/2026:** 81/81 JVM với tài nguyên nội bộ. AVD API 35 từng gặp ANR khi Android chờ ZaloListener, hai lần chạy lại đạt; chưa xác định nguyên nhân. Vivo V2116 Android 13: cập nhật giữ dữ liệu, mở được và quyền còn cấp. Trong một ca người lạ ở bản trước, số lượt đăng/cập nhật Zalo không tăng nên không có đầu vào để cảnh báo. Chưa nghiệm thu toàn bộ luồng trên máy thật.

**Các mốc lịch sử trước bản giao diện:**

| Môi trường | Kết quả đã ghi nhận |
|---|---|
| Bản nguồn trên nhánh, không model | Checkpoint R4 ghi nhận 50/50 test không phụ thuộc tài nguyên; clone hiện tại đã build debug lại. |
| R4 đầy đủ tại máy phát triển | Checkpoint R4 ghi nhận 77/77 test cho mỗi giá trị cờ chế độ; clone công khai không có assets để tái hiện kết quả này. |
| Máy ảo API 35, R4 đầy đủ | Cập nhật giữ phiên, kiểm tra tài khoản, SMS, tải tin. Inbox mô phỏng xử lý 20 sự kiện, loại 20 bản lặp, 10 lệnh phát, 0 lỗi. Không phải Zalo thật. |
| Vivo V2116, Android 13 | Checkpoint R4 ghi nhận cập nhật và kiểm tra mở app/quyền đọc-phát thông báo. Chưa nghiệm thu xử lý tin Zalo thật ở các trạng thái mở app, nền và khóa máy; không xem đây là chứng nhận tương thích chung. |

## 7. Quyền riêng tư và phát triển tiếp

Mật khẩu dùng PBKDF2-HMAC-SHA256 với salt ngẫu nhiên. Phiên duy trì trên máy, không phải tài khoản đám mây. Quyền đọc thông báo Android có phạm vi rộng; app lọc theo gói và hồ sơ, không gửi nội dung tin đi. Kết nối tải tin có thể để lộ địa chỉ IP tới máy chủ nguồn. Mở bài chuyển sang trình duyệt. Không đưa tên người gửi, ảnh chụp riêng tư, OTP, tệp khóa hoặc log thô vào issue.

Ưu tiên tiếp theo: **nghiệm thu Zalo trên máy thật → giảm bỏ sót và nhắc nhầm bằng tập độc lập → kiểm tra Android 16 và hoàn tất quyền phân phối**. [Lộ trình chi tiết](docs/ROADMAP.md) nêu cách xử lý từng lỗi và tiêu chí xác nhận.

Đây không phải ứng dụng chính thức của Zalo hoặc Bộ Công an. [Apache-2.0](docs/Apache-2.0.txt) áp dụng cho các thành phần có giấy phép tương ứng, không phải tuyên bố cấp phép chung cho toàn dự án. VNPhish có điều kiện phi thương mại. Chưa đủ căn cứ để phân phối thương mại hoặc công bố bản đầy đủ.

## 8. Lịch sử kiểm chứng ở bản cũ (không phải kết quả nhánh này)

Các kết quả dưới đây được chạy lại từ clone sạch của nhánh `feature/antiscam-uth-r4` tại commit `8eb1fe6` trên Windows 11, JDK 17.0.21, Gradle 8.11.1, AGP 8.9.1 và Android SDK Platform 36:

- `:app:assembleDebug`: đạt; APK tạo tại `zalo-app/build/outputs/apk/debug/app-debug.apk`, SHA-256 `7CF5E601E4C242F31278F396BBF1013A0687CF672AF1D010E45CA6DA31211540`.
- `:app:assembleRelease`: đạt nhưng tạo `app-release-unsigned.apk`; `apksigner` xác nhận **không verify** vì thiếu chữ ký phân phối.
- `:app:lintRelease`: đạt. SDK command-line tools cảnh báo chỉ hiểu SDK XML tới version 3 trong khi gặp version 4.
- Test không cần assets riêng: đạt. Full test cần assets riêng tư nên không được coi là đã đạt khi clone công khai; xem [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md).

APK debug dùng debug keystore của máy build và không phải bản phát hành. Repo không chứa keystore, upload key, model weights, dữ liệu cá nhân, APK/AAB build output hoặc asset bị giới hạn quyền. Không tạo GitHub Release cho R4 cho tới khi có chữ ký phân phối và xác nhận quyền của mọi dữ liệu/model.

### Thiết bị và giới hạn tương thích

- Clone công khai này chưa được kiểm tra trên thiết bị kết nối trong phiên chuẩn bị hiện tại; ADB daemon không khởi động được.
- Checkpoint R4 có ghi nhận AVD API 35 và Vivo V2116 Android 13 ở mức mở app/quyền/cập nhật; chưa nghiệm thu Zalo thật ở các trạng thái mở app, chạy nền và khóa màn hình.
- `minSdk 26` là điều kiện build, không phải chứng nhận mọi điện thoại Android 8+ tương thích. Chưa nghiệm thu Android 16, TalkBack, cấu hình thấp, xoay ngang hoặc chu kỳ chạy nền dài.
