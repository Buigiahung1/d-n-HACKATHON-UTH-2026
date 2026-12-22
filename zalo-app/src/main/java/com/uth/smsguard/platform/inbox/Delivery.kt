package com.uth.smsguard.platform.inbox
import java.security.MessageDigest
import java.security.SecureRandom

// Timestamps are message timestamps, not the time Android updated the banner.
// Ignore out-of-order history, and never use a bare notification ID as a chat key.
internal enum class Dispatch { SINGLE, JOINABLE, DUPLICATE, LATE, STALE }
internal class Delivery {
    private val seen=ZaloNoticeWindow()
    private val keySalt=ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val latest=linkedMapOf<String, Pair<Long,Long>>()
    fun clear() { seen.clear();latest.clear() }
    fun expire(now:Long) {
        latest.entries.removeAll {now-it.value.second !in 0 until 120_000L}
        seen.expire(now)
    }
    fun accept(key:String, thread:String?, body:String, stamp:Long, since:Long, wall:Long, now:Long):Dispatch {
        if(!ZaloContextPolicy.isFresh(since,stamp,wall)) return Dispatch.STALE
        expire(now)
        if(!seen.accept(Route.delivery(key,thread,stamp),body,now)) return Dispatch.DUPLICATE
        if(thread==null) return Dispatch.SINGLE
        val sha=MessageDigest.getInstance("SHA-256")
        sha.update(keySalt)
        val id=sha.digest(thread.toByteArray()).toString(Charsets.ISO_8859_1)
        val last=latest[id]
        if(last!=null && stamp<last.first) return Dispatch.LATE
        if(last==null && latest.size>=64) latest.remove(latest.keys.first())
        latest[id]=stamp to now
        return Dispatch.JOINABLE
    }
}
