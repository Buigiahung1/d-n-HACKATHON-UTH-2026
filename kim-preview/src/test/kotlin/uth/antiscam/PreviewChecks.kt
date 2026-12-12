package uth.antiscam

import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitError
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.demo.DemoAnalysis
import uth.antiscam.demo.DemoSamples

suspend fun main() {
    val demo = DemoAnalysis()

    for ((sample, risk) in mapOf(
        DemoSamples.HIGH to Risk.HIGH,
        DemoSamples.CAUTION to Risk.CAUTION,
        DemoSamples.NO_SIGNAL to Risk.NO_SIGNAL,
        DemoSamples.INSUFFICIENT to Risk.INSUFFICIENT,
    )) {
        val created = demo.submitManual("  $sample  ").completed()
        val caseFile = checkNotNull(demo.repository.getCase(created.caseId))
        val evidence = caseFile.evidence.single()
        check(caseFile.revision == 1L && caseFile.revision == created.revision)
        check(caseFile.risk == risk && evidence.analysis.risk == risk) {
            "Expected $risk, got ${caseFile.risk}"
        }
        check(evidence.contentMasked == sample) { "Expected trimmed synthetic text" }
        if (risk == Risk.HIGH) {
            val signal = evidence.analysis.signals.single()
            check(signal.evidenceId == evidence.evidenceId)
            check(signal.excerptMasked in evidence.contentMasked)
            check(caseFile.verificationSteps.isNotEmpty())
        }
    }
    println("PASS: manual submission, four risk levels, evidence and case lookup")

    check(demo.submitManual(DemoSamples.EMPTY) == SubmitResult.Rejected(SubmitError.EMPTY_PAYLOAD))
    check(demo.submitManual(DemoSamples.HIGH, "missing", 1) == SubmitResult.Rejected(SubmitError.CASE_NOT_FOUND))
    println("PASS: empty input and missing case return distinct errors")

    val initial = demo.submitManual(DemoSamples.INSUFFICIENT).completed()
    val initialCase = checkNotNull(demo.repository.getCase(initial.caseId))
    val addition = demo.submitManual(DemoSamples.HIGH, initial.caseId, initial.revision).completed()
    check(addition.caseId == initial.caseId && addition.revision == 2L)

    val duplicate = demo.submitManual("  ${DemoSamples.HIGH}  ", initial.caseId, initial.revision).completed()
    check(duplicate == addition) { "Duplicate evidence must keep the same revision" }

    val staleUpdate = demo.submitManual(DemoSamples.CAUTION, initial.caseId, initial.revision).completed()
    val updatedCase = checkNotNull(demo.repository.getCase(initial.caseId))
    check(staleUpdate.revision == 3L && updatedCase.revision == 3L)
    check(updatedCase.risk == Risk.HIGH)
    check(updatedCase.evidence.map { it.analysis.risk } == listOf(Risk.INSUFFICIENT, Risk.HIGH, Risk.CAUTION))
    check(updatedCase.evidence.first() == initialCase.evidence.single()) { "Original analysis changed" }
    println("PASS: append, keep the original analysis, deduplicate and merge a stale revision")

    val syntheticPrivateText = "Mã xác minh mẫu là 123456."
    val masked = demo.submitManual(syntheticPrivateText).completed()
    val maskedCase = checkNotNull(demo.repository.getCase(masked.caseId))
    check(maskedCase.risk == Risk.INSUFFICIENT && "123456" !in maskedCase.toString())
    println("PASS: preview masks arbitrary input")

    check(demo.coordinator.submit(SubmitRequest(Source.SMS, DemoSamples.HIGH)) ==
        SubmitResult.Rejected(SubmitError.UNSUPPORTED_SOURCE))
    val qr = demo.coordinator.submit(SubmitRequest(Source.QR, DemoSamples.HIGH)).completed()
    check(demo.repository.getCase(qr.caseId)?.evidence?.single()?.source == Source.QR)
    println("PASS: Confirmed QR uses the interactive flow; SMS stays separate")
    println("All kim-preview checks passed.")
}

private suspend fun DemoAnalysis.submitManual(
    text: String,
    caseId: String? = null,
    expectedRevision: Long? = null,
): SubmitResult = coordinator.submit(SubmitRequest(Source.MANUAL, text, caseId, expectedRevision))

private fun SubmitResult.completed(): SubmitResult.Completed {
    check(this is SubmitResult.Completed) { "Expected a completed submission, got $this" }
    return this
}
