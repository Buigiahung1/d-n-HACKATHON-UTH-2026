package com.uth.smsguard.platform.inbox

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import uth.antiscam.core.model.Risk

internal object ZaloContextPolicy {
    private val marks = Regex("""[\p{M}\p{Cf}]+""")
    private val whitespace = Regex("""\s+""")
    private val split = Regex("""[.!?;\n]+""")
    private val prevention = Regex("""\b(?:canh bao lua dao|canh giac|phong tranh|(?:khong(?: bao gio)?|ko|dungmenh|cho) (?:nen |duoc |yeu cau )?(?:gui|dua|doc|cung cap|chia se|nhap|chuyen|bam|mo|tai|cai|dang nhap))\b""")
    private val secret = Regex("""\b(?:xin(?! chao\b)|gui|doc|dua|nhan lai|chup(?: man hinh)?|cung cap|chia se|cho (?:minh|toi|anh|em))\b.{0,34}\b(?:o *t *p|ma xac (?:thuc|nhan)|ma dang nhap|mat khau|cvv)\b""")
    private val safeContext = Regex("""\b(?:huong dan (?:doi|dat|bao ve|khoi phuc)|(?:khong|dungmenh|cho) (?:xin|chup|nhan lai|nop|dong|cap quyen)|khong bao gio xin)\b""")
    private val upfront = Regex("""\b(?:nop|dong|chuyen|thanh toan|nap) (?:them |truoc )?(?:phi|tien|thue)\b""")
    private val payout = Regex("""\b(?:giai ngan|rut (?:tien|hoa hong|von|duoc)|lam nhiem vu|nhan (?:giai|thuong|viec online)|mo lenh chuyen tien)\b""")
    private val control = Regex("""\b(?:dieu khien tu xa|chia se man hinh)\b.{0,48}\b(?:tro nang|ngan hang|cap quyen)\b""")
    private val commercial = Regex("""\b(?:xa hang|thanh ly kho|quang cao dich vu|moi trai nghiem|tang kem|lien he (?:dat hang|tu van)|(?:cho thue|mua|ban|dang ky|dat truoc|vay|dai ly|dich vu)\b.{0,55}\b(?:tra gop|lai suat|gia tot|uu dai|lien he|inbox|tang|tan nha))\b""")
    private val payment = Regex("""\b(?:chuyen (?:tien|khoan|gap|(?:ngay|lien|cho|sang) (?:vao |qua )?(?:tai khoan|stk|vi|so ca nhan)|phi|(?:giup |ho )?(?:(?:anh|em|minh|chi|toi) )?\d+ *(?:trieu|tr|k|dong))|ck|(?:dat |gui )?coc (?:truoc|ngay|lai)|dat coc|dong phi|nap (?:them )?tien|thanh toan|ung (?:truoc|tien)|(?:gui|dua|thu|nop) tien|(?:gui|nop|chuyen) (?:vao |cho |qua |sang )?(?:tai khoan|vi |stk ))\b""")
    private val namedAmount = Regex("""\bchuyen\s+(?:(?:cho|giup|ho)\s+)?(?:[a-z]{1,24}\s+){0,4}\d{1,9}\s*(?:trieu|tr|k|nghin|ngan|dong|vnd)\b""")
    private val contactChange = Regex("""\b(?:doi so|so moi|tai khoan moi|stk moi|(?:tai khoan|stk|vi|so) (?:cua )?(?:nguoi khac|nguoi ngoai|ca nhan|rieng|la)|doi (?:nguoi nhan|stk|tai khoan))\b""")
    private val avoidCheck = Regex("""\b(?:dungmenh goi|khong goi lai|giu bi mat|giu kin|khong noi voi ai|(?:cam|dungmenh|khong duoc) (?:bao|xac minh|lien he|hoi|goi)|hu mic)\b""")
    private val ignoredChange = Regex("""\b(?:(?:khong|ko|chua) (?:he )?(?:doi so|co so moi|doi (?:nguoi nhan|stk|tai khoan))|doi so (?:ban|ghe|phong))\b""")
    private val account = Regex("""\b(?:ngan hang|tai khoan thanh toan|vi dien tu|internet banking)\b""")
    private val share = Regex("""\b(?:chia se man hinh|bat dieu khien tu xa|cap quyen tro nang)\b""")
    private val authentication = Regex("""\b(?:o *t *p|ma (?:xac thuc|dang nhap|bao mat))\b""")
    private val relay = Regex("""\b(?:doc|gui|nhan lai|chup|dua)\b.{0,20}\b(?:ma do|ma nay|may so cuoi|day so|ma vua (?:nhan|ve))\b""")
    private val extortion = Regex("""\b(?:tien chuoc|phat tan|tung (?:clip|anh)|clip bi lo)\b""")
    private val retracted = Regex("""\b(?:(?:khoi|dungmenh|khong can) (?:chuyen|ck|gui tien|nop phi)|huy (?:yeu cau|giao dich)|goi lai (?:so cu|so da luu) (?:de |cho )?(?:kiem tra|xac minh))\b""")
    private val thirdPartyAdvice = Regex("""\b(?:co nguoi (?:nhan|bao)|tin nhan (?:gia mao|lua dao)|no bao toi|vi du (?:la|nhu)|neu (?:ai|co nguoi))\b""")
    private val routine = Regex("""\b(?:hop|lich|bao cao|cong viec|tap luyen) gap\b""")
    private val calendarWords = Regex("""\b(?:gặp|ngày)\b""")
    private val linkToken = Regex("""(?:https?://|www\.)[^\s,;]+""")
    private val urgent = Regex("""\b(?:gap|ngay|lap tuc|khan cap|trong [0-9]+ phut)\b""")
    // Read urgency before stripping tones. A bare "lien" is ambiguous.
    // Accept the unaccented spelling only in explicit payment commands.
    // Distinguish an explicitly written prohibition before stripping Vietnamese tones.
    // ASCII "dung" remains ambiguous. No person's name is a feature or exception.
    private val stopWord = Regex("""(?<![\p{L}\p{N}_])(?:đừng|dừng|dung)(?![\p{L}\p{N}_])""")
    private val immediate = Regex("""\bliền\b""")
    private val plainPaymentRush = Regex(
        """\b(?:(?:ck|chuyen khoan|chuyen tien|thanh toan|dong phi)\s+lien(?=\s*(?:vao\b|sang\b|qua\b|giup\b|nhe\b|di\b|$))|chuyen\s+lien\s+(?=(?:vao|sang|qua)\s+(?:stk|tai khoan|vi)\b))"""
    )
    private val action = Regex("""\b(?:dang nhap|nhap (?:ma|otp|mat khau)|cai (?:app|dat|ung dung(?:menh)?)|tai (?:app|ung dung(?:menh)?)|xac minh tai khoan)\b""")
    private val offers = Regex("""\b(?:khuyen mai|uu dai|giam gia|nhan qua|mien phi|voucher|sale|mua ngay)\b""")
    private val reported = Regex("""\b(?:(?:da|vua) (?:gui|chuyen|ck|thanh toan)|he thong gui|tai lieu huong dan|huong dan (?:su dung(?:menh)?|lay)|de phong|dungmenh bao gio|khong yeu cau)\b""")

