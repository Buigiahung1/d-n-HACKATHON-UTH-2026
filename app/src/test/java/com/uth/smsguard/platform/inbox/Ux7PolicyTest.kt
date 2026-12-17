package com.uth.smsguard.platform.inbox

import org.junit.Assert.*
import org.junit.Test

class Ux7PolicyTest {
    @Test fun warningsAndRecoveryGuidesAreNotRequests() {
        for (body in listOf("Không xin mã OTP của khách hàng", "Mình gửi hướng dẫn đổi mật khẩu",
            "Đừng chụp mã OTP cho người khác", "Đọc hướng dẫn bảo vệ mật khẩu trước khi dùng")) {
            assertFalse(body, ZaloNoticePolicy.classify(body, null).urgent)
        }
    }

    @Test fun requestsAndPrepaymentTraps() {
        for (body in listOf("Nhắn lại mã OTP cho bên em", "Chụp mã xác thực gửi qua đây",
            "Nộp phí trước để giải ngân khoản vay", "Để rút tiền bạn phải đóng thêm phí",
            "Cài phần mềm điều khiển từ xa rồi bật trợ năng")) {
            assertTrue(body, ZaloNoticePolicy.classify(body, null).urgent)
        }
        assertFalse(ZaloNoticePolicy.classify("Nộp phí giữ xe tháng tới", null).urgent)
        assertFalse(ZaloNoticePolicy.classify("Cảnh giác: nộp phí trước để giải ngân", null).urgent)
    }
}
