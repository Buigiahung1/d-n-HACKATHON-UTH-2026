package com.uth.smsguard.analysis

import java.time.Instant

data class SmsInput(
    val body: String,
    val sender: String? = null,
    val receivedAt: Instant = Instant.now(),
)

enum class RiskLevel(val label: String) {
    SUSPICIOUS("Đáng ngờ"),
    NO_CLEAR_SIGN("Chưa thấy dấu hiệu rõ"),
    UNAVAILABLE("Chưa phân tích được"),
}

data class AnalysisResult(
    val riskLevel: RiskLevel,
    val reasons: List<String>,
    val recommendedAction: String,
)

interface SmsAnalyzer {
    fun analyze(input: SmsInput): AnalysisResult
}

/** Demo-only analyzer. It never opens links or executes instructions from SMS content. */
class RuleBasedSmsAnalyzer : SmsAnalyzer {
    private val pressure = Regex("(?i)khẩn|ngay lập tức|sắp bị khóa|hết hạn|xác minh|verify|urgent")
    private val link = Regex("(?i)https?://|www\\.")
    private val sensitive = Regex("(?i)otp|mật khẩu|password|mã xác thực|cvv|pin")

    override fun analyze(input: SmsInput): AnalysisResult {
        val body = input.body.trim()
        if (body.isEmpty()) return AnalysisResult(RiskLevel.UNAVAILABLE, listOf("Nội dung tin nhắn trống."), "Hãy dán một tin nhắn có nội dung để kiểm tra.")

        val reasons = buildList {
            if (pressure.containsMatchIn(body)) add("Tin nhắn tạo áp lực hoặc thúc giục thao tác.")
            if (link.containsMatchIn(body)) add("Tin nhắn yêu cầu truy cập đường link.")
            if (sensitive.containsMatchIn(body)) add("Tin nhắn đề cập thông tin xác thực hoặc dữ liệu nhạy cảm.")
        }
        return if (reasons.isNotEmpty()) {
            AnalysisResult(
                RiskLevel.SUSPICIOUS,
                reasons,
                "Không mở link và không cung cấp mã OTP. Hãy mở ứng dụng chính thức để kiểm tra.",
            )
        } else {
            AnalysisResult(RiskLevel.NO_CLEAR_SIGN, listOf("Chưa phát hiện mẫu rủi ro phổ biến trong nội dung."), "Vẫn nên xác minh qua kênh chính thức nếu tin nhắn yêu cầu hành động.")
        }
    }
}
