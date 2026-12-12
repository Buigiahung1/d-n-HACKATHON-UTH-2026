package com.uth.smsguard.kim

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import org.json.JSONObject

/** Port of Hưng's frozen group_cv_v1 scorer. The input follows preprocessing spec 1.1.0. */
class AndroidSmsScorer(stream: InputStream) {
    private val asset = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use {
        JSONObject(it.readText())
    }
    private val features = asset.getJSONObject("features")
    val threshold = asset.getDouble("threshold")
    val modelSha256 = asset.getString("model_sha256")
    private val whitespaceRuns = Regex("[\\p{Z}\\u0009-\\u000d\\u001c-\\u001f\\u0085]{2,}")

    init {
        require(asset.getString("preprocessing") == "1.1.0")
    }

    fun probability(normalizedSms: String): Double {
        val text = normalizedSms.lowercase(Locale.ROOT).replace(whitespaceRuns, " ")
        val chars = text.codePoints().toArray()
        val counts = HashMap<String, Int>()
        for (n in asset.getInt("min_n")..asset.getInt("max_n")) {
            for (i in 0..(chars.size - n)) {
                val gram = String(chars, i, n)
                if (features.has(gram)) counts[gram] = (counts[gram] ?: 0) + 1
            }
        }
        var normSquared = 0.0
        var dot = 0.0
        for ((gram, count) in counts) {
            val pair = features.getJSONArray(gram)
            val value = (1.0 + ln(count.toDouble())) * pair.getDouble(0)
            normSquared += value * value
            dot += value * pair.getDouble(1)
        }
        val z = asset.getDouble("intercept") + if (normSquared > 0) dot / sqrt(normSquared) else 0.0
        return 1.0 / (1.0 + exp(-z))
    }
}
