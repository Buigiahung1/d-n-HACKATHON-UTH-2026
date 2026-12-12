package uth.antiscam.core.model

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

data class FeatureWeight(val idf: Double, val coefficient: Double)

/** Scoring for the frozen character n-gram TF-IDF model. */
class SmsScorer(
    val threshold: Double,
    val modelSha256: String,
    private val minN: Int,
    private val maxN: Int,
    private val intercept: Double,
    private val hasFeature: (String) -> Boolean,
    private val feature: (String) -> FeatureWeight,
    private val lowercase: (String) -> String = { it.lowercase() },
) {
    private val whitespaceRuns = Regex("[\\p{Z}\\u0009-\\u000d\\u001c-\\u001f\\u0085]{2,}")

    init {
        require(minN in 1..maxN && threshold in 0.0..1.0)
    }

    fun probability(normalizedSms: String): Double {
        val text = lowercase(normalizedSms).replace(whitespaceRuns, " ")
        val offsets = characterOffsets(text)
        val counts = HashMap<String, Int>()
        for (n in minN..maxN) {
            for (i in 0 until offsets.size - n) {
                val gram = text.substring(offsets[i], offsets[i + n])
                if (hasFeature(gram)) counts[gram] = (counts[gram] ?: 0) + 1
            }
        }
        var normSquared = 0.0
        var dot = 0.0
        for ((gram, count) in counts) {
            val weight = feature(gram)
            val value = (1.0 + ln(count.toDouble())) * weight.idf
            normSquared += value * value
            dot += value * weight.coefficient
        }
        val z = intercept + if (normSquared > 0) dot / sqrt(normSquared) else 0.0
        return 1.0 / (1.0 + exp(-z))
    }

    /** Boundaries of Unicode code points in Kotlin's UTF-16 strings. */
    private fun characterOffsets(text: String): List<Int> = buildList {
        var offset = 0
        while (offset < text.length) {
            add(offset)
            val pair = text[offset] in '\uD800'..'\uDBFF' &&
                offset + 1 < text.length && text[offset + 1] in '\uDC00'..'\uDFFF'
            offset += if (pair) 2 else 1
        }
        add(text.length)
    }
}
