package uth.antiscam.demo

import java.security.SecureRandom
import java.text.Normalizer
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import uth.antiscam.core.model.TextPreprocessor
import uth.antiscam.domain.AnalysisCoordinator

/** Keep one instance for both the preview submission and the case details. */
class DemoAnalysis {
    val repository = InMemoryCaseRepository()

    private val key = SecretKeySpec(ByteArray(32).also(SecureRandom()::nextBytes), "HmacSHA256")

    val coordinator = AnalysisCoordinator(
        repository, FakeAnalyzer(), DemoPreprocessor, { UUID.randomUUID().toString() }, System::currentTimeMillis,
    ) { normalized ->
        val mac = Mac.getInstance(key.algorithm).apply { init(key) }
        mac.doFinal(normalized.toByteArray(Charsets.UTF_8)).joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private object DemoPreprocessor : TextPreprocessor {
        override fun normalize(text: String): String =
            Normalizer.normalize(text.replace("\r\n", "\n").replace('\r', '\n').trim(), Normalizer.Form.NFC)

        // Only the synthetic fixtures can pass through to the preview repository.
        override fun mask(normalizedText: String): String =
            if (normalizedText in DemoSamples.visibleText) normalizedText else "[Nội dung đã ẩn]"
    }
}
