package uth.antiscam

import com.uth.smsguard.kim.AndroidSmsScorer
import com.uth.smsguard.kim.jvmModelTextPreprocessor
import com.uth.smsguard.kim.ModelAnalyzer
import com.uth.smsguard.kim.RuleFallbackAnalyzer
import java.io.File
import org.json.JSONArray
import kotlin.math.abs
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

/** CLI runner for Hưng's frozen Android fixtures. Arguments: weights, fixtures. */
suspend fun main(args: Array<String>) {
    require(args.size == 2)
    val preprocessor = jvmModelTextPreprocessor()
    val scorer = File(args[0]).inputStream().use(::AndroidSmsScorer).scorer
    val fixtures = JSONArray(File(args[1]).readText(Charsets.UTF_8))
    for (index in 0 until fixtures.length()) {
        val fixture = fixtures.getJSONObject(index)
        val text = preprocessor.mask(preprocessor.normalize(fixture.getString("raw")))
        check(text == fixture.getString("text")) {
            "Preprocessing mismatch at fixture $index: $text"
        }
        val probability = scorer.probability(text)
        check(abs(probability - fixture.getDouble("probability")) <= 0.0001) {
            "Score mismatch at fixture $index: $probability"
        }
        check((if (probability >= scorer.threshold) 1 else 0) == fixture.getInt("label")) {
            "Label mismatch at fixture $index"
        }
        println("PASS fixture $index: probability=$probability")
    }
    val analyzer = ModelAnalyzer(scorer)
    val benign = analyzer.analyze("sample", preprocessor.mask("Không gửi OTP 123456 cho bất kỳ ai"), Source.MANUAL)
    check(benign.risk == Risk.NO_SIGNAL && benign.signals.isEmpty())
    check(benign.engineVersion.contains(scorer.modelSha256))
    println("PASS: negated OTP advice keeps a no-signal result")
    val fallback = RuleFallbackAnalyzer()
    check(fallback.analyze("sample", "Gửi mã OTP cho nhân viên", Source.SMS).risk == Risk.HIGH)
    check(fallback.analyze("sample", "Không gửi OTP cho bất kỳ ai", Source.SMS).risk == Risk.NO_SIGNAL)
    println("PASS: local fallback keeps OTP request and negation separate")
    println("All ${fixtures.length()} Android scorer fixtures matched.")
}
