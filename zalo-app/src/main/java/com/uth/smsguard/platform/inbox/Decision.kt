package com.uth.smsguard.platform.inbox

import com.uth.smsguard.kim.LinkInspector

internal data class Outcome(val rule:ZaloNotice, val ai:LearnedRisk.Result?, val failed:Boolean,
                            val aiNudge:Boolean, val borrow:Boolean=false,val fromIntent:Boolean=false) {
    val finalNotice get() = if(borrow) ZaloNotice.BORROW else if(aiNudge) ZaloNotice.MODEL else rule
    val post get() = rule.urgent || aiNudge || borrow || rule==ZaloNotice.SHORTFALL || rule==ZaloNotice.CODE_OFFER
    val unusual get()=rule==ZaloNotice.REVIEW && ai?.unusual==true && !post
    val label get()=when {
        rule.urgent -> "Dừng lại và xác minh"
        rule==ZaloNotice.CODE_OFFER -> "Kiểm tra trước khi mở mã hoặc liên kết"
        rule==ZaloNotice.SHORTFALL -> "Xác minh trước khi giúp tiền"
        borrow -> "Kiểm tra người mượn tiền"
        aiNudge -> "AI đề nghị kiểm tra"
        unusual -> "Chưa đủ cơ sở kết luận"
        rule == ZaloNotice.REVIEW -> "Cân nhắc xác minh"
        rule == ZaloNotice.SPAM -> "Có thể là quảng cáo"
        else -> "Chưa thấy dấu hiệu rõ"
    }
    val detail get()=finalNotice.advice.ifBlank { "Nội dung có thể chưa đầy đủ. Không thể xác minh người gửi." }
}

internal class Decision(private val model:LearnedRisk?) {
    private val contexts=ZaloContextWindow()
    fun apply(thread:String?, body:String, now:Long):Outcome {
        val signals=ZaloContextPolicy.inspect(body,LinkInspector.rawRisk(body))
        val rule=contexts.resolve(thread,now,signals)
        val ai=try { model?.step(thread,body,now) } catch (_:RuntimeException) { null }
        if(signals.withdraw) model?.forget(thread)
        if(rule==ZaloNotice.CODE_OFFER) return Outcome(rule,ai,model!=null && ai==null,false)
        // Never allow the learned signal to downgrade a high-risk rule or to raise an urgent alert alone.
        val nudge = !rule.urgent && rule!=ZaloNotice.SHORTFALL && ai!=null && ai.evidence && ai.margin>0.0 &&
                    !signals.precaution && !signals.withdraw
        val explain = rule==ZaloNotice.NONE && !signals.precaution && !signals.withdraw &&
            !signals.urgentLoan && !nudge && ai?.unusual==true
        // Additional detector can only nudge after an observable action plus pressure/incentive.
        // It never promotes an urgent alert, never trains on the device and never suppresses H0.
        val auxiliary = !rule.urgent && rule!=ZaloNotice.SPAM && rule!=ZaloNotice.SHORTFALL &&
            !signals.precaution && !signals.withdraw && !signals.urgentLoan && !nudge &&
            (ai?.auxiliary ?: Double.NEGATIVE_INFINITY)>0.0
        return Outcome(if(explain && !auxiliary) ZaloNotice.REVIEW else rule,ai,model!=null && ai==null,nudge || auxiliary,!rule.urgent && signals.urgentLoan,auxiliary)
    }
    fun expire(now:Long){contexts.prune(now);model?.prune(now)}
    fun clear(){ contexts.clear(); model?.clear() }
}

// Assemble routing metadata only when Android supplies a conversation shortcut and a
// stable sender identifier. Names, notification numbers and group titles are unsafe.
internal object Route {
    fun thread(shortcut:String?, senderKey:String?, senderUri:String?):String? {
        if(shortcut.isNullOrBlank() || shortcut.length>1024) return null
        val sender=when {
            !senderKey.isNullOrBlank() -> "k"+senderKey
            !senderUri.isNullOrBlank() -> "u"+senderUri
            else -> return null
        }
        if(sender.length>1025) return null
        return shortcut.length.toString()+":"+shortcut+sender
    }
    // Only for a MessagingStyle notification explicitly marked one-to-one.
    // A unique shortcut can then identify the chat when the sender key is missing.
    fun route(shortcut:String?, senderKey:String?, senderUri:String?, direct:Boolean):String? =
        thread(shortcut,senderKey,senderUri) ?: if (direct && !shortcut.isNullOrBlank() &&
                shortcut.length<=1024) "direct:"+shortcut else null

    fun delivery(postedKey:String, thread:String?, stamp:Long):String {
        val route=thread ?: postedKey
        return (if (thread==null) "n" else "t")+route.length+":"+route+":"+stamp
    }
}
