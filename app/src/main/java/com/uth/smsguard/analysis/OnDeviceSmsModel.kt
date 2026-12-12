package com.uth.smsguard.analysis

import android.content.Context
import java.io.InputStream

internal class OnDeviceSmsModel(weights: InputStream) {
    private val scorer = AndroidSmsScorer(weights)

    fun predict(text: String): SmsPrediction {
        val normalized = SmsPreprocessing.preprocess(text)
        val probability = scorer.probability(normalized)
        return SmsPrediction(normalized, probability, if (probability >= scorer.threshold) 1 else 0)
    }

    companion object {
        // AAPT transparently unpacks asset names that end in .gz.
        const val WEIGHTS_ASSET = "android_weights.json.gz.bin"
    }
}

internal data class SmsPrediction(val normalized: String, val probability: Double, val label: Int)

internal class ModelSmsAnalyzer(context: Context) : SmsAnalyzer {
    private val assets = context.applicationContext.assets
    private val model by lazy { assets.open(OnDeviceSmsModel.WEIGHTS_ASSET).use(::OnDeviceSmsModel) }

    override fun analyze(input: SmsInput): AnalysisResult {
        if (input.body.isBlank()) return RuleBasedSmsAnalyzer().analyze(input)
        val prediction = try {
            model.predict(input.body)
        } catch (_: Exception) {
            return AnalysisResult(
                RiskLevel.UNAVAILABLE, emptyList(), "Chưa tải được mô hình. Vui lòng thử lại.",
            )
        }
        return if (prediction.label == 1) {
            AnalysisResult(
                RiskLevel.SUSPICIOUS,
                listOf("Mô hình nhận diện mẫu nội dung đáng ngờ."),
                "Hãy xác minh thông tin qua kênh chính thức trước khi thao tác.",
            )
        } else {
            AnalysisResult(
                RiskLevel.NO_CLEAR_SIGN,
                emptyList(),
                "Vẫn nên xác minh qua kênh chính thức nếu tin nhắn yêu cầu hành động.",
            )
        }
    }
}
