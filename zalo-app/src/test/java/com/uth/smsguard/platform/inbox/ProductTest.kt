package com.uth.smsguard.platform.inbox
import org.junit.Assert.*
import org.junit.Test

class ProductTest {
    private fun stream(vararg turns:String):List<Outcome>{
        val d=Decision(null)
        return turns.mapIndexed{j,t->d.apply("thread",t,j*1000L)}
    }
    @Test fun routedFallback(){
        assertNull(Route.route(null,"id",null,true))
        assertNull(Route.route("shortcut",null,null,false))
        assertNotNull(Route.route("shortcut",null,null,true))
        assertNotEquals(Route.route("a",null,null,true),Route.route("b",null,null,true))
        assertNotEquals(Route.route("a","b",null,false),Route.route("a",null,null,true))
    }
    @Test fun countRealOnly(){
        var c=SessionStats()
        assertEquals(ReadState.WAIT,readState(c))
        c=c.add(Observation.RECEIVED).add(Observation.HIDDEN)
        assertEquals(ReadState.GAP,readState(c))
        c=c.add(Observation.SINGLE)
        assertEquals(ReadState.SINGLE,readState(c))
        c=c.add(Observation.ROUTABLE)
        assertEquals(ReadState.ROUTED,readState(c))
        c=c.add(Observation.LINKED)
        assertEquals(ReadState.JOINED,readState(c))
    }
    @Test fun waitingIsNotProofOfProtection(){
        val empty=SessionStats()
        assertEquals("Chờ thông báo Zalo",readState(empty).text)
        assertEquals("Đã nhận · Chưa xét được",readState(empty.add(Observation.RECEIVED).add(Observation.HIDDEN)).text)
    }
    @Test fun codeAndPayoutInOneRequestNeedsVerification(){
        for(text in listOf("Nhấp vào mã dưới đây để lấy tiền", "Quét mã QR này để nhận tiền thưởng",
            "Bấm vào liên kết này để nhận tiền")){
            val out=LocalCheck.evaluate(text,false,Decision(null)).single()
            assertTrue(text,out.post)
            assertFalse(out.rule.urgent)
            assertTrue(out.reason.contains("nhận tiền"))
            assertTrue(out.detail.contains("chính thức"))
        }
        assertTrue(stream("Gửi mã xác nhận cho tôi").single().rule.urgent)
    }
    @Test fun doNotInferFraudFromAnIsolatedCodeOrWarning(){
        listOf("Đừng nhấp vào mã này để lấy tiền", "Không nên bấm vào mã để nhận tiền",
            "Ví dụ: quét mã QR này để nhận tiền", "Quét mã để xem thực đơn",
            "Mình đã nhận tiền", "Dùng mã giảm giá", "Quét mã thanh toán tiền ăn",
            "Tôi đã nhấp vào mã để nhận tiền", "Quét mã nhé. Hôm nay mình nhận tiền").forEach{
            assertFalse(it,stream(it).single().post)
        }
    }
    @Test fun ratingCannotRepeat(){
        val r=FieldReview().vote(true,true).vote(false,true)
        assertEquals(1,r.tp);assertEquals(0,r.fn)
        val s=r.next().vote(true,false).next().vote(false,false).next().vote(false,true)
        assertEquals(4,s.total);assertEquals(1,s.fp);assertEquals(1,s.fn);assertEquals(1,s.tn)
    }
    @Test fun loanWithoutSpecificName(){
        for(s in listOf("Bạn cho mình vay gấp 3 triệu", "Cho mượn tiền gấp với")){
            val o=stream(s).last()
            assertTrue(o.post);assertFalse(o.rule.urgent);assertEquals(ZaloNotice.BORROW,o.finalNotice)
        }
        for(s in listOf("Cho mượn sách gấp", "Mượn điện thoại một lát", "Chuyển tiền cơm 75k", "Đừng vay tiền gấp")){
            assertFalse(stream(s).last().post)
        }
    }
    @Test fun indirectCodeNeedsContext(){
        val m="Đọc sáu chữ số vừa nhận được cho mình"
        assertFalse(stream(m).last().post)
        assertEquals(ZaloNotice.SECRET,stream("Đang đăng nhập","Đọc sáu chữ số vừa nhận được cho mình").last().rule)
        assertFalse(stream("Đang đăng nhập","Không chuyển tiếp sáu số vừa hiện trên điện thoại").last().post)
    }
    @Test fun taskIncomeAndRefund(){
        assertFalse(stream("Đã chuyển tiền cho đơn rồi").last().rule.urgent)
        assertTrue(stream("Nạp vốn trước","Sau đó mới rút lương được").last().rule.urgent)
    }
    @Test fun explicitConsentToJoin(){
        val d=Decision(null)
        val r=LocalCheck.evaluate("Tôi mới đổi số\nChuyển khoản giúp tôi\nĐừng gọi",true,d)
        assertEquals(3,r.size);assertFalse(r.first().rule.urgent);assertTrue(r.last().rule.urgent)
        assertEquals(1,LocalCheck.evaluate("Lời chào\nTiếp theo",false,d).size)
        assertFalse(LocalCheck.evaluate("Đừng gọi",true,d).last().rule.urgent)
        assertTrue(runCatching{LocalCheck.evaluate("a\n".repeat(10),true,d)}.isFailure)
        assertTrue(runCatching{LocalCheck.evaluate("x".repeat(4097),false,d)}.isFailure)
    }
}
