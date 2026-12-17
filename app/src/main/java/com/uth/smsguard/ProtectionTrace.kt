package com.uth.smsguard

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Anonymous process counters only. No content, sender, identifiers or timestamps. */
internal class ProtectionTrace {
    enum class Step(val label: String) {
        RECEIVED("Nhận"), EXTRACTED("Đọc được"), HIDDEN("Thiếu nội dung"), SKIP("Bỏ qua"),
        DUPLICATE("Trùng"), QUEUED("Xếp hàng"), MODEL("Mô hình"), RULES("Luật"),
        FUSED("Tổng hợp"), HIGH("Nguy cơ cao"), POSTED("Đã yêu cầu Android báo"),
        MUTED("Bị chặn"), ERROR("Lỗi")
    }
    private val counts = MutableStateFlow<Map<Step,Int>>(emptyMap())
    fun hit(step: Step) = counts.update { it + (step to (it.getOrDefault(step,0)+1)) }
    fun clear() { counts.value = emptyMap() }

    @Composable fun Status(source: String) {
        val values by counts.collectAsStateWithLifecycle()
        val detail = Step.entries.filter { values.containsKey(it) }
            .joinToString(" · ") { it.label + ": " + values[it] }
        Text("$source · " + detail.ifEmpty { "Chưa nhận sự kiện mới" } +
            "\nChỉ tính từ khi ứng dụng chạy. Android có thể tắt tiếng thông báo.", color = UthMuted)
    }
    companion object {
        val sms = ProtectionTrace()
        val zalo = ProtectionTrace()
    }
}
