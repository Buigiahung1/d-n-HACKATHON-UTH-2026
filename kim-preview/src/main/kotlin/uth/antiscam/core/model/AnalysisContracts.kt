package uth.antiscam.core.model

enum class Source { MANUAL, SMS, QR }

enum class Risk(val code: String) {
    HIGH("high"),
    CAUTION("caution"),
    NO_SIGNAL("no_signal"),
    INSUFFICIENT("insufficient"),
}

class SmsMeta(
    val sender: String,
    val originalTimestampMillis: Long,
    val simId: String? = null,
    val multipartId: String? = null,
)

/** The raw payload is used only during submission. */
class SubmitRequest(
    val source: Source,
    val payload: String,
    val caseId: String? = null,
    val expectedRevision: Long? = null,
    val smsMeta: SmsMeta? = null,
)

sealed interface SubmitResult {
    data class Completed(val caseId: String, val revision: Long) : SubmitResult

    /** Returned once the SMS job has been saved durably. */
    data class Queued(val eventKey: String) : SubmitResult

    data class Rejected(val error: SubmitError) : SubmitResult
}

enum class SubmitError {
    EMPTY_PAYLOAD,
    INVALID_REQUEST,
    UNSUPPORTED_SOURCE,
    CASE_NOT_FOUND,
    REVISION_CONFLICT,
    ANALYSIS_ERROR,
    STORAGE_ERROR,
}

data class Signal(
    val evidenceId: String,
    val kind: String,
    val excerptMasked: String,
    val reason: String,
)

data class AnalysisResult(
    val risk: Risk,
    val summary: String,
    val signals: List<Signal>,
    val verificationSteps: List<String>,
    val engineVersion: String,
    val score: Double? = null,
)

data class Evidence(
    val evidenceId: String,
    val source: Source,
    val contentMasked: String,
    val contentHmac: String,
    val capturedAtMillis: Long,
    val analysis: AnalysisResult,
)

data class CaseFile(
    val caseId: String,
    val revision: Long,
    val risk: Risk,
    val summary: String,
    val evidence: List<Evidence>,
    val verificationSteps: List<String>,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)
