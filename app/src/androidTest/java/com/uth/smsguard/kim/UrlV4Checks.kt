package com.uth.smsguard.kim

import java.io.InputStream
import kotlin.math.abs
import org.json.JSONArray

internal fun verifyUrlV4(model: InputStream, fixtures: InputStream): Int {
    val scorer = AndroidUrlV4(model)
    val rows = fixtures.bufferedReader(Charsets.UTF_8).use { JSONArray(it.readText()) }
    for (i in 0 until rows.length()) {
        val row = rows.getJSONObject(i)
        val actual = scorer.score(row.getString("url"))
        check(abs(actual.score - row.getDouble("score")) < 1e-5) {
            "V4 probability mismatch at $i: ${actual.score} vs ${row.getDouble("score")}"
        }
        check(actual.review == row.getDouble("review") && actual.strong == row.getDouble("strong"))
        check((actual.score >= actual.review) == (row.getDouble("score") >= actual.review))
        check((actual.score >= actual.strong) == (row.getDouble("score") >= actual.strong))
    }
    return rows.length()
}

fun main(args: Array<String>) {
    println("URL V4 parity passed: " + verifyUrlV4(java.io.File(args[0]).inputStream(), java.io.File(args[1]).inputStream()))
}
