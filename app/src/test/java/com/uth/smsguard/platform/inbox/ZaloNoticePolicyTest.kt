package com.uth.smsguard.platform.inbox

import org.junit.Assert.*
import org.junit.Test
import uth.antiscam.core.model.Risk

class ZaloNoticePolicyTest {
    @Test fun ordinaryAndHiddenPreviewsGiveSeparateFeedbackWithoutAlerts() {
        val stats = ZaloAlertSummary().checked(ZaloNotice.NONE).unreadable()
        assertEquals(1, stats.checked)
        assertEquals(1, stats.hidden)
        assertEquals(0, stats.high)
        assertEquals("", stats.advice)
        val more = stats.checked(ZaloNotice.SECRET).checked(ZaloNotice.NONE)
        assertEquals(3, more.checked)
        assertEquals(1, more.high)
        assertEquals(ZaloNotice.SECRET.advice, more.advice)
    }

    @Test fun expandedAndPlaceholderPreviewAreDistinguished() {
        assertEquals("Gửi OTP cho tôi", usablePreview("Gửi OTP cho tôi", "Tin nhắn mới"))
        assertEquals("Hẹn mai nhé", usablePreview(null, "Hẹn mai nhé"))
        assertNull(usablePreview("Bạn có một tin nhắn mới", null))
        assertNull(usablePreview(null, "3 tin nhắn mới"))
        assertNull(usablePreview(null, "  "))
        assertTrue(ZaloNoticePolicy.classify("Cho mình xin mã OTP", null).urgent)
        assertFalse(ZaloNoticePolicy.classify("Đừng cho người khác mã OTP", null).urgent)
    }

    @Test fun routineAndInformativeMessagesDoNotInterrupt() {
        for (body in listOf(
            "Hệ thống đã gửi mã OTP cho bạn.",
            "Mình đã chuyển khoản ngay sang tài khoản mới rồi.",
            "Không nên chia sẻ mã OTP với ai.",
            "Anh gửi em tài liệu hướng dẫn sử dụng OTP.",
            "Đối tác gửi báo giá và nhắc lịch họp lúc 9h."
        )) assertFalse(body, ZaloNoticePolicy.classify(body, null).urgent)
        assertTrue(ZaloNoticePolicy.classify("Đã gửi hợp đồng. Giờ gửi mình mã OTP nhé", null).urgent)
        assertTrue(ZaloNoticePolicy.classify("Gửi mã OTP cho anh ngay", null).urgent)
    }

    @Test fun conversationsAndSecurityAdviceStayQuiet() {
        listOf(
            "Mai đi ăn cơm nhé", "Anh đã chuyển khoản theo hợp đồng rồi nhé.",
            "Chuyển khoản tiền hàng giúp em theo hóa đơn như mọi tháng.",
            "Họp gấp, đừng gọi lúc này", "Mã OTP của bạn là 123456. Không cung cấp OTP cho ai.",
            "Đừng gửi mã OTP cho bất kỳ ai, kể cả người quen!",
            "Ngân hàng không bao giờ yêu cầu gửi OTP qua link.",
            "Cảnh báo lừa đảo: chuyển tiền gấp, đừng gọi lại.",
            "Bạn có một tin nhắn mới",
        ).forEach { assertEquals(ZaloNotice.NONE, ZaloNoticePolicy.classify(it, null)) }
        assertEquals(ZaloNotice.NONE, ZaloNoticePolicy.classify("Xem hợp đồng giúp tôi", Risk.NO_SIGNAL))
    }

    @Test fun promotionsAndUncertainRequestsDoNotBecomeScamAlerts() {
        assertEquals(ZaloNotice.SPAM, ZaloNoticePolicy.classify("Khuyến mãi, giảm giá 20%!", null))
        assertEquals(ZaloNotice.REVIEW, ZaloNoticePolicy.classify("Chuyển khoản gấp giúp chị", null))
        assertEquals(ZaloNotice.REVIEW, ZaloNoticePolicy.classify("File họp", Risk.CAUTION))
    }

    @Test fun alertNeedsAnActionAndCorroboratingSignals() {
        assertEquals(ZaloNotice.SECRET, ZaloNoticePolicy.classify("Gửi giúp mình mã OTP ngay", null))
        assertEquals(ZaloNotice.PAYMENT, ZaloNoticePolicy.classify("Đổi số rồi. Chuyển tiền gấp, đừng gọi.", null))
        assertEquals(ZaloNotice.PAYMENT, ZaloNoticePolicy.classify("Chuyen khoan ngay sang tai khoan moi", null))
        assertEquals(ZaloNotice.LINK, ZaloNoticePolicy.classify("Đăng nhập để xác minh", Risk.CAUTION))
        assertEquals(ZaloNotice.LINK, ZaloNoticePolicy.classify("Xem giúp", Risk.HIGH))
        assertEquals(ZaloNotice.SECRET, ZaloNoticePolicy.classify("Không sao đâu. Gửi OTP cho tôi", null))
    }

    @Test fun onlyFreshOptedInMessagesAreEligible() {
        assertFalse(ZaloNoticePolicy.isFresh(0, 500, 500))
        assertFalse(ZaloNoticePolicy.isFresh(500, 499, 501))
        assertFalse(ZaloNoticePolicy.isFresh(500, 501, 200_000))
        assertFalse(ZaloNoticePolicy.isFresh(500, 510, 509))
        assertTrue(ZaloNoticePolicy.isFresh(500, 501, 510))
    }

    @Test fun repeatsAreCollapsedButChangedContentAndOtherChatsSurvive() {
        val memory = ZaloNoticeWindow()
        assertTrue(memory.accept("a", "same", 0))
        assertFalse(memory.accept("a", "same", 500))
        assertTrue(memory.accept("b", "same", 500))
        assertTrue(memory.accept("a", "edit", 600))
        assertTrue(memory.accept("a", "same", 301_000))
        memory.clear()
        assertTrue(memory.accept("a", "same", 301_100))
    }

    @Test fun lowerPriorityEventsDoNotEraseUrgentAdvice() {
        val status = ZaloAlertSummary().add(ZaloNotice.SECRET).add(ZaloNotice.REVIEW).add(ZaloNotice.SPAM)
        assertEquals(1, status.high)
        assertEquals(1, status.spam)
        assertEquals(1, status.suspicious)
        assertEquals(ZaloNotice.SECRET.advice, status.advice)
        assertEquals(status, status.add(ZaloNotice.NONE))
    }
}
