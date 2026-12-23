package com.uth.smsguard.platform.inbox

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import uth.antiscam.core.model.Risk

/** Only fixed advice and counts leave the local decision path. No sender or excerpt. */
internal enum class ZaloNotice(val advice: String, val urgent: Boolean = false) {
    NONE(""),
    SPAM("Có dấu hiệu quảng cáo. Không đồng nghĩa với lừa đảo."),
    REVIEW("Nên kiểm tra lại yêu cầu hoặc đường dẫn qua kênh chính thức."),
    CODE_OFFER("Đừng mở liên kết hay quét mã lạ. Tự mở ứng dụng chính thức để kiểm tra khoản tiền."),
    SHORTFALL("Nếu bạn định giúp tiền, hãy gọi lại qua số đã lưu để xác minh trước."),
    BORROW("Có lời mượn tiền gấp. Gọi lại số đã lưu để xác minh trước khi chuyển."),
    MODEL("Yêu cầu có dấu hiệu bất thường. Gọi lại qua số đã lưu để kiểm tra trước khi làm theo."),
    APPROVAL("Đừng xác nhận đăng nhập hoặc quét mã cho người khác. Mở ứng dụng chính thức để kiểm tra.", true),
    COERCION("Có dấu hiệu bị ép giữ kín hoặc cắt liên lạc. Dừng làm theo và liên hệ người tin cậy.", true),
    REPEAT("Có yêu cầu trả thêm để nhận hoàn tiền. Dừng chuyển và kiểm tra với nơi giao dịch ban đầu.", true),
    SECRET("Không gửi mã OTP, mật khẩu hoặc mã xác thực cho người khác.", true),
    PAYMENT("Tạm dừng chuyển tiền. Hãy gọi lại số đã lưu, kể cả khi người nhắn là người quen.", true),
    LINK("Không đăng nhập hoặc cài ứng dụng từ liên kết đáng ngờ. Hãy mở ứng dụng chính thức.", true),
    ADVANCE("Không ứng tiền để nhận lương, lĩnh thưởng hoặc mở khóa khoản rút. Xác minh với đơn vị chính thức.", true),
    CONTROL("Không cấp quyền điều khiển, quay hoặc chia sẻ màn hình khi giao dịch.", true),
}

internal data class ZaloAlertSummary(
    val spam: Int = 0,
    val suspicious: Int = 0,
    val high: Int = 0,
    val advice: String = "",
    val checked: Int = 0,
    val hidden: Int = 0,
) {
    fun checked(notice: ZaloNotice) = add(notice).copy(checked = checked + 1)
    fun unreadable() = copy(hidden = hidden + 1)
    fun add(notice: ZaloNotice): ZaloAlertSummary = when (notice) {
        ZaloNotice.NONE -> this
        ZaloNotice.SPAM -> copy(spam = spam + 1,
            advice = if (high + suspicious == 0) notice.advice else advice)
        ZaloNotice.REVIEW, ZaloNotice.CODE_OFFER, ZaloNotice.SHORTFALL, ZaloNotice.BORROW, ZaloNotice.MODEL -> copy(suspicious = suspicious + 1,
            advice = if (high == 0) notice.advice else advice)
        else -> copy(high = high + 1, advice = notice.advice)
    }
}

private val placeholder = Regex(
    """(?i)^(?:(?:bạn có |you have )?(?:một |[0-9]+ )?(?:tin nhắn mới|tin nhắn|thông báo mới|new messages?)|(?:nội dung(?: tin nhắn)?|tin nhắn) (?:đã )?(?:được )?ẩn|zalo)[.!]?$"""
)

internal fun usablePreview(expanded: CharSequence?, normal: CharSequence?): String? =
    sequenceOf(expanded, normal).filterNotNull().map { it.take(4096).toString().trim() }
        .firstOrNull { it.isNotEmpty() && !placeholder.matches(it) }

/** Short-lived, process-salted fingerprints; never serialize this window or the source. */
internal class ZaloNoticeWindow {
    private val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val seen = linkedMapOf<String, Long>()

    fun accept(key: String, body: String, elapsed: Long): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(key.toByteArray())
        digest.update(0)
        val id = digest.digest(body.trim().toByteArray()).toString(Charsets.ISO_8859_1)
        seen.entries.removeAll { elapsed - it.value >= 300_000L }
        if (seen.containsKey(id)) return false
        if (seen.size >= 128) seen.remove(seen.keys.first())
        seen[id] = elapsed
        return true
    }

    fun expire(now:Long) { seen.entries.removeAll { now - it.value !in 0 until 300_000L } }
    fun clear() = seen.clear()
}
