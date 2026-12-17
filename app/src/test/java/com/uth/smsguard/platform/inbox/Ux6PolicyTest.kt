package com.uth.smsguard.platform.inbox

import org.junit.Assert.*
import org.junit.Test

class Ux6PolicyTest {
    @Test fun riskyRequestsAndBenignAdvice() {
        for (s in listOf("Xin mã OTP để xác minh", "Đọc giúp anh mã xác nhận", "Chụp màn hình gửi mã đăng nhập cho mình",
            "Chuyển giúp anh 5 triệu ngay, đừng gọi lại", "Ck liền vào stk mới", "Gửi O T P cho em")) {
            assertTrue(s, ZaloNoticePolicy.classify(s, null).urgent)
        }
        for (s in listOf("Không bao giờ đọc mã xác nhận", "Đừng bao giờ gửi mã OTP", "Chúng tôi không yêu cầu cung cấp OTP",
            "Vừa chuyển khoản xong, tài khoản mới nhận ngay", "Mình gửi hướng dẫn lấy mã OTP", "Đề phòng người xin mã OTP",
            "Cuộc họp gấp, đừng gọi", "Xin mã giảm giá")) assertFalse(s, ZaloNoticePolicy.classify(s, null).urgent)
    }

    @Test fun separatedSignalsExpireAndDoNotMix() {
        val window = ConversationSignals()
        fun turn(id: String?, text: String, at: Long) = window.accept(id, text, at)
        assertFalse(turn("a", "Anh đổi số rồi", 100))
        assertFalse(turn("b", "Chuyển khoản gấp", 200))
        assertTrue(turn("a", "Chuyển khoản gấp", 300))
        assertFalse(turn("a", "Mai gặp lại", 350))
        assertFalse(turn(null, "Đừng gọi", 400))
        assertFalse(turn(null, "Chuyển tiền ngay", 410))
        assertFalse(turn("c", "Giữ bí mật", 500))
        assertFalse(turn("c", "Chuyển tiền ngay", 130000))
        assertFalse(turn("d", "Đừng gọi", 130100))
        window.clear()
        assertFalse(turn("d", "Chuyển tiền ngay", 130110))
        assertFalse(turn("e", "Chuyển tiền ngay", 130200))
        assertFalse(turn("e", "Cảnh báo lừa đảo: tài khoản mới", 130210))
        assertTrue(turn("e", "Đừng gọi", 130220))
        assertFalse(turn("f", "Tài khoản mới", 131000))
        assertFalse(turn("f", "Chuyển tiền", 132000))
        assertTrue(turn("f", "Gấp nhé", 133000))
        assertFalse(turn("g", "Tài khoản mới, liên hệ để chuyển khoản", 134000))
    }

    @Test fun hiddenAndEmptyPreviewFallback() {
        assertNull(usablePreview("Nội dung tin nhắn đã được ẩn", "Bạn có tin nhắn mới."))
        assertEquals("Xin mã OTP", usablePreview("Tin nhắn đã ẩn", "Xin mã OTP"))
    }
}
