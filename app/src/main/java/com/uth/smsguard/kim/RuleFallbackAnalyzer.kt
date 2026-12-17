package com.uth.smsguard.kim

import com.uth.smsguard.platform.inbox.ZaloNotice
import com.uth.smsguard.platform.inbox.ZaloNoticePolicy
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source

/** Local fallback when the frozen model asset cannot be loaded or scored. */
class RuleFallbackAnalyzer : Analyzer {
    private val otpRequest = Regex("(?i)\\b(?:gửi|cung cấp|chia sẻ)\\b[^.\\n]{0,60}\\botp\\b")
    private val moneyRequest = Regex("(?i)\\b(?:chuyển|nộp|đóng)\\b[^.\\n]{0,60}\\b(?:tiền|phí)\\b")
    private val urgency = Regex("(?i)\\b(?:ngay|khẩn|gấp|sắp bị khóa)\\b")
    private val negation = Regex("(?i)\\b(?:không|đừng|chớ)\\b[^.\\n]{0,20}")

    override suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult =
        LinkInspector.analyze(evidenceId, canonicalText) { analyzeText(evidenceId, it) }

    private fun analyzeText(evidenceId: String, canonicalText: String): AnalysisResult {
        val context = ZaloNoticePolicy.classify(canonicalText, null)
        val signals = mutableListOf<Signal>()
        otpRequest.find(canonicalText)?.let { match ->
            val negated = negation.find(canonicalText)?.range?.let { it.first < match.range.first } == true
            if (!negated && context == ZaloNotice.SECRET)
                signals += Signal(evidenceId, "otp_request", match.value, "Yêu cầu tiết lộ mã OTP.")
        }
        moneyRequest.find(canonicalText)?.let { match ->
            if (context == ZaloNotice.PAYMENT || context == ZaloNotice.REVIEW)
                signals += Signal(evidenceId, "money_request", match.value, "Yêu cầu chuyển tiền hoặc đóng phí.")
        }
        val risk = when {
            context.urgent -> Risk.HIGH
            context == ZaloNotice.REVIEW -> Risk.CAUTION
            context == ZaloNotice.SPAM -> Risk.NO_SIGNAL
            canonicalText.length < 25 || canonicalText in listOf("[PHONE]", "[BANK_ACC]", "[NUMBER]") -> Risk.INSUFFICIENT
            urgency.containsMatchIn(canonicalText) -> Risk.CAUTION
            else -> Risk.NO_SIGNAL
        }
        val summary = when (risk) {
            Risk.HIGH -> context.advice
            Risk.CAUTION -> "Nội dung cần xác minh thêm trước khi làm theo."
            Risk.NO_SIGNAL -> if (context == ZaloNotice.SPAM) context.advice else "Chưa phát hiện dấu hiệu lừa đảo."
            Risk.INSUFFICIENT -> "Chưa đủ căn cứ để đánh giá."
        }
        return AnalysisResult(risk, summary, signals,
            listOf("Xác minh qua ứng dụng hoặc số điện thoại chính thức."), "rules-v1")
    }
}
