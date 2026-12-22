package com.uth.smsguard.platform.inbox

/** Counts only. No preview text, sender, thread key or time of day. Main thread use. */
internal enum class Observation {
    RECEIVED, SKIPPED, HIDDEN, EXTRACTED, DUPLICATE, SINGLE, ROUTABLE,
    REVIEW, HIGH, POSTED, BLOCKED, ERROR, MODEL, NUDGE, LINKED, HIGH_SENT, NUDGE_SENT, LATE, CAPPED, LOAN
}

internal data class SessionStats(
    val counts: Map<Observation, Int> = emptyMap(),
    private val postedMs: List<Long> = emptyList(),
    private val decisionMs: List<Long> = emptyList()
) {
    operator fun get(event: Observation) = counts[event] ?: 0
    fun add(event: Observation, ms: Long? = null): SessionStats {
        val samples = if (event == Observation.POSTED && ms != null && ms >= 0)
            (postedMs + ms).takeLast(100) else postedMs
        val decisions = if ((event==Observation.SINGLE || event==Observation.ROUTABLE) && ms!=null && ms>=0)
            (decisionMs + ms).takeLast(100) else decisionMs
        return SessionStats(counts + (event to (get(event) + 1)), samples, decisions)
    }

    val classified get() = get(Observation.SINGLE) + get(Observation.ROUTABLE)
    val sampleCount get() = postedMs.size
    val decisionCount get()=decisionMs.size
    fun decisionPercentile(percent:Int)=rank(decisionMs,percent)
    fun percentile(percent: Int)=rank(postedMs,percent)
    private fun rank(data:List<Long>,percent:Int):Long? {
        require(percent in 1..100)
        if (data.isEmpty()) return null
        return data.sorted()[(percent * data.size + 99) / 100 - 1]
    }

    fun display(): String = buildString {
        append("H0 đã xử lý "+get(Observation.MODEL)+" · Dùng từ 2 lượt "+get(Observation.LINKED)+"\n")
        append("Nhắc nhẹ "+get(Observation.NUDGE)+" · Nhắc đã gửi "+get(Observation.NUDGE_SENT)+" · Khẩn đã gửi "+get(Observation.HIGH_SENT)+"\n")
        append("Đến muộn "+get(Observation.LATE)+" · Ngoài giới hạn lô "+get(Observation.CAPPED)+"\n")
        append("Đã nhận ${get(Observation.RECEIVED)} · Ẩn ${get(Observation.HIDDEN)} · Bỏ qua ${get(Observation.SKIPPED)}\n")
        append("Đọc được ${get(Observation.EXTRACTED)} · Trùng ${get(Observation.DUPLICATE)} · Đã xét $classified\n")
        append("Tin đơn ${get(Observation.SINGLE)} · Đủ khóa ghép ${get(Observation.ROUTABLE)}\n")
        append("Cần kiểm tra ${get(Observation.REVIEW)} · Khẩn ${get(Observation.HIGH)}\n")
        append("Đã gửi hệ thống ${get(Observation.POSTED)} · Bị chặn ${get(Observation.BLOCKED)} · Lỗi ${get(Observation.ERROR)}")
        if(decisionCount>0){
            append("\nTừ khi nhận đến khi xét xong ($decisionCount lượt)\n")
            append("p50 "+decisionPercentile(50)+" ms · p95 "+decisionPercentile(95)+" ms")
        }
        if (sampleCount > 0) {
            append("\nTừ khi nhận đến khi gửi cho Android ($sampleCount lượt)\n")
            append("p50 ${percentile(50)} ms · p95 ${percentile(95)} ms")
        }
    }
}