    fun isFresh(enabledSince: Long, posted: Long, now: Long): Boolean =
        enabledSince > 0 && posted >= enabledSince && now - posted in 0..120_000L

    private fun clauses(body: String): List<String> {
        val raw = Normalizer.normalize(linkToken.replace(body.lowercase(Locale.ROOT), ";"), Normalizer.Form.NFC)
        val precise = raw.replace(calendarWords, " ").replace(immediate, "ngay")
            .replace(stopWord, "dungmenh")
        val text = Normalizer.normalize(precise, Normalizer.Form.NFD)
            .replace(marks, "").replace('đ', 'd')
        return text.split(split).flatMap { it.split(',') }.map { it.replace(whitespace, " ").trim() }
    }

    private const val BANK = 64
    private const val SCREEN = 128
    private const val CODE = 256
    private const val RELAY = 512
    private const val BLACKMAIL = 1024
    private const val FEE = 16
    private const val BENEFIT = 32
    private const val MONEY = 1
    private const val RUSH = 2
    private const val CHANGE = 4
    private const val AVOID = 8

    internal fun paymentAlert(bits: Int): Boolean {
        val change = (bits and CHANGE) != 0
        val avoid = (bits and AVOID) != 0
        return (bits and MONEY) != 0 && ((change && avoid) ||
            ((bits and RUSH) != 0 && (change || avoid)))
    }

    private fun flags(requests: List<String>): Int {
        var bits = 0
        for (part in requests) {
            if (!safeContext.containsMatchIn(part)) {
                if (account.containsMatchIn(part)) bits = bits or BANK
                if (share.containsMatchIn(part) && !part.contains("dungmenh chia se")) bits = bits or SCREEN
                if (authentication.containsMatchIn(part)) bits = bits or CODE
                if (relay.containsMatchIn(part)) bits = bits or RELAY
                if (extortion.containsMatchIn(part)) bits = bits or BLACKMAIL
            }
            if (payment.containsMatchIn(part) || namedAmount.containsMatchIn(part)) bits = bits or MONEY
            if ((urgent.containsMatchIn(part) || plainPaymentRush.containsMatchIn(part)) && !routine.containsMatchIn(part)) bits = bits or RUSH
            if (!safeContext.containsMatchIn(part) && upfront.containsMatchIn(part)) bits = bits or FEE
            if (!safeContext.containsMatchIn(part) && payout.containsMatchIn(part)) bits = bits or BENEFIT
            if (contactChange.containsMatchIn(part) && !ignoredChange.containsMatchIn(part)) bits = bits or CHANGE
            if (avoidCheck.containsMatchIn(part)) bits = bits or AVOID
        }
        return bits
    }

