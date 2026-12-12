package com.uth.smsguard.kim

import java.io.InputStream
import java.net.IDN
import java.net.URI
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.*
import org.json.JSONObject

/** Offline inference for the frozen URL V4 host and full-URL linear experts. */
class AndroidUrlV4(stream: InputStream) {
    private val asset = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
    val modelSha256: String = asset.getString("model_sha256")
    init { require(asset.getString("format") == "url-v4-linear-1") }

    data class Result(val score: Double, val review: Double, val strong: Double)

    fun score(raw: String): Result {
        val text = normalize(raw)
        val uri = URI("https://$text")
        val host = requireNotNull(uri.host).removePrefix("[").removeSuffix("]")
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery.orEmpty()
        val full = path !in listOf("", "/") || query.isNotEmpty()
        val model = asset.getJSONObject("experts").getJSONObject(if (full) "full" else "host")
        var margin = model.getDouble("intercept")
        margin += vector(host, model.getJSONObject("host")) + vector(text, model.getJSONObject("text"))
        val numeric = structure(text, host, path, query, uri.port != -1)
        val weights = model.getJSONArray("numeric")
        val scale = model.getJSONArray("scale")
        require(numeric.size == weights.length() && weights.length() == scale.length())
        numeric.forEachIndexed { i, value ->
            val feature = (ln1p(value.toFloat().toDouble()).toFloat() / scale.getDouble(i).toFloat()).toFloat()
            margin += feature * weights.getDouble(i)
        }
        val probability = if (margin >= 0) 1.0 / (1.0 + exp(-margin)) else exp(margin) / (1.0 + exp(margin))
        return Result(probability, model.getDouble("review"), model.getDouble("strong"))
    }

    private fun vector(input: String, vocabulary: JSONObject): Double {
        val counts = mutableMapOf<String, Int>()
        val text = input.replace(Regex("\\s+"), " ")
        for (size in 3..5) for (i in 0..text.length - size) {
            val gram = text.substring(i, i + size)
            if (vocabulary.has(gram)) counts[gram] = (counts[gram] ?: 0) + 1
        }
        val values = counts.map { (term, count) ->
            val pair = vocabulary.getJSONArray(term)
            val tf = (ln(count.toDouble()).toFloat() + 1f)
            Triple((tf * pair.getDouble(0).toFloat()).toFloat(), pair.getDouble(1), term)
        }
        val norm = sqrt(values.sumOf { it.first.toDouble() * it.first }).toFloat()
        return if (norm == 0f) 0.0 else values.sumOf { (it.first / norm).toDouble() * it.second }
    }

    private fun length(s: String) = s.codePointCount(0, s.length).toDouble()
    private fun digits(s: String) = s.codePoints().toArray().count { Character.isDigit(it) }.toDouble()
    private fun entropy(s: String): Double {
        val chars = s.codePoints().toArray()
        if (chars.isEmpty()) return 0.0
        return -chars.toList().groupingBy { it }.eachCount().values.sumOf {
            val p = it.toDouble() / chars.size
            p * log2(p)
        }
    }
    private fun structure(text: String, host: String, path: String, query: String, port: Boolean): List<Double> {
        fun count(s: String, c: Char) = s.count { it == c }.toDouble()
        fun flag(value: Boolean) = if (value) 1.0 else 0.0
        val sign = Regex("login|signin|verify|secure|account|confirm|auth|otp|password|xacminh")
        val money = Regex("wallet|pay|invoice|billing|bank|chuyentien|thanhtoan")
        val ip = host.contains(':') || (host.matches(Regex("[0-9]+(\\.[0-9]+){3}")) &&
            host.split('.').all { it.toIntOrNull() in 0..255 })
        return listOf(length(text), length(host), count(host, '.'), count(host, '-'), digits(host),
            flag(ip), flag("xn--" in host), flag(port), length(path), count(path, '/'), digits(path),
            length(query), count(query, '&'), count(query, '='), count(text, '%'),
            host.split('.').maxOf { length(it) }, length(host.substringAfterLast('.')),
            entropy(host), entropy(path), entropy(query), count(host, '_'), count(path, '-'),
            count(path, '.'), count(path, '='), count(path, '@'), count(query, '%'), digits(query),
            flag('/' in path.drop(1)), flag(sign.containsMatchIn(host)),
            flag(sign.containsMatchIn(path.lowercase(Locale.ROOT))), flag(money.containsMatchIn(host)),
            flag(money.containsMatchIn(path.lowercase(Locale.ROOT))))
    }

    private fun normalize(raw: String): String {
        var value = raw.trim()
        require(value.isNotEmpty() && value.length <= 8192)
        require(value.none { it.isWhitespace() || it.code < 32 || it.code == 127 || it == '\\' })
        if (value.startsWith("//")) value = "https:$value"
        else if (!Regex("^[A-Za-z][A-Za-z0-9+.-]*://").containsMatchIn(value)) value = "https://$value"
        val uri = URI(value)
        require(uri.scheme.lowercase(Locale.ROOT) in listOf("http", "https"))
        val authority = requireNotNull(uri.rawAuthority).substringAfterLast('@')
        val bracket = authority.startsWith("[")
        val rawHost = if (bracket) authority.substringAfter('[').substringBefore(']') else authority.substringBefore(':')
        // Java IDN uses transitional mappings. Reject ambiguous Unicode IDNs until parity is established.
        require(rawHost.all { it.code < 128 })
        val host = IDN.toASCII(rawHost.trimEnd('.'), IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        require('.' in host || bracket)
        val portText = if (bracket) authority.substringAfter(']', "") else authority.removePrefix(rawHost)
        var port = if (portText.isEmpty()) -1 else portText.removePrefix(":").toInt()
        require(port in -1..65535)
        if ((uri.scheme.equals("https", true) && port == 443) || (uri.scheme.equals("http", true) && port == 80)) port = -1
        val normalizedHost = if (bracket) "[$host]" else host
        val path = percent(uri.rawPath.orEmpty().ifEmpty { "/" })
        val secret = Regex("(?:^|[._-])(?:access|refresh|auth|token|otp|password|secret|session|sid|email|phone|mobile|account|signature|key)(?:$|[._-])", RegexOption.IGNORE_CASE)
        val query = percent(uri.rawQuery.orEmpty()).split('&').joinToString("&") { field ->
            val parts = field.split('=', limit = 2)
            val key = java.net.URLDecoder.decode(parts[0].replace("+", "%2B"), "UTF-8")
            if (parts.size == 2 && secret.containsMatchIn(key)) parts[0] + "=REDACTED" else field
        }
        return normalizedHost + (if (port == -1) "" else ":$port") + path + if (query.isEmpty()) "" else "?$query"
    }

    private fun percent(text: String): String = Regex("%([0-9A-Fa-f]{2})").replace(text) {
        val c = it.groupValues[1].toInt(16).toChar()
        if (c.code < 128 && (c.isLetterOrDigit() || c in "-._~")) c.toString()
        else "%" + it.groupValues[1].uppercase(Locale.ROOT)
    }
}
