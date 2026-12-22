package com.uth.smsguard.platform.inbox
import java.io.DataInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale

// News100 topic index readers. News topics never enter the prediction vector.
internal fun DataInputStream.textField(): String {
    val size=readUnsignedShort()
    require(size in 1..200)
    return String(ByteArray(size).also { readFully(it) },Charsets.UTF_8)
}
internal fun DataInputStream.number()=readDouble().also { require(it.isFinite()) }

/** Research H0 model only. The three prior vectors hold no message text. */
internal class LearnedRisk(signals:InputStream, weights:InputStream, support:ByteArray?=null, intent:ByteArray?=null) {
    private val additional=IntentDetector.load(intent)
    private val coverage:BehaviorCoverage?
    private val table=linkedMapOf<String,Regex>()
    private val labels:List<String>
    private val w:DoubleArray
    private val names:List<String>
    private val pairs:List<Pair<Int,Int>>
    private val url=Regex("""(?<!\S)\S*(?:https?://|www\.|@)\S*""")
    private val negative=Regex("""(?<![\p{L}\p{N}_])(?:đừng|chớ|dung)(?![\p{L}\p{N}_])""")
    private val cancelPlan=Regex("""(?<![\p{L}\p{N}_])(?:hủy|huỷ) gói(?![\p{L}\p{N}_])""")
    private val calendar=Regex("""(?<![\p{L}\p{N}_])(?:gặp|ngày)(?![\p{L}\p{N}_])""")
    private val mark=Regex("""[\p{Mn}\p{Cf}]""")
    private val digit=Regex("[0-9]+")
    private val other=Regex("[^a-z]+")
    init {
        val bytes=signals.use { it.readBytes() }
        val checksum=MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }
        bytes.toString(Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }.forEach {
            val (name,pat)=it.split('\t',limit=2)
            require(name !in table)
            table[name]=Regex("""\b(?:$pat)\b""")
        }
        val rows=weights.bufferedReader().use { it.readLines() }
        require(rows.size==4 && rows[0]=="UTH2_RESEARCH_ONLY" && rows[1]==checksum)
        labels=rows[2].split(' ')
        w=rows[3].split(' ').map { it.toDouble() }.toDoubleArray()
        require(labels.size==97 && w.size==98 && w.all { it.isFinite() })
        names=table.keys.toList()
        coverage=BehaviorCoverage.load(support,checksum,names)
        val co=labels.filter { it.startsWith("co_") }.map { it.removePrefix("co_") }
        val expected=names.map { "now_"+it }+names.map { "past_"+it }+co.map { "co_"+it }+
            co.map { "carry_"+it }+listOf("follow_linked","warn_now","neutral_now")
        require(labels==expected)
        pairs=co.map {
            val (a,b)=it.split('+')
            require(a in table && b in table)
            names.indexOf(a) to names.indexOf(b)
        }
    }
    private fun normalize(body:String):String {
        val base=Normalizer.normalize(body.take(1024),Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val lower=calendar.replace(negative.replace(cancelPlan.replace(url.replace(base," url "),"huygoidv"),"dungcam")," ")
        val clean=mark.replace(Normalizer.normalize(lower.replace('đ','d'),Normalizer.Form.NFD),"")
        val s=other.replace(digit.replace(clean," so ")," ").trim().take(360)
        return s
    }
    private fun bits(s:String):DoubleArray {
        return DoubleArray(names.size){if(table.getValue(names[it]).containsMatchIn(s))1.0 else 0.0}
    }
    private data class Prior(val time:Long,val bits:DoubleArray)
    private val windows=linkedMapOf<String,List<Prior>>()
    private val salt=ByteArray(32).also { SecureRandom().nextBytes(it) }
    fun clear()=windows.clear()
    fun prune(now:Long) { windows.entries.removeAll { now-it.value.first().time >= 120000L } }
    data class Result(val margin:Double,val used:Int,val linked:Boolean,val evidence:Boolean,val unusual:Boolean=false,val auxiliary:Double?=null)
    private fun digestKey(thread:String?) = thread?.takeIf { it.isNotBlank() }?.let {
            val d=MessageDigest.getInstance("SHA-256")
            d.update(salt)
            String(d.digest(it.toByteArray()),Charsets.ISO_8859_1)
        }
    fun forget(thread:String?) {digestKey(thread)?.let { windows.remove(it) }}
    fun step(thread:String?,body:String,now:Long):Result {
        prune(now)
        val key=digestKey(thread)
        val normalized=normalize(body)
        val x=bits(normalized)
        val prior=windows[key].orEmpty()
        val ordered=prior.isEmpty() || now>=prior.first().time
        val history=if(ordered)prior.takeWhile { now-it.time < 120000L } else emptyList()
        if(key!=null && ordered){
            windows.remove(key)
            if(windows.size>=64) windows.remove(windows.keys.first())
            windows[key]=listOf(Prior(now,x))+history.take(2)
        }
        val p=DoubleArray(names.size)
        var decay=1.0
        for(turn in history){
            val b=turn.bits
            for(i in p.indices) p[i]=maxOf(p[i],b[i]*decay)
            if(b[names.indexOf("stop")]>0)break
            decay*=0.65
        }
        val v=DoubleArray(labels.size)
        var n=0
        for(j in x.indices) v[n++]=x[j]
        for(j in p.indices) v[n++]=p[j]*0.5
        for((i,j)in pairs)v[n++]=x[i]*x[j]
        var active=0.0
        for((i,j)in pairs) {
            v[n++]=maxOf(x[i]*x[j],x[i]*p[j],x[j]*p[i])
            if(names[i]!="warn" && names[i]!="verify" && names[j]!="warn" && names[j]!="verify")
                active=maxOf(active,p[i]*p[j])
        }
        v[n++]=active*x[names.indexOf("reference")]
        v[n++]=x[names.indexOf("warn")]
        v[n++]=x[names.indexOf("stop")]
        check(n==v.size)
        var margin=w[0]
        for(i in v.indices) margin+=v[i]*w[i+1]
        val unusual=coverage?.unusual(x,history.map { it.bits }) ?: false
        return Result(margin,history.size+1,key!=null,v.any { it!=0.0 },unusual,additional?.score(normalized))
    }
}
