package com.uth.smsguard.kim

import java.net.IDN
import java.net.URI
import java.util.Locale
import uth.antiscam.core.model.Risk

/** Parses locally. Neither the URL nor the host is retained in evidence or sent for lookup. */
internal object LinkInspector {
    private enum class Flag(val kind: String, val label: String, val reason: String) {
        HOST("link_host", "tên miền", "Địa chỉ có tên miền hợp lệ về cú pháp. Chưa xác minh chủ sở hữu hay nội dung trang."),
        HTTP("link_http", "HTTP", "HTTP không mã hóa kết nối. Không nhập dữ liệu riêng tư."),
        IP("link_ip", "địa chỉ IP", "Địa chỉ dùng số IP thay vì tên miền của tổ chức."),
        SHORT("link_shortener", "rút gọn", "Liên kết rút gọn che điểm đến cuối. Hãy xin địa chỉ đầy đủ."),
        USER("link_userinfo", "có @", "Phần trước @ trong địa chỉ không phải máy chủ đích."),
        LOOKALIKE("link_lookalike", "tên miền dễ nhầm", "Tên miền có mã quốc tế hoặc chứa tên miền khác ở phía trước. Hãy đối chiếu phần cuối."),
        SENSITIVE("link_sensitive", "đăng nhập hoặc mã riêng", "Đường dẫn có dấu hiệu liên quan đến đăng nhập hoặc tham số nhạy cảm."),
        FILE("link_file", "tệp cài đặt", "Đường dẫn trỏ tới tệp cài đặt. Không cài ứng dụng từ tin nhắn."),
        INVALID("link_invalid", "sai định dạng", "Không đọc được địa chỉ đích. Hãy sao chép lại toàn bộ liên kết.")
    }

    private val candidate = Regex(
        """(?i)(?<![\p{L}\p{N}_.@-])(?:https?://|www\.|(?:[\p{L}\p{N}-]{1,63}\.){1,12}(?:[a-z]{2,24}|[0-9]{1,3})(?=[/?#:]|[.,;!)]?(?:\s|$)))[^\s<>]*"""
    )
    private val marker = Regex("""⟦Liên kết: ([^⟦⟧]{1,200})⟧""")
    private val address = Regex("""(?:\d{1,3}\.){3}\d{1,3}""")
    private val loginPath = Regex("""(?i)(?:^|/)(?:login|sign-in|signin|dang-nhap|verify|otp|password)(?:[./_-]|$)""")
    private val secretField = Regex("""(?i)(?:^|&)(?:otp|password|token|secret|session|pin|access_token)=""")
    private val installer = Regex("""(?i)\.(?:apk|xapk|exe|msi|scr)$""")
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "shorturl.at", "rebrand.ly")
    private val nestedDomain = Regex("""\.(?:(?:gov|com|edu|net|org)\.vn|(?:com|net|org)(?!\.[a-z]{2}$))\.""")
    private val attachment = Regex("""(?i)\.(?:pdf|docx?|xlsx?|pptx?|jpe?g|png|webp|mp[34]|txt|zip|apk|exe)$""")

    private fun isAddress(raw: String) = "://" in raw || raw.startsWith("www.", true) ||
        '/' in raw || !attachment.containsMatchIn(raw.trimEnd('.', ',', ';', '!', ')'))

    private fun flags(raw: String): Set<Flag> {
        val invalid = setOf(Flag.INVALID)
        val token = raw.trimEnd('.', ',', ';', '!', ')', '"', '\'', '»', '”')
        val uri = try {
            URI(if ("://" in token) token else "https://$token")
        } catch (_: java.net.URISyntaxException) { return invalid }
        val authority = uri.rawAuthority ?: return invalid
        val endpoint = authority.substringAfterLast('@')
        val ipv6 = endpoint.startsWith("[")
        val name = if (ipv6) endpoint.substringBefore(']') + "]" else endpoint.substringBefore(':')
        val suffix = endpoint.removePrefix(name)
        if (suffix.isNotEmpty() && (!suffix.startsWith(':') || suffix.drop(1).toIntOrNull() !in 1..65535)) return invalid
        val host = try {
            if (ipv6) name else IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).trimEnd('.').lowercase(Locale.ROOT)
        } catch (_: IllegalArgumentException) { return invalid }
        if (!ipv6 && (host.length > 253 || '.' !in host)) return invalid
        val ip = address.matches(host)
        if (ip && host.split('.').any { it.toInt() > 255 }) return invalid
        val found = linkedSetOf<Flag>()
        if (uri.scheme.equals("http", true)) found += Flag.HTTP
        if ('@' in authority) found += Flag.USER
        if (ip || ipv6) found += Flag.IP
        if (host.removePrefix("www.") in shorteners) found += Flag.SHORT
        if (host.split('.').any { it.startsWith("xn--") } || nestedDomain.containsMatchIn(host)) found += Flag.LOOKALIKE
        val path = uri.path.orEmpty()
        if (installer.containsMatchIn(path)) found += Flag.FILE
        if (secretField.containsMatchIn(uri.query.orEmpty()) || (found.isNotEmpty() && loginPath.containsMatchIn(path))) {
            found += Flag.SENSITIVE
        }
        return found.ifEmpty { setOf(Flag.HOST) }
    }

    private fun risk(flags: Set<Flag>): Risk = when {
        Flag.INVALID in flags -> Risk.INSUFFICIENT
        Flag.HOST in flags -> Risk.NO_SIGNAL
        (Flag.USER in flags || Flag.IP in flags || Flag.LOOKALIKE in flags) &&
            (Flag.SENSITIVE in flags || Flag.FILE in flags) -> Risk.HIGH
        else -> Risk.CAUTION
    }

    /** For transient notifications: no trust in user-supplied evidence markers. */
    fun rawRisk(text: String): Risk? = candidate.findAll(text).filter { isAddress(it.value) }.map { risk(flags(it.value)) }
        .maxByOrNull { priority(it) }

    private fun priority(risk: Risk) = when (risk) {
        Risk.HIGH -> 3
        Risk.CAUTION -> 2
        Risk.INSUFFICIENT -> 1
        Risk.NO_SIGNAL -> 0
    }
}
