package com.uth.smsguard.platform.inbox

import java.security.MessageDigest

/** Unlabelled support only. Absence may change an in-app explanation, never post a notification. */
internal class BehaviorCoverage private constructor(
    private val supported: Set<Int>, private val idx: IntArray, private val guard:IntArray
) {
    private fun mask(row:DoubleArray):Int {
        if(guard.any { row[it] > 0 })return 0
        var m=0
        for(j in idx.indices)if(row[idx[j]]>0)m=m or (1 shl j)
        return m
    }
    fun unusual(now:DoubleArray,past:List<DoubleArray>):Boolean {
        val current=mask(now)
        if(current==0)return false
        var seen=current
        for(row in past){
            if(row[guard[2]]>0)break
            seen=seen or mask(row)
        }
        // Only combine an action on the current turn with a distinct pressure or
        // redirection indicator. Never treat an isolated unfamiliar word as risk.
        return current and ACTION != 0 && seen and CONTEXT != 0 && seen !in supported
    }
    companion object {
        private const val FILE_SHA="ed0d7b6de5dc3b1c80c3bc11af670cc99a51359b13b88b22222a19cbca189969"
        private const val TYPES="pay urgent redirect isolate threat benefit fee secret identity account remote link pressure"
        private const val ACTION=1 or 64 or 128 or 256 or 1024 or 2048
        private const val CONTEXT=4 or 8 or 16 or 32 or 4096
        fun load(bytes:ByteArray?,checksum:String,names:List<String>):BehaviorCoverage? {
            if(bytes==null || bytes.size !in 1..65536)return null
            val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)}
            if(sha!=FILE_SHA)return null
            val lines=bytes.toString(Charsets.UTF_8).trimEnd().lines()
            if(lines.size!=4 || lines[0]!="COVERAGE12" || lines[1]!=checksum || lines[2]!=TYPES)return null
            val ids=TYPES.split(" ").map { names.indexOf(it) }.toIntArray()
            val guard=listOf("warn","verify","stop").map {names.indexOf(it)}.toIntArray()
            if(ids.any {it<0} || guard.any {it<0})return null
            return BehaviorCoverage(lines[3].split(" ").map{it.toInt()}.toSet(),ids,guard)
        }
    }
}
