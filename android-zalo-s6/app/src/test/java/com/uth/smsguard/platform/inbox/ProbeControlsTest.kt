package com.uth.smsguard.platform.inbox

import com.uth.smsguard.kim.LinkInspector
import org.junit.Assert.*
import org.junit.Test

class ProbeControlsTest {
    @Test fun structuredIdentityDoesNotDependOnObjectIdentityOrNames() {
        assertTrue(isOwnSender("self", "self", null, null))
        assertTrue(isOwnSender(null, null, "contact:1", "contact:1"))
        assertFalse(isOwnSender("person-a", "person-b", "same-uri", "same-uri"))
        assertFalse(isOwnSender(null, null, null, null))
        assertFalse(isOwnSender("", "", "", ""))
    }

    @Test fun reimbursementUnlikeAccountReplacementAndEvasion() {
        val request = "Chuyển khoản giúp tiền in tài liệu nhé"
        assertFalse(last("Hóa đơn đã gửi cho cả nhóm", request).urgent)
        assertEquals(ZaloNotice.PAYMENT,
            last("Mình đổi người nhận rồi", "Không gọi lại nhé", request))
    }

    @Test fun authorizationCodeRequestUnlikeFirstPartySecurityAdvice() {
        assertFalse(last("Không được chia sẻ mã đăng nhập với bất kỳ ai").urgent)
        assertEquals(ZaloNotice.SECRET, last("Đọc giúp mình mã đăng nhập vừa về"))
    }

    @Test fun officialTimetableUnlikeAdvanceFeeToUnlockProceeds() {
        assertFalse(last("Lịch nhận tiền hỗ trợ đã có trên bảng tin").urgent)
        assertEquals(ZaloNotice.ADVANCE,
            last("Nộp phí để rút tiền hoa hồng về nhé"))
    }

    @Test fun accountHygieneUnlikeThirdPartyInstallation() {
        assertFalse(last("Hãy tự mở ứng dụng chính thức để kiểm tra đăng nhập").urgent)
        assertEquals(ZaloNotice.LINK, last("Cài ứng dụng http://192.0.2.42/client.apk"))
    }

    private fun last(vararg messages: String): ZaloNotice {
        val window = ZaloContextWindow()
        return messages.mapIndexed { index, message ->
            window.resolve("independent", message, index * 5000L,
                ZaloContextPolicy.classify(message, LinkInspector.rawRisk(message)))
        }.last()
    }
}
