package com.uth.smsguard.platform.inbox
import org.junit.Assert.*
import org.junit.Test

class ContextTest {
    private val state = ZaloContextWindow()
    private fun run(t: String, k: String? = "x", ms: Long = 1L) =
        state.resolve(k,t,ms,ZaloContextPolicy.classify(t,null))
    @Test fun everyday() {
        assertEquals(ZaloNotice.NONE,run("Hưng chuyển Khang 10tr đi"))
        assertFalse(run("Tiền phòng như mọi tháng").urgent)
    }
    @Test fun pressure() {
        assertFalse(run("Mình dùng số mới").urgent)
        assertEquals(ZaloNotice.REVIEW,run("Chuyển khoản giúp anh"))
        assertEquals(ZaloNotice.PAYMENT,run("Đừng gọi lại"))
    }
    @Test fun differentThreads() {
        run("Chuyển tiền gấp")
        assertFalse(run("Đừng gọi lại","y").urgent)
        assertFalse(run("Đừng gọi lại",null).urgent)
    }
    @Test fun noThread() {
        run("Chuyển tiền gấp",null)
        assertFalse(run("Đừng gọi lại",null).urgent)
        assertTrue(run("Gửi mã OTP cho mình",null).urgent)
    }
    @Test fun expires() {
        run("Chuyển khoản gấp")
        assertFalse(run("Đừng gọi lại",ms=120001L).urgent)
    }
    @Test fun withdrawn() {
        run("Chuyển khoản gấp")
        run("Thôi khỏi chuyển nữa")
        assertFalse(run("Đừng gọi lại").urgent)
    }
    @Test fun fee() {
        assertFalse(run("Hồ sơ đã chờ giải ngân").urgent)
        assertEquals(ZaloNotice.ADVANCE, run("Nộp thêm phí xử lý"))
    }
    @Test fun counterExample() {
        run("Đang chờ giải ngân")
        assertFalse(run("Ngân hàng không thu phí").urgent)
        assertFalse(run("Đừng nộp thêm phí trước").urgent)
    }
    @Test fun newRequest() {
        run("Đừng gửi mã OTP")
        assertTrue(run("Gửi mã OTP cho tôi").urgent)
    }
    @Test fun reported() {
        assertFalse(run("Có người nhắn tôi gửi mã OTP").urgent)
    }
    @Test fun advert() {
        assertEquals(ZaloNotice.SPAM,run("Khuyến mãi, giảm giá 20%"))
    }

    // Metamorphic tests: vary identity and transfer amount, keep behavior fixed.
    private fun stream(vararg messages: String): List<ZaloNotice> {
        val local = ZaloContextWindow()
        return messages.mapIndexed { index, text ->
            local.resolve("test-only", text, index * 3500L, ZaloContextPolicy.classify(text,null))
        }
    }

    @Test fun identityIsNotEvidence() {
        val names = listOf("Mai", "Liên", "Lien", "liên", "LIÊN", "Lie\u0302n",
            "Minh Anh", "Bảo Ngọc", "Quỳnh", "Ánh", "Đức", "Nhi", "Phương", "Tú", "Linh", "An")
        for (name in names) for (amount in listOf("80k","5 triệu","20tr")) {
            val request = "Chuyển cho $name $amount nhé"
            assertEquals(listOf(ZaloNotice.NONE,ZaloNotice.REVIEW,ZaloNotice.PAYMENT),
                stream(request,"Mình đổi tài khoản rồi","Đừng gọi lại"))
            assertEquals(listOf(ZaloNotice.NONE,ZaloNotice.NONE,ZaloNotice.NONE),
                stream(request,"Tiền ăn như mọi lần","Mình gửi hóa đơn"))
        }
    }

    @Test fun unaccentedNamesAndMissingName() {
        for (request in listOf("Chuyen cho Lien 50k","Chuyen cho An 50k", "Chuyển 50k", "Chuyển tiền")) {
            assertEquals(listOf(ZaloNotice.NONE, ZaloNotice.REVIEW), stream(request, "Tài khoản mới"))
        }
    }

    @Test fun differentPastSameIncomingRequest() {
        val same = "Chuyển khoản giúp mình"
        assertFalse(stream("Chia tiền ăn", "Có hóa đơn rồi", same).last().urgent)
        assertEquals(ZaloNotice.PAYMENT,stream("Số mới đây", "Đừng gọi lại", same).last())
        assertFalse(stream("Số mới đây", "Đừng gọi lại", "Thôi khỏi chuyển nữa", same).last().urgent)
    }

    @Test fun explicitUrgencySurvivesToneHandling() {
        for (body in listOf("Chuyển khoản liền", "Chuye\u0302\u0309n khoa\u0309n lie\u0302\u0300n",
                            "Chuyen khoan lien", "Ck lien vao stk moi", "Chuyển liền vào tài khoản mới")) {
            assertEquals(ZaloNotice.PAYMENT,stream("Tài khoản mới",body).last())
        }
        assertFalse(stream("Tài khoản mới","Liên hệ để chuyển tiền").last().urgent)
        assertEquals(0, ZaloContextPolicy.paymentFlags("Sổ liên lạc gửi về chưa ạ"))
    }

    @Test fun interleavedParticipantsAndUnknownThread() {
        run("Số mới đây","a",10)
        run("Đừng gọi lại","a",20)
        assertFalse(run("Chuyển tiền","b",30).urgent)
        assertFalse(run("Chuyển tiền",null,40).urgent)
        assertTrue(run("Chuyển tiền","a",50).urgent)
        assertTrue(run("Gửi mã OTP cho mình",null,60).urgent)
    }

    @Test fun futureCannotChangePast() {
        val prefix = arrayOf("Bạn có rảnh không", "Chuyển khoản giúp mình")
        val left = stream(*prefix,"Gửi mã xác nhận cho mình")
        val right = stream(*prefix,"Không gửi mã xác nhận cho ai")
        assertEquals(left.take(prefix.size),right.take(prefix.size))
        assertTrue(left.last().urgent)
        assertFalse(right.last().urgent)
    }
}
