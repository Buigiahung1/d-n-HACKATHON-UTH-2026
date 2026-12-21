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
    SECRET("Không gửi mã OTP, mật khẩu hoặc mã xác thực cho người khác.", true),
    PAYMENT("Tạm dừng chuyển tiền. Hãy gọi lại số đã lưu, kể cả khi người nhắn là người quen.", true),
    LINK("Không đăng nhập hoặc cài ứng dụng từ liên kết đáng ngờ. Hãy mở ứng dụng chính thức.", true),
    ADVANCE("Không nộp tiền trước để nhận thưởng, giải ngân hoặc rút tiền. Xác minh với đơn vị chính thức.", true),
    CONTROL("Không cấp quyền điều khiển máy hay trợ năng theo yêu cầu qua tin nhắn.", true),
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
        ZaloNotice.REVIEW -> copy(suspicious = suspicious + 1,
            advice = if (high == 0) notice.advice else advice)
        else -> copy(high = high + 1, advice = notice.advice)
    }
}

private val placeholder = Regex(
    """(?i)^(?:(?:bạn có |you have )?(?:một |[0-9]+ )?(?:tin nhắn mới|new messages?)|(?:nội dung(?: tin nhắn)?|tin nhắn) (?:đã )?(?:được )?ẩn|zalo)[.!]?$"""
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

    fun clear() = seen.clear()
}


// Compare only structured metadata. Missing metadata does not justify matching display names.
internal fun isOwnSender(senderKey: String?, localKey: String?, senderUri: String?, localUri: String?): Boolean =
    if (!senderKey.isNullOrBlank() && !localKey.isNullOrBlank()) senderKey == localKey
    else !senderUri.isNullOrBlank() && senderUri == localUri
