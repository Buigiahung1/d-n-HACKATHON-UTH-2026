package com.uth.smsguard.platform.inbox

import java.io.DataInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** News100 research topic retrieval only. Never a fraud label or alert trigger. */
internal class NewsTopics(input:InputStream) {
    private data class Term(val idf:Double,val unit:DoubleArray,val docs:IntArray)
    private val names=mutableListOf<String>()
    private val subjects=IntArray(100)
    private val dictionary=HashMap<String,Term>()
    private val stop="va la voi cho cua cac mot nhung trong khi de da dung tai nay ve bi se tu duoc vao den tren qua co hoac viec noi thi o theo sau do the nhu bang doi tuong nan nhan thu doan hanh vi lua dao tai san chiem doat zalo facebook xa hoi ung thoi gian gan nhieu ngay rat nhan tin canh bao nham ra lai roi dang gio tuong su cung ho toi hoan anh chi em ong ba nguoi".split(" ").toSet()
    private val skip="la va cho cua mot nhung trong tren vao voi cac duoc khi theo da de sau bang tai nay zalo facebook dan den do tu hoac roi".split(" ").toSet()
    private val mask=Regex("""\S*(?:https?://|www\.|@|\.[a-z]{2,}\b|[0-9])\S*""")
    private val words=Regex("""[a-z]+|[^a-z\s]+""")
    private val marks=Regex("""\p{Mn}""")
    init {
        DataInputStream(input.buffered()).use { d ->
            require(d.readInt()==0x4e313030)
            repeat(25) { names.add(d.textField()) }
            repeat(100) { subjects[it]=d.readInt().also { x->require(x in 0..24) } }
            val count=d.readInt()
            require(count in 1..10000)
            repeat(count) {
                val key=String(ByteArray(12).also { d.readFully(it) },Charsets.ISO_8859_1)
                val idf=d.number()
                val vec=DoubleArray(25){ d.number() }
                val docs=IntArray(d.readInt().also { n -> require(n in 1..100) }) {
                    d.readUnsignedByte().also { n -> require(n in 0..99) }
                }
                dictionary[key]=Term(idf,vec,docs)
            }
            require(d.read()==-1 && dictionary.size==count)
        }
    }
    fun topic(body:String):String? {
        val txt=marks.replace(Normalizer.normalize(body.take(1024).lowercase(Locale.ROOT).replace('đ','d'),Normalizer.Form.NFKD),"")
        val query=linkedSetOf<String>()
        var prev:String?=null
        for(m in words.findAll(mask.replace(txt," | "))) {
            val w=m.value
            if(w.length !in 2..20 || !w.all { it in 'a'..'z' }) { prev=null; continue }
            if(w !in stop) query.add("w/"+w)
            if(prev!=null && prev !in skip && w !in skip) query.add("p/"+prev+" "+w)
            prev=w
        }
        val sha=MessageDigest.getInstance("SHA-256")
        val scores=DoubleArray(25)
        val found=mutableListOf<Pair<Set<String>,Term>>()
        for(s in query) {
            val k=String(sha.digest(s.toByteArray()).copyOf(12),Charsets.ISO_8859_1)
            val term=dictionary[k] ?: continue
            for(i in scores.indices) scores[i]+=term.idf*term.unit[i]
            found.add(s.drop(2).split(" ").toSet() to term)
        }
        val best=scores.indices.maxByOrNull { scores[it] } ?: return null
        if(scores[best]<=0) return null
        for(doc in subjects.indices) {
            if(subjects[doc]!=best) continue
            val xs=found.filter { doc in it.second.docs }
            for((p,a) in xs) for((q,b) in xs) {
                if(p.size!=2 || q.any { it in p }) continue
                if(q.size==2 || (a.docs.all { subjects[it]==best } && b.docs.all { subjects[it]==best }))
                    return names[best]+" · Z"+(doc+1).toString().padStart(3,'0')
            }
        }
        return null
    }
}
