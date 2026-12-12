package com.uth.smsguard

import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

internal data class ScamNews(
    val title: String,
    val source: String,
    val date: String,
    val url: String,
    val publishedAt: Long
)

internal object ScamNewsRepository {
    private const val TAG = "ScamNews"
    private const val FEED_URL = "https://news.google.com/rss/search?q=site%3Abocongan.gov.vn+%28lua+dao+OR+canh+bao+OR+gia+mao+OR+chiem+doat+OR+OTP%29&hl=vi&gl=VN&ceid=VN%3Avi"
    private val keywords = listOf(
        "lừa đảo", "lua dao", "giả mạo", "gia mao", "chiếm đoạt", "chiem doat",
        "otp", "tài khoản ngân hàng", "tai khoan ngan hang", "đường link giả", "ứng dụng giả", "website giả"
    )
    private val inputDate = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
    private val outputDate = SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN"))

    fun latest(): List<ScamNews> {
        val connection = (URL(FEED_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("User-Agent", "AntiScamUTH/2.0 (Android RSS reader)")
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
        }
        try {
            val status = connection.responseCode
            require(status in 200..299) { "RSS HTTP $status" }
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(connection.inputStream, "UTF-8")
            }
            val results = mutableListOf<ScamNews>()
            var event = parser.eventType
            var rawCount = 0
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    rawCount++
                    try { parseItem(parser)?.let(results::add) }
                    catch (e: Exception) { Log.w(TAG, "Skipping malformed RSS item", e) }
                }
                event = parser.next()
            }
            val sorted = results.distinctBy { it.url }.sortedByDescending { it.publishedAt }.take(10)
            Log.i(TAG, "RSS HTTP $status url=$FEED_URL; items=$rawCount; relevant=${results.size}; shown=${sorted.size}")
            return sorted
        } finally { connection.disconnect() }
    }

    private fun parseItem(parser: XmlPullParser): ScamNews? {
        var title = ""
        var link = ""
        var dateText = ""
        var source = "Bộ Công an"
        val itemDepth = parser.depth
        var event: Int
        do {
            event = parser.next()
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.substringAfter(':')) {
                    "title" -> title = parser.nextText()
                    "link" -> link = parser.nextText()
                    "pubDate" -> dateText = parser.nextText()
                    "source" -> source = parser.nextText()
                }
            }
        } while (!(event == XmlPullParser.END_TAG && parser.depth == itemDepth))
        if (keywords.none(title.lowercase(Locale("vi", "VN"))::contains) || !link.startsWith("https://")) return null
        val published = inputDate.parse(dateText)?.time ?: return null
        return ScamNews(title.substringBefore(" - ").trim(), source.trim(), outputDate.format(published), link, published)
    }
}
