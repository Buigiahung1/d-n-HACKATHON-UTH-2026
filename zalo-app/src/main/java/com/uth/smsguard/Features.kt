package com.uth.smsguard

import com.uth.smsguard.platform.inbox.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

internal enum class Tone(val label:String) {
    RED("Đỏ"), YELLOW("Vàng"), GREEN("Xanh"), GRAY("Xám")
}
internal val Outcome.tone get()=when {
    rule.urgent -> Tone.RED
    post || rule==ZaloNotice.REVIEW -> Tone.YELLOW
    failed || rule==ZaloNotice.SPAM -> Tone.GRAY
    else -> Tone.GREEN
}
internal fun displayName(raw:CharSequence?)=raw?.toString()?.trim()?.takeIf {
    it.length in 1..40 && it.matches(Regex("""[\p{L}\p{M} ._'’-]+""")) &&
        !it.equals("Zalo",true) && !it.contains("otp",true)
}

internal enum class SmsKind(val label:String) {
    STATE("Tự xưng cơ quan nhà nước"), SERVICE("Dịch vụ / nhà mạng"), SPAM("Spam"),
    RISK("Nghi lừa đảo"), UNKNOWN("Chưa rõ")
}
internal fun maskSms(raw:String)=raw.replace(Regex("""\p{Nd}"""),"•")
internal fun suggest(raw:String):SmsKind {
    val s=java.text.Normalizer.normalize(raw.lowercase(),java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""),"").replace('đ','d')
    val rule=Decision(null).apply(null,raw.lowercase(),0L).rule
    return when {
        rule.urgent -> SmsKind.RISK
        rule==ZaloNotice.SPAM || listOf("quang cao","giam gia","khuyen mai").any(s::contains) -> SmsKind.SPAM
        listOf("dich vu cong","uy ban nhan dan","co quan thue","vneid","cong an").any(s::contains) -> SmsKind.STATE
        raw.contains("cước",true) || listOf("viettel","vinaphone","mobifone","cuoc di dong","goi cuoc","goi data","nha mang","tien cuoc","thanh toan cuoc").any(s::contains) -> SmsKind.SERVICE
        else -> SmsKind.UNKNOWN
    }
}

internal const val ORIGIN="https://www.bocongan.gov.vn"
internal const val FEED="$ORIGIN/chuyen-muc/canh-bao-toi-pham-1750063351"
internal data class Article(val path:String,val title:String,val date:String)
internal val articlePath=Regex("/bai-viet/[a-z0-9-]{1,260}")
private val heading=Regex("""<a href="(/bai-viet/[a-z0-9-]{1,260})"[^>]*>\s*<h2[^>]*>([^<]{1,320})</h2>""")
private val published=Regex("""<span[^>]*>(\d{2}/\d{2}/\d{4})</span>""")
private val dateFormat=DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
internal fun articles(html:String)=html.split("</article>").mapNotNull { block ->
    val h=heading.find(block) ?: return@mapNotNull null
    val date=published.find(block,h.range.last)?.groupValues?.get(1) ?: return@mapNotNull null
    if(runCatching { LocalDate.parse(date,dateFormat) }.isFailure) return@mapNotNull null
    Article(h.groupValues[1],h.groupValues[2].replace("&amp;","&").replace("&quot;","\""),date)
}.distinctBy { it.path }.take(10)
