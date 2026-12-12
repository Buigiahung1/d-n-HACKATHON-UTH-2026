# Kiểm tra QR — bản Downloads

- Thư mục: C:\Users\Admin\Downloads\d-n-HACKATHON-UTH-2026-duy-t-n\d-n-HACKATHON-UTH-2026-duy-t-n
- Sao lưu trước sửa: backups/qr-20261212-222035/UthApp.kt và build.gradle.kts.
- Sửa UthApp.kt: bỏ qrOutcome/người nhận mẫu; đọc ảnh thật, nhận nội dung từ camera; kết quả luôn nêu chưa đủ thông tin khi chưa có nguồn dữ liệu tố cáo.
- Thêm QrScanner.kt: ZXing core 3.5.3; giải mã ảnh RGB và camera NV21; xử lý ảnh không có QR; đóng camera theo vòng đời màn hình.
- Các hàm UI/nút từ SectionTitle trở xuống giống nguyên bản sao lưu.
- Build: :app:assembleDebug :app:testDebugUnitTest — BUILD SUCCESSFUL, 20 tests, 0 failures/errors.
- Kiểm thử QR: RGB, YUV, ảnh đảo màu giải mã đúng chuỗi; ảnh trắng trả về null.
- APK: app/build/outputs/apk/debug/app-debug.apk.
- ADB: Redmi 59c44c9e. Đã chạy install -r; thất bại INSTALL_FAILED_UPDATE_INCOMPATIBLE do khác khóa ký. Chưa cài được APK mới.
- SHA-256 chứng chỉ ứng dụng đang cài: 02e5a60bba6f4d1c076dfbd4f9bc4be80503bd5175be9b6544ca0caf360dd4a0.
- SHA-256 chứng chỉ APK mới: 600ac40b0fdc4fd44a52053f43b913272d5d5d5577a4793f5598ad5b5dfd9e67.
- Cần khóa ký của bản đang cài để cập nhật giữ dữ liệu. Không gỡ app, không xóa dữ liệu, không đổi package, không push GitHub.
- scrcpy đã mở và quan sát được màn hình Redmi. Chưa kiểm thử luồng QR mới trên thiết bị vì cài đặt bị chặn.
- Đã chép thêm /sdcard/Download/uth-qr-real.png và uth-no-qr.png để kiểm thử sau khi cài được.
- Nội dung ảnh QR kiểm thử: https://example.org/qr-check?source=redmi-photo&value=12345