package com.uth.smsguard.kim

import com.uth.smsguard.SmsGuardApplication
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult

internal fun verifyUrlV4Flow(app: SmsGuardApplication): Boolean = runBlocking {
    val raw = "https://example.org/orders/${UUID.randomUUID()}?otp=123456"
    val expected = AndroidUrlV4(app.assets.open("url_v4.json.gz.bin")).score(raw)
    val services = app.kimServices
    val submitted = services.coordinator.submit(SubmitRequest(Source.MANUAL, raw)) as SubmitResult.Completed
    try {
        val evidence = requireNotNull(services.repository.getCase(submitted.caseId)).evidence.single()
        check(evidence.analysis.engineVersion.startsWith("url_v4:"))
        check(abs(requireNotNull(evidence.analysis.score) - expected.score) < 1e-10)
        check(!evidence.contentMasked.contains("123456"))
        check(evidence.analysis.signals.all { evidence.contentMasked.contains(it.excerptMasked) })
        true
    } finally {
        services.deleteCase(submitted.caseId)
    }
}
