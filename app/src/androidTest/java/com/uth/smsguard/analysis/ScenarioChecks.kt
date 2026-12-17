package com.uth.smsguard.analysis

import android.app.Instrumentation
import android.os.Bundle
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.kim.ModelTextPreprocessor
import com.uth.smsguard.platform.inbox.*
import kotlinx.coroutines.runBlocking
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

internal fun benchmarkScenarios(runner: Instrumentation, output: Bundle) = runBlocking {
    val app = runner.targetContext.applicationContext as SmsGuardApplication
    val seen = mutableSetOf<String>()
    val pre = ModelTextPreprocessor()
    val channels = listOf("sms", "zalo")
    val labels = listOf("normal", "spam", "scam")
    val matrices = channels.associateWith { IntArray(9) }
    val times = channels.associateWith { mutableListOf<Long>() }
    val analyzer = app.kimServices.analyzer
    check(analyzer.analyze("warm", "warm up", Source.SMS).engineVersion.startsWith("group_cv_v1"))
    var actual = -1
    val lines = runner.context.assets.open("ux7-scenarios.txt").bufferedReader().use { it.readLines() }
    for (body in lines) {
        if (body.startsWith("# ")) { actual = labels.indexOf(body.drop(2)); continue }
        check(actual >= 0 && body.isNotBlank() && seen.add(body.lowercase().trim()))
        for (channel in channels) {
            val start = System.nanoTime()
            val predicted = if (channel == "sms") {
                val result = analyzer.analyze("fixture", pre.mask(body), Source.SMS)
                if (result.risk == Risk.HIGH) 2 else if (result.summary == ZaloNotice.SPAM.advice) 1 else 0
            } else {
                val decision = app.zaloProtection.evaluate(body)
                if (decision.urgent) 2 else if (decision == ZaloNotice.SPAM) 1 else 0
            }
            times.getValue(channel).add(System.nanoTime()-start)
            matrices.getValue(channel)[3 * actual + predicted]++
        }
    }
    check(seen.size >= 200)
    for (channel in channels) {
        val sorted = times.getValue(channel).sorted()
        output.putString(channel, matrices.getValue(channel).joinToString(","))
        output.putString(channel+"_us", listOf(50,95,99).joinToString(",") { (sorted[(sorted.size*it+99)/100-1]/1000.0).toString() })
    }
}
