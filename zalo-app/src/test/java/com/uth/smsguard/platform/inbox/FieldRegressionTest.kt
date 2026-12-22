package com.uth.smsguard.platform.inbox
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FieldRegressionTest {
    private fun engine():Decision {
        val folder=File(System.getProperty("uth.assets","src/main/assets"))
        return Decision(LearnedRisk(File(folder,"uth2_signals.txt").inputStream(),File(folder,"uth2_weights.txt").inputStream(),File(folder,"support12.txt").readBytes(),File(folder,"intent12.txt").readBytes()))
    }
    @Test fun oldEventInBDoesNotEraseA(){
        val d=engine()
        d.apply("a","Tớ đổi số rồi",5000)
        d.apply("b","Đang học",3000)
        d.apply("a","Chuyển tiền giúp",5500)
        d.apply(null,"Tin rời tới trễ",2500)
        val last=d.apply("a","Đừng gọi xác minh",6000)
        assertEquals(3,last.ai!!.used)
        assertEquals(ZaloNotice.PAYMENT,last.rule)
    }
    @Test fun oldFeatureCannotSurviveByNewChat(){
        val d=engine()
        d.apply("a","Mình đổi tài khoản",5000)
        d.apply("a","Đang ăn trưa",70000)
        val o=d.apply("a","Chuyển tiền gấp",125000)
        assertEquals(2,o.ai!!.used)
        assertFalse(o.rule.urgent)
    }
    @Test fun noCrossPersonOrStaticAmount(){
        val d=engine()
        d.apply("a","Đang cần một khoản tiền",5000)
        assertFalse(d.apply("b","Còn thiếu 4 triệu",5100).post)
        val x=d.apply("a","Tôi vẫn thiếu 75 nghìn",6100)
        assertEquals(ZaloNotice.SHORTFALL,x.finalNotice)
        assertTrue(x.post)
        assertFalse(x.rule.urgent)
    }
    @Test fun codesAndAdvice(){
        for(text in listOf("Chuyển tiếp mã đăng nhập giúp tôi","Đọc giúp chị dãy số bảo mật mới hiện ra",
            "Chụp lại mã O.T.P cho mình", "Gửi O\u200bTP qua đây", "Gửi mã ＯＴＰ cho em")){
            assertEquals(text,ZaloNotice.SECRET,engine().apply(null,text,0).rule)
        }
        for(text in listOf("Đừng chuyển tiếp mã đăng nhập","Chớ tiết lộ mật khẩu", "Ngân hàng sẽ gửi mã OTP cho bạn",
            "Hệ thống gửi mã OTP để đăng nhập", "Đừng cung cấp mã bí mật cho người khác", "Gửi số ghế ngồi cho mình", "Mai nhắc đóng tiền ăn")){
            assertFalse(text,engine().apply(null,text,0).post)
        }
    }
    @Test fun bankingAndLegitimateRequests(){
        val d=engine()
        assertFalse(d.apply("a","Đóng phí giữ chỗ",0).rule.urgent)
        assertTrue(d.apply("a","Rồi mở khóa quyền rút tiền",100).rule.urgent)
        assertFalse(d.apply("b","Không nộp tiền để kích hoạt chức năng rút",200).post)
        assertTrue(d.apply("c","Bấm vào đây rồi nhập mã PIN",300).rule.urgent)
        assertFalse(d.apply("d","Chuyển tiền ăn trưa cho em nhé",400).post)
    }
    @Test fun distinguishAReasonFromAWarning(){
        val d=engine()
        for(text in listOf("Đọc mã OTP để hủy giao dịch","Chị cho em mã xác minh hệ thống vừa gửi",
            "Đừng cho ai biết nhưng gửi OTP cho tôi"))assertEquals(text,ZaloNotice.SECRET,d.apply(null,text,0).rule)
        for(text in listOf("Không cần gửi mật khẩu","Ngân hàng không bao giờ yêu cầu khách hàng gửi OTP",
            "Chỉ giúp cách đổi mật khẩu","Hủy giao dịch đi","Tớ vừa gửi mã OTP"))assertFalse(text,d.apply(null,text,0).post)
    }
    @Test fun alertAndDecisionDurationsAreDistinct(){
        var s=SessionStats()
        for (i in 1L..120L) s=s.add(Observation.SINGLE,i)
        s=s.add(Observation.POSTED,500).add(Observation.BLOCKED,999)
        assertEquals(100,s.decisionCount)
        assertEquals(70L,s.decisionPercentile(50))
        assertEquals(115L,s.decisionPercentile(95))
        assertEquals(1,s.sampleCount)
        assertEquals(500L,s.percentile(95))
    }
}
