package com.uth.smsguard.platform.inbox

import java.net.URI
import java.text.Normalizer
import java.util.Locale

internal enum class OfficialSource(
    val label: String,
    val packageName: String,
    val smsSender: String,
    val domains: Set<String>,
) {
    VNEID("VNeID", "com.vnid", "VNEID", setOf("vneid.gov.vn", "dancuquocgia.gov.vn")),
    VSSID("VssID", "com.bhxhapp", "BHXHVN", setOf("baohiemxahoi.gov.vn", "vss.gov.vn")),
}

internal enum class NoticeChannel { SMS, APP }

internal object OfficialSources {
    const val PLAY_STORE = "com.android.vending"

    private val link = Regex("""(?i)(?:[a-z][a-z0-9+.-]*://|\bwww\.)[^\s<>]+""")
    private val contactNumber = Regex("""(?<!\p{Nd})\+?\p{Nd}[\p{Nd} .()-]{2,}\p{Nd}(?!\p{Nd})""")
    private val address = Regex("""[\p{L}\p{N}._%+-]+@[\p{L}\p{N}.-]+\.[\p{L}]{2,}""")
    private val credentials = Regex("""\b(?:otp|pin|mat khau|ma (?:xac thuc|dang nhap)|verification code|passcode|password)\b""")
    private val marks = Regex("\\p{M}+")

    fun forPackage(packageName: String): OfficialSource? =
        OfficialSource.entries.firstOrNull { it.packageName == packageName }

    fun forSender(sender: String?): OfficialSource? {
        val brand = sender?.trim()?.uppercase(Locale.ROOT) ?: return null
        return OfficialSource.entries.firstOrNull { it.smsSender == brand }
    }

    fun forSms(sender: String?, text: String): OfficialSource? {
        val source = forSender(sender) ?: return null
        if (text.isBlank()) return null
        if (link.findAll(text).any { !isOfficialLink(it.value, source) }) return null
        return source
    }

    fun redact(title: String, body: String): Pair<String, String> {
        val searchable = Normalizer.normalize("$title\n$body", Normalizer.Form.NFD)
            .replace(marks, "").lowercase(Locale.ROOT).replace('đ', 'd')
        if (credentials.containsMatchIn(searchable)) {
            return "Thông báo xác thực" to "Mở ứng dụng hoặc tin nhắn nguồn để xem nội dung bảo mật."
        }
        return mask(title) to mask(body)
    }

    private fun isOfficialLink(raw: String, source: OfficialSource): Boolean {
        val uri = runCatching { URI(raw.trimEnd('.', ',', ')', ']', ';', '!', '?')) }.getOrNull()
            ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
            source.domains.any { host == it || host.endsWith(".$it") }
    }

    private fun mask(text: String): String =
        text.replace(link, "[đã ẩn đường dẫn]")
            .replace(address, "[đã ẩn email]")
            .replace(contactNumber) { if (it.value.count(Char::isDigit) >= 4) "[đã ẩn số]" else it.value }
}
