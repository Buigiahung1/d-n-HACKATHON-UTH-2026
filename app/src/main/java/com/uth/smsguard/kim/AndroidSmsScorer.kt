package com.uth.smsguard.kim

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import org.json.JSONObject
import uth.antiscam.core.model.FeatureWeight
import uth.antiscam.core.model.SmsScorer

/** Port of Hưng's frozen group_cv_v1 scorer. The input follows preprocessing spec 1.1.0. */
class AndroidSmsScorer(stream: InputStream) {
    private val asset = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use {
        JSONObject(it.readText())
    }
    private val features = asset.getJSONObject("features")
    init {
        require(asset.getString("preprocessing") == "1.1.0")
    }
    val scorer = SmsScorer(
        threshold = asset.getDouble("threshold"),
        modelSha256 = asset.getString("model_sha256"),
        minN = asset.getInt("min_n"),
        maxN = asset.getInt("max_n"),
        intercept = asset.getDouble("intercept"),
        hasFeature = features::has,
        feature = { gram ->
            val pair = features.getJSONArray(gram)
            FeatureWeight(pair.getDouble(0), pair.getDouble(1))
        },
        lowercase = { it.lowercase(Locale.ROOT) },
    )
}
