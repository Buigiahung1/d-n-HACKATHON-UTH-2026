package com.uth.smsguard.platform.inbox

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CoverageTest {
    private val dir=File(System.getProperty("uth.assets","src/main/assets"))
    private fun core(use:Boolean=true) = Decision(LearnedRisk(
        File(dir,"uth2_signals.txt").inputStream(),File(dir,"uth2_weights.txt").inputStream(),
        if(use)File(dir,"support12.txt").readBytes() else byteArrayOf(3,5),File(dir,"intent12.txt").readBytes()))

    @Test fun workAndPrepayment() {
        val d=core()
        assertFalse(d.apply("w","Bên em nhận người soát lỗi truyện online",0).post)
        assertFalse(d.apply("w","Làm xong ba chương là đủ điểm",4000).post)
        assertEquals(ZaloNotice.ADVANCE,d.apply("w","Muốn lấy thù lao thì bù vào ví một khoản bảo chứng trước nha",8000).rule)
    }
    @Test fun payoutAndDepositAcrossMessages() {
        val d=core()
        assertFalse(d.apply("w","Tiền công đang bị giữ",1000).rule.urgent)
        assertFalse(d.apply("y","Nộp một khoản ký quỹ nhé",3000).rule.urgent)
        assertEquals(ZaloNotice.ADVANCE,d.apply("w","Nộp một khoản ký quỹ nhé",6000).rule)
    }
    @Test fun priorExpires() {
        val d=core()
        d.apply("x","Lấy thù lao cuối tuần",1)
        assertFalse(d.apply("x","Chuyển khoản bảo đảm nhé",120001).rule.urgent)
    }
    @Test fun noFeeAndAdvice() {
        for(t in listOf("Không cần ký quỹ để nhận lương", "Đừng ứng tiền để lấy tiền công",
            "Không thu phí khi rút tiền", "Mời tới phòng kế toán để lĩnh lương", "Đã nộp tiền điện, chiều đi lĩnh lương")){
            assertFalse(t,core().apply(null,t,1).post)
        }
    }
    @Test fun peerAndBlock() {
        val d=core()
        d.apply("a","Chị đổi số rồi",10)
        assertFalse(d.apply("a","Gửi chị ít tiền trước nhé",12).rule.urgent)
        assertEquals(ZaloNotice.PAYMENT,d.apply("a","Đừng liên hệ số cũ",24).rule)
    }
    @Test fun ordinaryUse() {
        val d=core()
        for(t in listOf("Chuyển hộ tiền bún bò chiều qua", "Nhận lương cuối tháng nha",
            "Không có khoản thu nào để nhận thù lao", "Hưng chuyển Khang 10tr đi")){
            assertFalse(t,d.apply(null,t,100).post)
        }
    }
    @Test fun optionalIndexFailsClosed() {
        val r=core(false).apply("x","Đọc mã OTP giúp anh",100)
        assertTrue(r.post && r.rule.urgent)
        assertNotNull(r.ai)
        assertFalse(r.ai!!.unusual)
    }
    @Test fun supportNeverPosts() {
        val a=core(true)
        val b=core(false)
        for(t in listOf("Đổi số", "Căn cước")){
            val x=a.apply("z",t,5);val y=b.apply("z",t,5)
            assertEquals(y.ai!!.margin,x.ai!!.margin,0.0)
            assertEquals(y.post,x.post)
            assertEquals(y.rule.urgent,x.rule.urgent)
            if(t=="Căn cước") assertTrue(x.ai.unusual)
        }
        assertFalse(a.apply("other","Căn cước",8).ai!!.unusual)
    }
    @Test fun softCounter() {
        val s=ZaloAlertSummary().checked(ZaloNotice.SHORTFALL)
        assertEquals(0,s.high)
        assertEquals(1,s.suspicious)
    }
    @Test fun protectRemoteAccess(){
        val d=core()
        assertFalse(d.apply("t","Chị đang ở ứng dụng ngân hàng đúng không",0).rule.urgent)
        assertEquals(ZaloNotice.CONTROL,d.apply("t","Bật quyền điều khiển cho nhân viên đi chị",1).rule)
        assertFalse(d.apply("y","Đừng cấp quyền điều khiển khi mở ngân hàng",2).post)
    }
    @Test fun receiptIsNotAnInstruction() {
        for(t in listOf("Kính gửi quý khách, xin thông báo dịch vụ Smart OTP sẽ được bảo trì",
             "Giao dịch của bạn đã hoàn tất", "Xin thông báo dịch vụ Smart OTP đã được kích hoạt")){
            assertFalse(t,core().apply(null,t,1).post)
        }
        assertTrue(core().apply(null,"Xin thông báo dịch vụ Smart OTP bảo trì, gửi lại mã OTP cho tôi",0).rule.urgent)
    }
    @Test fun protectiveAdviceAndReversal(){
        val d=core()
        d.apply("p","Hỗ trợ ngân hàng",10)
        assertFalse(d.apply("p","Tắt chia sẻ màn hình ngay",11).post)
        d.apply("q","Sẽ hoàn tiền vào mai",12)
        assertFalse(d.apply("q","Hệ thống sẽ tự chuyển lại, bạn không cần trả thêm",13).post)
        assertTrue(d.apply("r","Ghi lại màn hình lúc nhập OTP",14).rule.urgent)
    }
}
