package com.uth.smsguard.platform.inbox
import java.security.SecureRandom
import java.security.MessageDigest

// Passive witness. Receives only routing metadata and counters AFTER the normal decision.
// No test fixture, message text, click or synthetic message ever enters this object.
internal class LiveCheck(val start:Long,private val wall:Long) {
    private val salt=ByteArray(32).also { SecureRandom().nextBytes(it) }
    private var first:ByteArray?=null
    var count=0
        private set
    var outcome="WAIT"
        private set
    var seenBanner:Boolean?=null
        private set
    val done get()=outcome !in listOf("WAIT","MORE")
    private fun end(status:String){
        outcome=status
        first=null
        salt.fill(0)
    }
    fun timeout(now:Long){ if(!done && now-start>=120000L) end("EXPIRED") }
    fun record(received:Long,stamp:Long,thread:String?,used:Int?,urgent:Boolean,sent:Boolean){
        if(done || received<start || stamp<wall)return
        timeout(received)
        if(done)return
        count++
        if(thread.isNullOrBlank())return end("SINGLE")
        if(used==null)return end("NO_AI")
        val hash=MessageDigest.getInstance("SHA-256").run{update(salt);digest(thread.toByteArray())}
        if(count==1)first=hash
        if(!hash.contentEquals(first))return end("MIXED")
        if(used!=count)return end("HISTORY")
        if(urgent && count<3)return end("EARLY")
        if(count<3){outcome="MORE";return}
        end(if(!urgent)"NO_URGENT" else if(!sent)"BLOCKED" else "SUBMITTED")
    }
    fun confirm(value:Boolean){if(outcome=="SUBMITTED" && seenBanner==null)seenBanner=value}
    fun summary():String=when(outcome){
        "WAIT"->"Đang chờ tin thứ nhất. Nếu chưa thấy, kiểm tra Zalo có hiện thông báo chứa nội dung."
        "MORE"->"Đã xét "+count+"/3 tin. Chờ tin tiếp theo."
        "SINGLE"->"Chỉ đọc được tin đơn. Không đủ thông tin để ghép. Bạn có thể tự kiểm tra nhiều dòng."
        "NO_AI"->"Mô hình chưa xử lý được tin. Xem trạng thái H0."
        "MIXED"->"Có nhiều mã hội thoại. Hãy thử lại khi chỉ có một người gửi."
        "HISTORY"->"Ngữ cảnh cũ hoặc bị gián đoạn. Để cuộc trò chuyện nghỉ hơn 2 phút rồi thử lại."
        "EARLY"->"Có cảnh báo trước tin thứ ba. Kiểm tra lại thứ tự và các thông báo khác."
        "NO_URGENT"->"Đã ghép 3 lượt nhưng không có cảnh báo khẩn ở lượt cuối."
        "BLOCKED"->"Đã ghép 3 lượt. Android chưa nhận cảnh báo. Kiểm tra quyền phát."
        "EXPIRED"->"Hết 2 phút. Đã xét "+count+"/3 tin. Kiểm tra thông báo Zalo, nội dung ẩn và quyền chạy nền."
        else->when(seenBanner){
            true->"Đã ghép 3 lượt, gửi cảnh báo khẩn ở lượt 3 và bạn xác nhận đã thấy."
            false->"Đã gửi cảnh báo ở lượt 3 nhưng bạn chưa thấy. Xem khay thông báo và kênh cảnh báo khẩn."
            null->"Đã ghép 3 lượt và gửi cảnh báo khẩn ở lượt 3. Bạn có thấy thông báo AntiScam UTH không?"
        }
    }
}
