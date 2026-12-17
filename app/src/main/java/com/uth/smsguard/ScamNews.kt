package com.uth.smsguard

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

internal enum class NewsSource(val label: String, val feed: String, val images: Set<String>) {
    BCA("Bộ Công an", "https://www.mps.gov.vn/chuyen-muc/canh-bao-toi-pham-1750063351",
        setOf("bocongan.gov.vn", "www.bocongan.gov.vn", "www.mps.gov.vn")),
    VNE("VnExpress", "https://vnexpress.net/rss/phap-luat.rss",
        setOf("i1-vnexpress.vnecdn.net", "i2-vnexpress.vnecdn.net")),
    TT("Tuổi Trẻ", "https://tuoitre.vn/rss/phap-luat.rss", setOf("cdn.tuoitre.vn", "cdn2.tuoitre.vn")),
    TN("Thanh Niên", "https://thanhnien.vn/rss/thoi-su/phap-luat.rss",
        setOf("images.thanhnien.vn", "images2.thanhnien.vn"));

    fun accepts(value: String, image: Boolean = false): Boolean = runCatching {
        val url = URI(value)
        value.length <= 2048 && url.scheme == "https" && url.rawUserInfo == null && url.port == -1 &&
            url.rawAuthority == url.host && url.path.startsWith("/") &&
            if (image) url.host in images else url.host == URI(feed).host &&
                (this != BCA || url.path.startsWith("/bai-viet/"))
    }.getOrDefault(false)
}

internal data class NewsItem(val source: NewsSource, val title: String, val summary: String,
    val link: String, val image: String?, val published: Long, val category: String)

internal fun newsDate(raw: String): Long {
    val text = raw.trim().replace('\u202f', ' ').replace('\u00a0', ' ')
    val format = when {
        text.contains("AM") || text.contains("PM") -> "M/d/yyyy h:mm:ss a"
        text.contains("/") -> "dd/MM/yyyy"
        else -> "EEE, dd MMM yy HH:mm:ss Z"
    }
    return runCatching {
        SimpleDateFormat(format, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
            isLenient = false
        }.parse(text)?.time ?: 0L
    }.getOrDefault(0L)
}

private val imageTag = Regex("""(?i)<img\b[^>]*?\bsrc=["']([^"']+)""")
private val tags = Regex("<[^>]{1,4096}>")
private val entities = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "nbsp" to " ",
    "apos" to "'", "#39" to "'", "#039" to "'", "agrave" to "à", "aacute" to "á", "acirc" to "â",
    "atilde" to "ã", "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "iacute" to "í",
    "igrave" to "ì", "oacute" to "ó", "ograve" to "ò", "ocirc" to "ô", "otilde" to "õ",
    "uacute" to "ú", "ugrave" to "ù", "yacute" to "ý", "ndash" to "–", "hellip" to "…")
private fun plain(raw: String) = Regex("&([A-Za-z0-9#]+);").replace(tags.replace(raw, " ")) {
    val key = it.groupValues[1]
    entities[key.lowercase()]?.let { s -> if (key.first().isUpperCase()) s.uppercase() else s } ?: it.value
}.replace(Regex("\\s+"), " ").trim()

internal fun newsCategory(text: String): String? {
    val s = text.lowercase()
    val fraud = listOf("lừa đảo", "lừa chiếm", "lừa bán", "lừa chuyển", "lừa nộp",
        "lừa tiền", "phishing", "bắt cóc online", "bẫy đầu tư").any { it in s }
    if (!fraud && (Regex("lấy trộm|trộm cắp|đánh cắp.{0,18}(xe|ô tô|ôtô)").containsMatchIn(s) ||
            listOf("giả danh", "giả mạo", "mạo danh").none { it in s })) return null
    return when {
        listOf("giả danh", "mạo danh", "giả mạo").any { it in s } -> "Giả danh"
        "otp" in s || "tài khoản" in s -> "OTP và tài khoản"
        "đầu tư" in s || "tiền ảo" in s -> "Đầu tư"
        "việc làm" in s || "tuyển dụng" in s -> "Việc làm"
        "bắt cóc" in s -> "Bắt cóc trực tuyến"
        "đường link" in s || "phishing" in s -> "Liên kết giả"
        else -> "Cảnh báo lừa đảo"
    }
}

internal fun parseNews(source: NewsSource, body: String): List<NewsItem> {
    require(body.length in 1..1_500_000)
    val items = mutableListOf<NewsItem>()
    fun add(title: String, description: String, link: String, image: String?, date: String) {
        if (!source.accepts(link)) return
        val headline = plain(title).take(280)
        val summary = plain(description).take(700)
        val category = newsCategory("$headline $summary") ?: return
        val time = newsDate(date)
        if (headline.isBlank() || time <= 0) return
        items += NewsItem(source, headline, summary, link,
            image?.replace("&amp;", "&")?.takeIf { source.accepts(it, true) }, time, category)
    }
    if (source == NewsSource.BCA) {
        val cards = body.split("<article", limit = 101).drop(1)
        require(cards.isNotEmpty())
        for (part in cards) {
            val card = part.substringBefore("</article>").take(30000)
            fun field(pattern: String) = Regex(pattern, RegexOption.DOT_MATCHES_ALL).find(card)?.groupValues?.get(1).orEmpty()
            val path = field("""href="(/bai-viet/[^"]+)"""")
            add(field("<h2[^>]*>(.*?)</h2>"), field("<p[^>]*>(.*?)</p>"),
                "https://www.mps.gov.vn$path", imageTag.find(card)?.groupValues?.get(1),
                field("""<span[^>]*>\s*(\d{2}/\d{2}/\d{4})\s*</span>"""))
        }
    } else {
        require(!body.contains("<!DOCTYPE", true) && !body.contains("<!ENTITY", true))
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw IllegalArgumentException("External entity") }
        val doc = builder.parse(InputSource(StringReader(body.removePrefix("\uFEFF"))))
        require(doc.documentElement.tagName == "rss")
        val nodes = doc.getElementsByTagName("item")
        require(nodes.length > 0)
        for (index in 0 until minOf(nodes.length, 100)) {
            val item = nodes.item(index) as Element
            fun field(name: String) = item.getElementsByTagName(name).item(0)?.textContent.orEmpty().trim()
            val description = field("description")
            val image = (item.getElementsByTagName("enclosure").item(0) as? Element)?.getAttribute("url")
                ?: imageTag.find(description)?.groupValues?.get(1)
            add(field("title"), description, field("link"), image, field("pubDate"))
        }
    }
    return items.distinctBy { it.link }.sortedByDescending { it.published }.take(6)
}
