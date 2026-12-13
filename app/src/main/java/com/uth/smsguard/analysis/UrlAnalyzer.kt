package com.uth.smsguard.analysis

import java.net.IDN
import java.net.URI
import java.util.Locale
import org.json.JSONObject
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Risk
import kotlin.math.exp
import kotlin.math.ln

/** Offline lexical candidate; never resolves DNS, fetches URLs or opens links. */
class UrlAnalyzer(private val model: JSONObject) {
    private val rules = model.getJSONArray("psl_rules").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
    private val weights = model.getJSONArray("weights").let { a -> (0 until a.length()).map { a.getDouble(it) } }
    init {
        require(model.getString("extractor_version") == "url-lexical-v1" && weights.size == 21)
        require(weights.all { it.isFinite() } && model.getDouble("intercept").isFinite() && model.getDouble("threshold") in 0.000001..0.999999)
    }

    data class Features(val values: List<Double>, val domain: String, val userinfo: Boolean, val ip: Boolean, val idn: Boolean)

    fun extract(raw: String): Features {
        val text = raw.trim()
        require(text.isNotEmpty() && raw.length <= 4096)
        require(text.none { it.isWhitespace() || it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() || it == '\\' })
        val core = text.replace(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "").removePrefix("//")
        val uri = URI(if (text.contains("://")) text else "https://$core")
        require(uri.scheme.lowercase(Locale.ROOT) in setOf("https", "http"))
        val authority = requireNotNull(uri.rawAuthority).substringAfterLast('@')
        val rawHost = if (authority.startsWith("[")) authority.substringAfter('[').substringBefore(']') else authority.substringBefore(':')
        val host = if (rawHost.contains(':')) canonicalIpv6(rawHost.lowercase(Locale.ROOT)) else IDN.toASCII(rawHost.trimEnd('.'), IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        val ip = host.contains(':') || Regex("[0-9]+(?:\\.[0-9]+){3}").matches(host)
        if (host.contains(':')) require(URI("http://[$host]").host != null)
        else if (ip) require(host.split('.').all { it.toInt() in 0..255 && (it == "0" || !it.startsWith('0')) })
        else {
            require(!Regex("(?:0[xX][0-9a-fA-F]+|[0-9]+)(?:\\.(?:0[xX][0-9a-fA-F]+|[0-9]+))*").matches(host))
            require(host.length <= 253 && host.contains('.') && host.split('.').all { Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?").matches(it) })
        }
        val port = if (authority.startsWith("[")) authority.substringAfter(']').removePrefix(":") else authority.substringAfter(':', "")
        if (port.isNotEmpty()) require(port.toInt() in 0..65535)
        val labels = host.split('.')
        var size = 1
        for (i in labels.indices) {
            val tail = labels.drop(i).joinToString(".")
            if ("!$tail" in rules) { size = labels.size-i-1; break }
            if (tail in rules || (i+1<labels.size && "*."+labels.drop(i+1).joinToString(".") in rules)) size=maxOf(size,labels.size-i)
        }
        val domain = if (ip) host else labels.takeLast(minOf(labels.size,size+1)).joinToString(".")
        val suffix = if (ip) "" else labels.takeLast(size).joinToString(".")
        val ascii = buildString { for (b in core.toByteArray(Charsets.UTF_8)) {
            val u=b.toInt() and 255
            if(u<128) append(u.toChar()) else append("%%%02X".format(Locale.ROOT,u))
        } }
        val parsed = URI("https://$ascii")
        val n=ascii.length.toDouble()
        val letters=ascii.count { it in 'a'..'z' || it in 'A'..'Z' }.toDouble()
        val digits=ascii.count { it in '0'..'9' }.toDouble()
        val special=n-letters-digits
        val entropy=-ascii.groupingBy { it }.eachCount().values.sumOf { val p=it/n; p*ln(p)/ln(2.0) }
        val features=listOf(n,domain.length.toDouble(),if(ip) 1.0 else 0.0,suffix.length.toDouble(),if(ip) 0.0 else maxOf(0,labels.size-size-1).toDouble(),letters,digits,special)+
            "=?&.-_".map { c -> ascii.count { it==c }.toDouble() }+
            listOf(letters/n,digits/n,special/n,ascii.count { it=='/' }.toDouble(),entropy,parsed.rawPath.orEmpty().trim('/').length.toDouble(),parsed.rawQuery.orEmpty().length.toDouble())
        return Features(features,domain,uri.rawAuthority.contains('@'),ip,host.contains("xn--"))
    }

    fun analyze(raw: String): AnalysisResult = try {
        val f=extract(raw)
        val z=model.getDouble("intercept")+f.values.zip(weights).sumOf { (a,b)->a*b }
        val score=1.0/(1.0+exp(-z.coerceIn(-700.0,700.0)))
        val risk=if(score>=model.getDouble("threshold")) Risk.HIGH else Risk.INSUFFICIENT
        AnalysisResult(risk,if(risk==Risk.HIGH) "Model URL phát hiện dấu hiệu phishing." else "Chưa đủ căn cứ kết luận URL an toàn.",emptyList(),
            listOf("phishing_url: đã chạy model candidate ${model.getString("model_version")}; domain ${f.domain}.",
                "malware_url: chưa chạy; URLhaus chưa khả dụng.","Chưa phân giải chuyển hướng hoặc đọc trang đích. Tên thương hiệu trong path/subdomain không xác minh chủ sở hữu.",
                "userinfo=${f.userinfo}; IP=${f.ip}; IDN=${f.idn}."),
            "evidence-v1:${model.getString("model_version")}",score)
    } catch (_: Exception) {
        AnalysisResult(Risk.INSUFFICIENT,"URL không hợp lệ hoặc model chưa khả dụng.",emptyList(),listOf("phishing_url: lỗi/chưa kiểm tra; không mở liên kết."),"url-unavailable")
    }

    private fun canonicalIpv6(raw: String): String {
        // Literal parsing only: no DNS or URL requests.
        require(URI("http://[$raw]").host != null && '%' !in raw && '.' !in raw)
        val halves=raw.split("::")
        require(halves.size<=2)
        val left=halves[0].split(':').filter { it.isNotEmpty() }
        val right=if(halves.size==2) halves[1].split(':').filter { it.isNotEmpty() } else emptyList()
        val parts=(left+List(if(halves.size==2) 8-left.size-right.size else 0) { "0" }+right).map { it.toInt(16).toString(16) }
        require(parts.size==8)
        var start=-1; var length=1; var i=0
        while(i<8) {
            if(parts[i]!="0") { i++; continue }
            var end=i; while(end<8 && parts[end]=="0") end++
            if(end-i>length) {start=i;length=end-i}; i=end
        }
        if(start<0) return parts.joinToString(":")
        return parts.take(start).joinToString(":")+"::"+parts.drop(start+length).joinToString(":")
    }
}
