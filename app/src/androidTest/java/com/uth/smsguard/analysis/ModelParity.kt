package com.uth.smsguard.analysis

import org.json.JSONArray
import kotlin.math.abs

internal data class ModelParityResult(
    val count: Int,
    val maxProbabilityError: Double,
    val meanInferenceMs: Double,
)

internal fun verifyModelParity(model: OnDeviceSmsModel, fixtures: JSONArray): ModelParityResult {
    require(fixtures.length() > 0)
    var maxError = 0.0
    var elapsed = 0L
    for (index in 0 until fixtures.length()) {
        val fixture = fixtures.getJSONObject(index)
        val raw = fixture.getString("raw")
        val start = System.nanoTime()
        val actual = model.predict(raw)
        elapsed += System.nanoTime() - start
        val error = abs(actual.probability - fixture.getDouble("probability"))
        check(actual.normalized == fixture.getString("text")) { "Preprocessing mismatch at fixture ${index + 1}" }
        check(error <= 1e-9) { "Probability mismatch at fixture ${index + 1}: $error" }
        check(actual.label == fixture.getInt("label")) { "Label mismatch at fixture ${index + 1}" }
        maxError = maxOf(maxError, error)
    }
    return ModelParityResult(fixtures.length(), maxError, elapsed / fixtures.length() / 1e6)
}
