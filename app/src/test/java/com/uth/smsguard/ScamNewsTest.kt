package com.uth.smsguard

import org.junit.Assert.*
import org.junit.Test

class ScamNewsTest {
    private fun rss(link: String, title: String = "Giả danh công an lừa đảo") =
        """<rss><channel><item><title>$title</title><link>$link</link>
            <pubDate>Thu, 17 Dec 26 10:15:28 +0700</pubDate>
            <description><![CDATA[<img src="https://outside.invalid/x">Không chuyển tiền]]></description>
        </item></channel></rss>"""

    @Test fun onlyPublisherAndScamStories() {
        val link = "https://thanhnien.vn/canh-bao.htm"
        val news = parseNews(NewsSource.TN, rss(link)).single()
        assertEquals("Giả danh", news.category)
        assertNull(news.image)
        assertEquals("Không chuyển tiền", news.summary)
        assertTrue(parseNews(NewsSource.TN, rss(link, "Giải bóng đá")).isEmpty())
        assertTrue(parseNews(NewsSource.TN, rss(link, "Trộm dây cáp điện, chiếm đoạt tài sản")).isEmpty())
        assertTrue(parseNews(NewsSource.TN, rss(link, "Lừa lấy trộm hai ô tô")).isEmpty())
        assertEquals("Lừa bán 'bùa yêu'", parseNews(NewsSource.TN,
            rss(link, "Lừa bán &amp;#039;bùa yêu&amp;#039;")).single().title)
        listOf("http://thanhnien.vn/a", "https://thanhnien.vn.evil.invalid/a",
            "https://outside.invalid@thanhnien.vn/a", "javascript:bad").forEach {
            assertTrue(parseNews(NewsSource.TN, rss(it)).isEmpty())
        }
        assertTrue(runCatching { parseNews(NewsSource.TN, "<!DOCTYPE rss>" + rss(link)) }.isFailure)
    }

    @Test fun datesAndOfficialCards() {
        assertEquals(newsDate("12/17/2026 10:15:28\u202fAM"), newsDate("Thu, 17 Dec 2026 10:15:28 +0700"))
        assertTrue(newsDate("Thu, 17 Dec 26 10:15:28 +0700") > 0)
        val card = """<article><a href="/bai-viet/canh-bao"><img src="https://bocongan.gov.vn/media/x.jpg"></a>
            <h2>Cảnh báo lừa đảo qua OTP</h2><p>Không cung cấp OTP</p><span>11/12/2026</span></article>"""
        val item = parseNews(NewsSource.BCA, card + card).single()
        assertEquals("OTP và tài khoản", item.category)
        assertEquals("https://www.mps.gov.vn/bai-viet/canh-bao", item.link)
        assertTrue(item.published > 0)
        assertTrue(runCatching { parseNews(NewsSource.BCA, "<html>blocked</html>") }.isFailure)
    }
}
