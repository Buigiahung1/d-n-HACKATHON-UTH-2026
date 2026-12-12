package com.uth.smsguard.analysis

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import com.uth.smsguard.kim.verifyKimStorage
import com.uth.smsguard.platform.inbox.verifyInboxMigration
import org.json.JSONArray

class ModelParityInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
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
            result.putDouble("max_probability_error", report.maxProbabilityError)
            result.putDouble("model_load_ms", loadMs)
            result.putDouble("mean_inference_ms_for_fixtures", report.meanInferenceMs)
            result.putLong("java_heap_delta_bytes", heapDelta)
            result.putInt("kim_storage_scenarios_passed", verifyKimStorage(targetContext))
            result.putBoolean("inbox_migration_passed", verifyInboxMigration(targetContext))
            finish(Activity.RESULT_OK, result)
        } catch (error: Throwable) {
            result.putString("error", error.message ?: error.javaClass.simpleName)
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun usedHeap(): Long = Runtime.getRuntime().run { totalMemory() - freeMemory() }
}