    fun withdraws(body: String) = clauses(body).any { retracted.containsMatchIn(it) }

    fun contextNotice(bits: Int): ZaloNotice = when {
        bits and BANK != 0 && bits and SCREEN != 0 -> ZaloNotice.CONTROL
        bits and CODE != 0 && bits and RELAY != 0 -> ZaloNotice.SECRET
        bits and BLACKMAIL != 0 && bits and MONEY != 0 -> ZaloNotice.PAYMENT
        bits and FEE != 0 && bits and BENEFIT != 0 -> ZaloNotice.ADVANCE
        paymentAlert(bits) -> ZaloNotice.PAYMENT
        bits and MONEY != 0 && bits and (RUSH or CHANGE or AVOID) != 0 -> ZaloNotice.REVIEW
        else -> ZaloNotice.NONE
    }

    fun paymentFlags(body: String): Int = flags(clauses(body).filterNot {
        prevention.containsMatchIn(it) || reported.containsMatchIn(it) ||
            thirdPartyAdvice.containsMatchIn(it) || retracted.containsMatchIn(it)
    })

    fun classify(body: String, link: Risk?): ZaloNotice {
        val clauses = clauses(body)
        val active = clauses.filterNot { prevention.containsMatchIn(it) || thirdPartyAdvice.containsMatchIn(it) }
        val requests = active.filterNot { reported.containsMatchIn(it) }
        val actionable = requests.filterNot { safeContext.containsMatchIn(it) }
        if (actionable.any { secret.containsMatchIn(it) }) return ZaloNotice.SECRET
        val proposal = actionable.joinToString(" ")
        if (upfront.containsMatchIn(proposal) && payout.containsMatchIn(proposal)) return ZaloNotice.ADVANCE
        if (control.containsMatchIn(proposal)) return ZaloNotice.CONTROL
        val request = requests.joinToString(" ")
        val bits = flags(requests.filterNot { retracted.containsMatchIn(it) })
        val money = (bits and MONEY) != 0
        contextNotice(bits).takeIf { it.urgent }?.let { return it }
        val suspectLink = link == Risk.HIGH || link == Risk.CAUTION
        if (active.size == clauses.size &&
            (link == Risk.HIGH || suspectLink && action.containsMatchIn(request))) return ZaloNotice.LINK
        if (suspectLink || money && (bits and (RUSH or CHANGE or AVOID)) != 0) return ZaloNotice.REVIEW
        if (request.startsWith("[qc]") || commercial.containsMatchIn(request) ||
            offers.findAll(request).map { it.value }.distinct().take(2).count() == 2)
            return ZaloNotice.SPAM
        return ZaloNotice.NONE
    }
}

/** Only evidence bits, a salted conversation key and the start time live in RAM. */
internal class ZaloContextWindow {
    private val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val turns = linkedMapOf<String, Pair<Long, Int>>()

    // Legacy API for callers that only consume the PAYMENT signal.
    fun accept(thread: String?, body: String, elapsed: Long): Boolean =
        resolve(thread, body, elapsed, ZaloNotice.NONE) == ZaloNotice.PAYMENT

    fun resolve(thread: String?, body: String, elapsed: Long, direct: ZaloNotice): ZaloNotice {
        if (thread.isNullOrBlank()) return direct
        turns.entries.removeAll { elapsed - it.value.first !in 0 until 120_000L }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val id = digest.digest(thread.toByteArray()).toString(Charsets.ISO_8859_1)
        if (direct.urgent || ZaloContextPolicy.withdraws(body)) turns.remove(id)
        if (direct.urgent) return direct
        val flags = ZaloContextPolicy.paymentFlags(body)
        val old = turns[id]
        if (flags == 0 || (flags == 2 && old == null)) return direct
        val combined = flags or (old?.second ?: 0)
        val notice = ZaloContextPolicy.contextNotice(combined)
        if (notice.urgent) {
            turns.remove(id)
            return notice
        }
        if (turns.size >= 64 && old == null) turns.remove(turns.keys.first())
        turns[id] = (old?.first ?: elapsed) to combined
        return if (notice == ZaloNotice.REVIEW) notice else direct
    }

    fun clear() = turns.clear()
}
