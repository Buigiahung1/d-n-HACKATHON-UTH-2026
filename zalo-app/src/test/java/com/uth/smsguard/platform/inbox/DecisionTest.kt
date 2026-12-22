package com.uth.smsguard.platform.inbox
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DecisionTest {
    private fun engine(): Decision {
        val base = File(System.getProperty("uth.assets","src/main/assets"))
        return Decision(LearnedRisk(File(base,"uth2_signals.txt").inputStream(),File(base,"uth2_weights.txt").inputStream(),File(base,"support12.txt").readBytes(),File(base,"intent12.txt").readBytes()))
    }
    @Test fun groupDoesNotMergeSenders() {
        assertNull(Route.thread(null,"x",null))
        assertNull(Route.thread("x",null,null))
        assertNotEquals(Route.thread("t","u",null),Route.thread("t","v",null))
        assertNotEquals(Route.thread("t","u",null),Route.thread("t",null,"u"))
        assertNotEquals(Route.thread("a","bc",null),Route.thread("ab","c",null))
        val a=Route.thread("chat","s",null)
        assertEquals(Route.delivery("x",a,3),Route.delivery("y",a,3))
        assertNotEquals(Route.delivery("x",null,3),Route.delivery("y",null,3))
    }
    @Test fun receiverIsNotProof() {
        val d=engine()
        listOf("Hưng chuyển Khang 10tr đi","Cô nhờ chuyển 200k tiền ăn","Đừng chia sẻ mật khẩu",
            "Buổi học có ví dụ “Gửi OTP cho anh” là dấu hiệu lừa đảo","Dùng tiền mặt trả sau nhé").forEach {
            assertFalse(it,d.apply(null,it,5).post)
        }
    }
    @Test fun keepUrgentWithoutFile() {
        val a=Decision(null).apply(null,"Cho mình mã xác thực",0)
        assertTrue(a.post && a.rule.urgent && a.ai==null)
    }
    @Test fun noLinkingWhenUntrusted() {
        val d=engine()
        d.apply("x","Mới đổi số",1)
        d.apply("x","Đừng hỏi ai",2)
        assertEquals(1,d.apply("y","Chuyển tiền",3).ai!!.used)
        assertFalse(d.apply(null,"Chuyển tiền",4).post)
        val a=d.apply("x","Chuyển tiền",5)
        assertTrue(a.rule.urgent)
        assertEquals(3,a.ai!!.used)
        d.expire(120006)
        assertEquals(1,d.apply("x","Chuyển tiền",120007).ai!!.used)
    }
    @Test fun retractOrClear() {
        val d=engine()
        d.apply("a","Vừa đổi tài khoản",1)
        d.apply("a","Đừng chuyển nữa",2)
        assertEquals(1,d.apply("a","Chuyển tiền",3).ai!!.used)
        d.clear()
        assertEquals(1,d.apply("a","Đừng gọi",4).ai!!.used)
    }
    @Test fun secondPayment() {
        val d=engine()
        val a=d.apply("a","Nộp lại tiền để hoàn tiền đặt phòng",9)
        assertEquals(ZaloNotice.REPEAT,a.rule)
        assertFalse(d.apply("b","Đừng nộp lại tiền để hoàn tiền",10).post)
        assertFalse(d.apply("z","Khách được hoàn tiền tự động",11).rule.urgent)
    }
    @Test fun urgencyNotOverridden() {
        val d=engine()
        assertEquals(ZaloNotice.APPROVAL,d.apply(null,"Quét mã đăng nhập trên máy khác giúp",8).finalNotice)
        assertEquals(ZaloNotice.SECRET,d.apply(null,"Gửi mã OTP nhé",10).finalNotice)
        assertFalse(d.apply(null,"Không quét mã đăng nhập trên máy khác",11).post)
    }
    @Test fun guardAndFreshRequest() {
        val d=engine()
        assertFalse(d.apply("a","Đừng gửi mật khẩu",10).post)
        assertTrue(d.apply("a","Đừng gửi mã cho họ. Gửi OTP cho tôi ngay",12).rule.urgent)
    }
}
