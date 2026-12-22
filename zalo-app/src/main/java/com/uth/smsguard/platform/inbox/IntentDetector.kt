package com.uth.smsguard.platform.inbox

import java.security.MessageDigest

/** Additional single-message check. CC BY-NC 4.0 research build. No names or example lookups. */
internal class IntentDetector private constructor(
    private val patterns:List<Regex>, private val w:DoubleArray, private val intercept:Double
){
    internal fun score(s:String):Double? {
        val x=BooleanArray(patterns.size){ patterns[it].containsMatchIn(s) }
        if(x[14]||x[16]) return null
        if(!(x[0]||x[1]||x[4]||x[2]||x[12]||x[11]||x[20]))return null
        if(!(x[3]||x[21]||(5..10).any{x[it]}))return null
        var score=intercept
        for(i in x.indices)if(x[i])score+=w[i]
        return score
    }
    companion object {
        private const val PIN="eae344f9fd7674854e65ad4efda5a454d4c419789b46f394ed9f6bf94ec57a11"
        fun load(bytes:ByteArray?):IntentDetector? {
            if(bytes==null || bytes.size !in 1..32768)return null
            if(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)}!=PIN)return null
            val lines=bytes.toString(Charsets.UTF_8).trimEnd().lines()
            if(lines.size!=24 || lines.first()!="UTH_INTENT12_NC")return null
            val entries=lines.drop(2).map{it.split('\t')}
            return IntentDetector(entries.map{ Regex("""\b(?:${it[1]})\b""") },
                entries.map{it[2].toDouble()}.toDoubleArray(),lines[1].toDouble())
        }
    }
}
