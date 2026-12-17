package com.uth.smsguard.analysis

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.kim.ModelTextPreprocessor
import com.uth.smsguard.kim.verifyKimStorage
import com.uth.smsguard.platform.inbox.verifyInboxMigration
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import uth.antiscam.core.model.Source

class ModelParityInstrumentation : Instrumentation() {
    private var scenarios = false
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        scenarios = arguments?.getString("ux7") == "scenarios"
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            if (scenarios) {
                benchmarkScenarios(this, result)
                finish(Activity.RESULT_OK, result)
                return
            }
            val fixtures = context.assets.open("android_fixtures.json").bufferedReader(Charsets.UTF_8).use {
                JSONArray(it.readText())
            }
            val memoryBefore = usedHeap()
            val start = System.nanoTime()
            val model = targetContext.assets.open(OnDeviceSmsModel.WEIGHTS_ASSET).use(::OnDeviceSmsModel)
            val loadMs = (System.nanoTime() - start) / 1e6
            val heapDelta = usedHeap() - memoryBefore
            val report = verifyModelParity(model, fixtures)
            result.putInt("fixtures_passed", report.count)
            result.putInt("kim_model_fixtures_passed", verifyProductionAnalyzer(fixtures))
            result.putDouble("max_probability_error", report.maxProbabilityError)
            result.putDouble("model_load_ms", loadMs)
            result.putDouble("mean_inference_ms_for_fixtures", report.meanInferenceMs)
            result.putLong("java_heap_delta_bytes", heapDelta)
            result.putInt("kim_storage_scenarios_passed", verifyKimStorage(targetContext))
            result.putBoolean("inbox_migration_passed", verifyInboxMigration(targetContext))
            result.putInt("preview_checks_passed", com.uth.smsguard.platform.inbox.verifyPreviews(targetContext))
            finish(Activity.RESULT_OK, result)
        } catch (error: Throwable) {
            result.putString("error", error.message ?: error.javaClass.simpleName)
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun verifyProductionAnalyzer(fixtures: JSONArray): Int = runBlocking {
        val services = (targetContext.applicationContext as SmsGuardApplication).kimServices
        val preprocessing = ModelTextPreprocessor()
        for (index in 0 until fixtures.length()) {
            val fixture = fixtures.getJSONObject(index)
            val canonical = preprocessing.mask(preprocessing.normalize(fixture.getString("raw")))
            check(canonical == fixture.getString("text")) { "Kim preprocessing mismatch at fixture ${index + 1}" }
            val analysis = services.analyzer.analyze("fixture-$index", canonical, Source.SMS)
            check(analysis.engineVersion.startsWith("group_cv_v1:")) { "Kim analyzer fell back to local rules" }
            val score = checkNotNull(analysis.score) { "Missing score at fixture ${index + 1}" }
            check(abs(score - fixture.getDouble("probability")) <= 1e-9) {
                "Kim probability mismatch at fixture ${index + 1}"
            }
        }
        fixtures.length()
    }

    private fun usedHeap(): Long = Runtime.getRuntime().run { totalMemory() - freeMemory() }
}
