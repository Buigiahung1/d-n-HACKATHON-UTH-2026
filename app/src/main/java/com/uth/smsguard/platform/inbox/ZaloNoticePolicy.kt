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

internal object ZaloNoticePolicy {
    private val marks = Regex("""[\p{M}\p{Cf}]+""")
    private val whitespace = Regex("""\s+""")
    private val split = Regex("""[.!?;\n]+""")
    private val prevention = Regex("""\b(?:canh bao lua dao|canh giac|phong tranh|(?:khong(?: bao gio)?|dung|cho) (?:nen |duoc |yeu cau )?(?:gui|dua|doc|cung cap|chia se|nhap|chuyen|bam|mo|tai|cai|dang nhap))\b""")
    private val secret = Regex("""\b(?:xin|gui|doc|dua|nhan lai|chup(?: man hinh)?|cung cap|chia se|cho (?:minh|toi|anh|em))\b.{0,34}\b(?:o *t *p|ma xac (?:thuc|nhan)|ma dang nhap|mat khau|cvv)\b""")
    private val safeContext = Regex("""\b(?:huong dan (?:doi|dat|bao ve|khoi phuc)|(?:khong|dung|cho) (?:xin|chup|nhan lai|nop|dong|cap quyen)|khong bao gio xin)\b""")
    private val upfront = Regex("""\b(?:nop|dong|chuyen|thanh toan|nap) (?:them |truoc )?(?:phi|tien|thue)\b""")
    private val payout = Regex("""\b(?:giai ngan|rut (?:tien|hoa hong)|nhan (?:giai|thuong|viec online)|mo lenh chuyen tien)\b""")
    private val control = Regex("""\b(?:dieu khien tu xa|chia se man hinh)\b.{0,48}\b(?:tro nang|ngan hang|cap quyen)\b""")
    private val commercial = Regex("""\b(?:xa hang|thanh ly kho|quang cao dich vu|moi trai nghiem|tang kem|lien he (?:dat hang|tu van)|(?:cho thue|mua|ban|dang ky|dat truoc|vay|dai ly|dich vu)\b.{0,55}\b(?:tra gop|lai suat|gia tot|uu dai|lien he|inbox|tang|tan nha))\b""")
    private val payment = Regex("""\b(?:chuyen (?:tien|khoan|gap|(?:giup |ho )?(?:(?:anh|em|minh|chi|toi) )?\d+ *(?:trieu|tr|k|dong))|ck|dat coc|dong phi|nap tien|thanh toan)\b""")
    private val urgent = Regex("""\b(?:gap|ngay|lien(?! he\b)|lap tuc|khan cap|trong \d+ phut)\b""")
    private val evasion = Regex("""\b(?:doi so|so moi|tai khoan moi|stk moi|dung goi|khong goi|giu bi mat|khong noi voi ai|hu mic)\b""")
    private val action = Regex("""\b(?:dang nhap|nhap (?:ma|otp|mat khau)|cai (?:app|dat|ung dung)|tai (?:app|ung dung)|xac minh tai khoan)\b""")
    private val offers = Regex("""\b(?:khuyen mai|uu dai|giam gia|nhan qua|mien phi|voucher|sale|mua ngay)\b""")
    private val reported = Regex("""\b(?:(?:da|vua) (?:gui|chuyen|thanh toan)|he thong gui|tai lieu huong dan|huong dan (?:su dung|lay)|de phong|dung bao gio|khong yeu cau)\b""")

    fun isFresh(enabledSince: Long, posted: Long, now: Long): Boolean =
        enabledSince > 0 && posted >= enabledSince && now - posted in 0..120_000L

    private fun clauses(body: String): List<String> {
        val text = Normalizer.normalize(body.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(marks, "").replace('đ', 'd')
        return text.split(split).flatMap { it.split(',') }.map { it.replace(whitespace, " ").trim() }
    }

    fun paymentFlags(body: String): Int {
        val request = clauses(body).filterNot { prevention.containsMatchIn(it) || reported.containsMatchIn(it) }
            .joinToString(" ")
        return (if (payment.containsMatchIn(request)) 1 else 0) or
            (if (urgent.containsMatchIn(request)) 2 else 0) or (if (evasion.containsMatchIn(request)) 4 else 0)
    }

    fun classify(body: String, link: Risk?): ZaloNotice {
        val clauses = clauses(body)
        val active = clauses.filterNot { prevention.containsMatchIn(it) }
        val requests = active.filterNot { reported.containsMatchIn(it) }
        val actionable = requests.filterNot { safeContext.containsMatchIn(it) }
        if (actionable.any { secret.containsMatchIn(it) }) return ZaloNotice.SECRET
        val proposal = actionable.joinToString(" ")
        if (upfront.containsMatchIn(proposal) && payout.containsMatchIn(proposal)) return ZaloNotice.ADVANCE
        if (control.containsMatchIn(proposal)) return ZaloNotice.CONTROL
        val request = requests.joinToString(" ")
        val money = payment.containsMatchIn(request)
        val pressure = urgent.containsMatchIn(request)
        val changed = evasion.containsMatchIn(request)
        if (money && changed && pressure) return ZaloNotice.PAYMENT
        val suspectLink = link == Risk.HIGH || link == Risk.CAUTION
        if (active.size == clauses.size &&
            (link == Risk.HIGH || suspectLink && action.containsMatchIn(request))) return ZaloNotice.LINK
        if (suspectLink || money && (pressure || changed)) return ZaloNotice.REVIEW
        if (request.startsWith("[qc]") || commercial.containsMatchIn(request) ||
            offers.findAll(request).map { it.value }.distinct().take(2).count() == 2)
            return ZaloNotice.SPAM
        return ZaloNotice.NONE
    }
}

/** Only evidence bits, a salted conversation key and the start time live in RAM. */
internal class ConversationSignals {
    private val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val turns = linkedMapOf<String, Pair<Long, Int>>()

    fun accept(thread: String?, body: String, elapsed: Long): Boolean {
        if (thread.isNullOrBlank()) return false
        turns.entries.removeAll { elapsed - it.value.first !in 0 until 120_000L }
        val flags = ZaloNoticePolicy.paymentFlags(body)
        if (flags == 0) return false
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val id = digest.digest(thread.toByteArray()).toString(Charsets.ISO_8859_1)
        val old = turns[id]
        if (flags == 2 && old == null) return false
        val combined = flags or (old?.second ?: 0)
        if (combined == 7) {
            turns.remove(id)
            return true
        }
        if (turns.size >= 64 && old == null) turns.remove(turns.keys.first())
        turns[id] = (old?.first ?: elapsed) to combined
        return false
    }

    fun clear() = turns.clear()
}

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
