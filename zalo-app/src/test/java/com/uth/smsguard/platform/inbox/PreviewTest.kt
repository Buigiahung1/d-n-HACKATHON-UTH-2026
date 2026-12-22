package com.uth.smsguard.platform.inbox

import com.uth.smsguard.kim.LinkInspector
import org.junit.Assert.*
import org.junit.Test

class PreviewTest {
    @Test fun hiddenPreviewIsNotAnAllClear() {
        assertNull(usablePreview("Bạn có 2 tin nhắn mới", "Nội dung đã ẩn"))
        assertEquals("Nội dung thử", usablePreview("", " Nội dung thử "))
        assertEquals(4096, usablePreview("a".repeat(5000), null)?.length)
    }

    @Test fun updatesAreDeduplicatedWithoutStoringThePreview() {
        val seen = ZaloNoticeWindow()
        assertTrue(seen.accept("first", "tin thử", 100))
        assertFalse(seen.accept("first", "tin thử", 200))
        assertTrue(seen.accept("other", "tin thử", 200))
        assertTrue(seen.accept("first", "tin thử", 300100))
        seen.clear()
        assertTrue(seen.accept("first", "tin thử", 300101))
    }

    @Test fun refusesStaleAndPreConsentPreviews() {
        assertFalse(ZaloContextPolicy.isFresh(0, 300, 301))
        assertFalse(ZaloContextPolicy.isFresh(301, 300, 302))
        assertFalse(ZaloContextPolicy.isFresh(10, 300, 120301))
        assertTrue(ZaloContextPolicy.isFresh(10, 300, 301))
    }

    @Test fun localUrlSignalsAreNotAVerdictOnOrdinaryLinks() {
        fun decision(body: String) = ZaloContextPolicy.classify(body, LinkInspector.rawRisk(body))
        assertFalse(decision("Thông báo ở https://example.invalid/lich").urgent)
        assertEquals(ZaloNotice.LINK, decision("Cài ứng dụng http://192.0.2.1/client.apk"))
        assertEquals(ZaloNotice.SPAM, decision("Khuyến mãi, giảm giá 20%"))
    }
}
