package com.uth.smsguard.kim

import com.uth.smsguard.platform.inbox.ZaloNotice
import com.uth.smsguard.platform.inbox.ZaloNoticePolicy
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source

/** Adds explicit evidence and advice to the frozen binary model score. */
class ModelAnalyzer(private val scorer: AndroidSmsScorer) : Analyzer {
    override suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult =
        LinkInspector.analyze(evidenceId, canonicalText) { analyzeText(evidenceId, it) }

    private fun analyzeText(evidenceId: String, canonicalText: String): AnalysisResult {
        val score = scorer.probability(canonicalText)
        val context = ZaloNoticePolicy.classify(canonicalText, null)
        val signals = mutableListOf<Signal>()
        val patterns = listOf(
            "otp" to Regex("(?i)\\b(?:gửi|cung cấp|chia sẻ)\\b[^.\\n]{0,60}\\botp\\b"),
            "money" to Regex("(?i)\\b(?:chuyển|nộp|đóng)\\b[^.\\n]{0,60}\\b(?:tiền|phí)\\b"),
        )
        for ((kind, pattern) in patterns) {
            val match = pattern.find(canonicalText) ?: continue
            if (kind == "otp" && context != ZaloNotice.SECRET) continue
            if (kind == "money" && context !in setOf(ZaloNotice.PAYMENT, ZaloNotice.REVIEW)) continue
            signals += Signal(evidenceId, kind, match.value, "Dữ kiện cần xác minh qua nguồn chính thức.")
        }
        val onlyIdentifier = canonicalText == "[PHONE]" || canonicalText == "[BANK_ACC]" ||
            canonicalText == "[NUMBER]"
        val insufficient = onlyIdentifier || (canonicalText.length < 25 && signals.isEmpty())
        val risk = when {
            context.urgent -> Risk.HIGH
            context == ZaloNotice.REVIEW -> Risk.CAUTION
            context == ZaloNotice.SPAM -> Risk.NO_SIGNAL
            insufficient -> Risk.INSUFFICIENT
            score >= scorer.threshold -> Risk.CAUTION
            else -> Risk.NO_SIGNAL
        }
        val summary = when (risk) {
            Risk.HIGH -> context.advice
            Risk.CAUTION -> "Nội dung đáng ngờ, cần xác minh thêm."
            Risk.NO_SIGNAL -> if (context == ZaloNotice.SPAM) context.advice else "Chưa phát hiện dấu hiệu lừa đảo."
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
