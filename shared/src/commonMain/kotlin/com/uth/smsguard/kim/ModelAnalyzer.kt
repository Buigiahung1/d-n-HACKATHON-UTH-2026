package com.uth.smsguard.kim

import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.SmsScorer
import uth.antiscam.core.model.Source

/** Adds explicit evidence and advice to the frozen binary model score. */
class ModelAnalyzer(private val scorer: SmsScorer) : Analyzer {
    override suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult {
        val score = scorer.probability(canonicalText)
        val signals = mutableListOf<Signal>()
        val patterns = listOf(
            "otp" to Regex("(?i)\\b(?:gửi|cung cấp|chia sẻ)\\b[^.\\n]{0,60}\\botp\\b"),
            "money" to Regex("(?i)\\b(?:chuyển|nộp|đóng)\\b[^.\\n]{0,60}\\b(?:tiền|phí)\\b"),
            "link" to Regex("(?i)https?://[^\\s]+|www\\.[^\\s]+"),
        )
        for ((kind, pattern) in patterns) {
            val match = pattern.find(canonicalText) ?: continue
            if (kind == "otp" && Regex("(?i)\\b(?:không|đừng|chớ)\\b[^.\\n]{0,20}").find(canonicalText)
                    ?.range?.let { it.first < match.range.first } == true) continue
            signals += Signal(evidenceId, kind, match.value, "Dữ kiện cần xác minh qua nguồn chính thức.")
        }
        val onlyIdentifier = canonicalText == "[PHONE]" || canonicalText == "[BANK_ACC]" ||
            canonicalText == "[NUMBER]" || Regex("(?i)^(?:https?://|www\\.)\\S+$").matches(canonicalText)
        val insufficient = onlyIdentifier || (canonicalText.length < 25 && signals.isEmpty())
        val risk = when {
            insufficient -> Risk.INSUFFICIENT
            score >= scorer.threshold && signals.isNotEmpty() -> Risk.HIGH
            score >= scorer.threshold -> Risk.CAUTION
            else -> Risk.NO_SIGNAL
        }
        val summary = when (risk) {
            Risk.HIGH -> "Phát hiện dấu hiệu lừa đảo cần xử lý thận trọng."
            Risk.CAUTION -> "Nội dung đáng ngờ, cần xác minh thêm."
            Risk.NO_SIGNAL -> "Chưa phát hiện dấu hiệu lừa đảo."
            Risk.INSUFFICIENT -> "Chưa đủ căn cứ để đánh giá."
        }
        return AnalysisResult(
            risk = risk,
            summary = summary,
            signals = signals,
            verificationSteps = listOf("Liên hệ tổ chức qua ứng dụng hoặc số điện thoại chính thức."),
            engineVersion = "group_cv_v1:${scorer.modelSha256}",
            score = score,
        )
    }
}
