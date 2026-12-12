package uth.antiscam.demo

import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source

object DemoSamples {
    const val HIGH = "Gửi mã OTP cho nhân viên để mở khóa."
    const val CAUTION = "Hãy xử lý yêu cầu này ngay trong hôm nay."
    const val NO_SIGNAL = "Lịch phỏng vấn lúc 9 giờ tại phòng A."
    const val INSUFFICIENT = "Bạn kiểm tra giúp mình nhé."
    const val EMPTY = "   "

    internal val visibleText = setOf(HIGH, CAUTION, NO_SIGNAL, INSUFFICIENT)
}

/** Fixed results for synthetic samples used in UI previews. */
class FakeAnalyzer : Analyzer {
    override suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult =
        when (canonicalText) {
            DemoSamples.HIGH -> AnalysisResult(
                risk = Risk.HIGH,
                summary = "Tin nhắn yêu cầu cung cấp mã OTP.",
                signals = listOf(Signal(evidenceId, "otp_request", "Gửi mã OTP", "Yêu cầu tiết lộ mã xác thực.")),
                verificationSteps = listOf("Giữ bí mật mã OTP và xác minh qua kênh chính thức."),
                engineVersion = ENGINE_VERSION,
            )
            DemoSamples.CAUTION -> AnalysisResult(
                risk = Risk.CAUTION,
                summary = "Tin nhắn gây áp lực về thời gian.",
                signals = listOf(Signal(evidenceId, "urgency", "ngay trong hôm nay", "Thúc giục xử lý gấp.")),
                verificationSteps = listOf("Xác minh người gửi qua một kênh liên hệ đã biết."),
                engineVersion = ENGINE_VERSION,
            )
            DemoSamples.NO_SIGNAL -> AnalysisResult(
                risk = Risk.NO_SIGNAL,
                summary = "Chưa phát hiện dấu hiệu lừa đảo.",
                signals = emptyList(),
                verificationSteps = listOf("Đối chiếu lịch hẹn với người tổ chức nếu còn nghi ngờ."),
                engineVersion = ENGINE_VERSION,
            )
            else -> AnalysisResult(
                risk = Risk.INSUFFICIENT,
                summary = "Chưa đủ căn cứ để đánh giá nội dung.",
                signals = emptyList(),
                verificationSteps = listOf("Xác minh nguồn gửi và bổ sung nội dung liên quan."),
                engineVersion = ENGINE_VERSION,
            )
        }

    private companion object {
        const val ENGINE_VERSION = "demo-fixtures-v1"
    }
}
