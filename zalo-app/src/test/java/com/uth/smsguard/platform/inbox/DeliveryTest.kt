package com.uth.smsguard.platform.inbox
import org.junit.Assert.*
import org.junit.Test
class DeliveryTest {
    private val q=Delivery()
    private fun send(key:String="z",thread:String?="A",body:String="Yêu cầu",at:Long=50)=
        q.accept(key,thread,body,at,20,500,1000)
    @Test fun lateHistoryAndReposts(){
        assertEquals(Dispatch.JOINABLE,send())
        assertEquals(Dispatch.DUPLICATE,send(key="updated"))
        assertEquals(Dispatch.LATE,send(at=40))
        assertEquals(Dispatch.JOINABLE,send(thread="B",at=40))
        assertEquals(Dispatch.JOINABLE,send(body="Tin thứ hai"))
    }
    @Test fun consentAndMissingKey(){
        assertEquals(Dispatch.STALE,send(at=5))
        assertEquals(Dispatch.STALE,send(at=600))
        assertEquals(Dispatch.SINGLE,send(thread=null))
        q.clear()
        assertEquals(Dispatch.SINGLE,send(thread=null))
    }
    @Test fun compareAttitude(){
        val d=Decision(null)
        assertFalse(d.apply("z","Chớ đọc mã OTP cho người khác",1).post)
        assertTrue(d.apply("z","Cho anh mật khẩu",2).post)
        assertFalse(d.apply("z","Người ta yêu cầu nộp phí mới nhận thưởng",3).post)
        assertTrue(d.apply("z","Chuyển tiền cho tài khoản mới ngay",4).post)
    }
}
