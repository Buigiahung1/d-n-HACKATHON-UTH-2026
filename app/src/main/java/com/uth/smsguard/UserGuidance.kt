package com.uth.smsguard

internal data class ConnectionText(val server: String, val bot: String)

internal fun connectionText(profile: String?, bot: String?): ConnectionText {
    val server = when (profile) {
        "full" -> "Đã kết nối · Bản đầy đủ"
        "core" -> "Đã kết nối · Bản rút gọn"
        else -> return ConnectionText("Chưa xác minh được máy chủ", "Chưa kiểm tra được")
    }
    return ConnectionText(server, when (bot) {
        "off" -> "Chưa bật trên máy chủ"
        "checking" -> "Đang kiểm tra kết nối"
        "polling" -> "Đang nhận tin gửi cho bot"
        "webhook-local" -> "Đã bật webhook, chưa xác nhận nhận tin"
        "unavailable" -> "Kết nối bị gián đoạn"
        else -> "Chưa xác định"
    })
}

internal val analysisChannels = linkedMapOf(
    "sms" to "Hội thoại", "image" to "Ảnh và QR", "audio" to "Giọng nói",
    "video" to "Video", "file" to "Tệp và APK"
)

internal fun taskTitle(page: String, channel: String) = when (page) {
    "account" -> "Tài khoản dịch vụ"
    "cases" -> "Hồ sơ phân tích"
    "health" -> "Kết nối dịch vụ"
    "zalo" -> "Bảo vệ Zalo"
    else -> when (channel) {
        "audio" -> "Deepfake giọng nói"
        "video" -> "Deepfake video"
        "file" -> "Quét tệp và APK"
        "image" -> "Đọc ảnh và mã QR"
        else -> "Phân tích hội thoại"
    }
}

internal fun loginName(role: String, personalName: String = "") = when (role) {
    "judge", "owner" -> "phantom"
    "user" -> personalName.trim()
    else -> ""
}

internal fun roleHelp(role: String, usb: Boolean) = when (role) {
    "judge" -> if (usb) "Xem mật khẩu trên máy tính rồi nhập vào ô bên dưới. Giám khảo dùng kho dữ liệu riêng."
        else "Dùng mật khẩu Giám khảo do ban tổ chức cấp. Dữ liệu thử được tách riêng."
    "owner" -> "Dành cho quản trị viên máy chủ. Không dùng mật khẩu Zalo."
    else -> "Dùng tên và mật khẩu do quản trị viên cấp. Không cần số điện thoại."
}

internal fun smsNotice(receiving: Boolean, notify: Boolean) = when {
    !receiving -> "Kiểm tra thủ công. Không tự đọc SMS mới."
    !notify -> "Vẫn kiểm tra SMS mới. Cảnh báo chỉ hiện trong ứng dụng."
    else -> "Chỉ SMS có nguy cơ cao mới hiện thông báo trên điện thoại."
}

internal fun zaloStatus(enabled: Boolean, access: Boolean, notify: Boolean, installed: Boolean = true, connected: Boolean = true) = when {
    !enabled -> "Chưa bật · Chỉ kiểm tra khi bạn dán tin"
    !installed -> "Chưa xác nhận được Zalo từ Google Play"
    !access -> "Chờ cấp quyền đọc thông báo"
    !connected -> "Chờ Android kết nối bộ lọc"
    !notify -> "Đã bật · Chỉ xem trong ứng dụng"
    else -> "Đã bật · Chỉ báo khi có nguy cơ cao"
}

internal val reviewSteps = mapOf(
    "otp" to "Không đọc mã xác thực cho người nhắn. Nếu vừa chia sẻ mã, liên hệ ngay đơn vị cấp mã.",
    "money" to "Gọi số đã lưu để xác nhận người nhận và số tiền trước khi chuyển.",
    "link_shortener" to "Yêu cầu địa chỉ đầy đủ và đối chiếu với nguồn chính thức, không mở link rút gọn.",
    "link_ip" to "Không đăng nhập qua địa chỉ IP nhận trong tin nhắn. Tự mở ứng dụng chính thức.",
    "link_userinfo" to "Phần trước dấu @ có thể gây nhầm. Đừng dùng địa chỉ này để đăng nhập.",
    "link_lookalike" to "Đối chiếu toàn bộ tên miền với địa chỉ công bố chính thức, không chỉ phần đầu.",
    "link_sensitive" to "Không nhập mật khẩu hoặc mã xác nhận qua liên kết được gửi đến.",
    "link_file" to "Không cài tệp từ tin nhắn. Tìm ứng dụng của đúng nhà phát hành trên Google Play.",
    "link_http" to "Không điền thông tin trên trang HTTP. Kiểm tra qua kênh chính thức khác."
)

internal fun reviewCodes(kinds: List<String>) = kinds.mapNotNull {
    when (it) {
        "money_request" -> "money"
        "otp_request" -> "otp"
        else -> it.takeIf(reviewSteps::containsKey)
    }
}.distinct().sorted()
