package com.uth.smsguard.platform.inbox

/** Counts only. No preview text, sender, thread key or time of day. Main thread use. */
internal enum class Observation {
    RECEIVED, SKIPPED, HIDDEN, EXTRACTED, DUPLICATE, SINGLE, ROUTABLE,
    REVIEW, HIGH, POSTED, BLOCKED, ERROR
}

internal data class SessionStats(
    val counts: Map<Observation, Int> = emptyMap(),
    private val postedMs: List<Long> = emptyList()
) {
    operator fun get(event: Observation) = counts[event] ?: 0
    fun add(event: Observation, ms: Long? = null): SessionStats {
        val samples = if (event == Observation.POSTED && ms != null && ms >= 0)
            (postedMs + ms).takeLast(100) else postedMs
        return SessionStats(counts + (event to (get(event) + 1)), samples)
    }

    val classified get() = get(Observation.SINGLE) + get(Observation.ROUTABLE)
    val sampleCount get() = postedMs.size
    fun percentile(percent: Int): Long? {
        require(percent in 1..100)
        if (postedMs.isEmpty()) return null
        return postedMs.sorted()[(percent * postedMs.size + 99) / 100 - 1]
    }

    fun display(): String = buildString {
        append("Đã nhận ${get(Observation.RECEIVED)} · Ẩn ${get(Observation.HIDDEN)} · Bỏ qua ${get(Observation.SKIPPED)}\n")
        append("Đọc được ${get(Observation.EXTRACTED)} · Trùng ${get(Observation.DUPLICATE)} · Đã xét $classified\n")
        append("Tin đơn ${get(Observation.SINGLE)} · Đủ khóa ghép ${get(Observation.ROUTABLE)}\n")
        append("Cần kiểm tra ${get(Observation.REVIEW)} · Khẩn ${get(Observation.HIGH)}\n")
        append("Đã gửi hệ thống ${get(Observation.POSTED)} · Bị chặn ${get(Observation.BLOCKED)} · Lỗi ${get(Observation.ERROR)}")
        if (sampleCount > 0) {
            append("\nTừ khi nhận đến khi gửi cho Android ($sampleCount lượt)\n")
            append("p50 ${percentile(50)} ms · p95 ${percentile(95)} ms")
        }
    }
}
