package com.uth.smsguard
import com.uth.smsguard.platform.inbox.*
import org.junit.Assert.*
import org.junit.Test

class FeatureTest {
    @Test fun sms() {
        assertEquals(SmsKind.SERVICE,suggest("Goi cuoc di dong da gia han"))
        assertEquals(SmsKind.STATE,suggest("Thong bao dich vu cong"))
        assertEquals("Tự xưng cơ quan nhà nước",SmsKind.STATE.label)
        assertEquals(SmsKind.STATE,suggest("Thông báo dịch vụ công"))
        assertEquals(SmsKind.SERVICE,suggest("Viettel thông báo cước tháng"))
        assertEquals(SmsKind.SPAM,suggest("Khuyến mãi mua ngay"))
        assertEquals(SmsKind.RISK,suggest("Gửi mã OTP cho mình"))
        assertEquals(SmsKind.UNKNOWN,suggest("Chiều đi học"))
        assertFalse(maskSms("OTP 123 456").any { it.isDigit() })
    }
    @Test fun colors() {
        fun level(n:ZaloNotice)=Outcome(n,null,false,false).tone
        assertEquals(Tone.RED,level(ZaloNotice.SECRET))
        assertEquals(Tone.YELLOW,level(ZaloNotice.REVIEW))
        assertEquals(Tone.GREEN,level(ZaloNotice.NONE))
        assertEquals(Tone.GRAY,Outcome(ZaloNotice.NONE,null,true,false).tone)
        assertNull(displayName("OTP 123456"))
        assertEquals("Bạn thử",displayName("Bạn thử"))
    }
    @Test fun sourceBoundary() {
        val html="""<article><a href="/bai-viet/canh-bao-123"><h2 class="">Cảnh báo</h2></a><span>21/12/2026</span></article>"""
        assertEquals("21/12/2026",articles(html).single().date)
        assertTrue(articles(html.replace("/bai-viet/","https://invalid.example/bai-viet/")).isEmpty())
        assertTrue(articles(html.replace("21/12","31/02")).isEmpty())
        assertTrue(articles(html.replace("canh-bao","../")).isEmpty())
    }
}
