# Tương thích Android R4

Tối thiểu Android 8.0/API26; compile/target API36. Không lọc hãng, ABI hoặc kích thước màn hình trong manifest/build. APK đã kiểm trước không có thư viện native; điều đó không chứng minh tương thích mọi CPU.

| Hãng / thiết bị | Android | Kết quả | Phạm vi minh chứng |
|---|---|---|---|
| Vivo V2116 | 13/API33 | ĐẠT | ADB đọc được app 1.4.0 (14); ABI arm64-v8a/armeabi-v7a/armeabi. Chỉ kiểm tra cấu hình, không chứng nhận cảnh báo. |
| Vivo V2116 | 13/API33 | CHƯA THỬ | Cảnh báo thật mở/nền/khóa, reboot, giới hạn pin của bản mới. |
| AVD UTH35 (lịch sử) | 15/API35 | ĐẠT | Checkpoint R4: tài khoản, SMS, SEND/PROCESS_TEXT và inbox mô phỏng; không phải Zalo thật. |
| AVD API35 bản mới | 15 | CHƯA THỬ | Có system image trên E; chưa chạy lại sau thay đổi hướng dẫn. |
| Chưa có thiết bị xác định | 8/API26 | CHƯA THỬ | Chưa tìm thấy system image API26 trong SDK đang dùng. |
| Chưa có thiết bị xác định | 16/API36 | CHƯA THỬ | Có compile SDK không đồng nghĩa có máy chạy; chưa tìm thấy system image API36. |
| Máy tính bảng/màn nhỏ/xoay ngang/phông lớn | Các phiên bản | CHƯA THỬ | Chưa có phép kiểm hiển thị mới. |

Không có kết quả LỖI chức năng được tái hiện trong đợt kiểm cấu hình này. CHƯA THỬ không được đổi thành ĐẠT.

## Quyền và chạy nền

Android 13+ cần POST_NOTIFICATIONS để phát cảnh báo; quyền đọc notification listener là quyền riêng. Kiểm tra từng kênh thông báo từ Android 8, Không làm phiền và nội dung màn khóa. Tin Zalo bị ẩn hoặc không phát notification không bảo đảm được xử lý.

Sau reboot: mở khóa, mở app, kiểm trạng thái bảo vệ và kết nối listener. Giới hạn pin/Doze có thể trì hoãn jobs; không cam kết tải tin đúng mỗi 12 giờ. Chỉ hướng dẫn người dùng xem Pin của riêng ứng dụng khi có lỗi; không ép miễn tối ưu pin hay gọi component riêng của Vivo.

Mỗi thiết bị phải thử riêng mở app/nền/khóa/reboot/giới hạn pin, bằng tin giả do người thử gửi. Ghi số mẫu, FP/FN và độ trễ quan sát thực tế; không dump tin/logcat hoặc lưu tên người gửi. Chưa có số đo mới.

Nguồn chính thức: [quyền thông báo](https://developer.android.com/develop/ui/views/notifications/notification-permission), [Doze](https://developer.android.com/training/monitoring-device-state/doze-standby), [hạn chế pin Android 13](https://developer.android.com/about/versions/13/behavior-changes-13).
