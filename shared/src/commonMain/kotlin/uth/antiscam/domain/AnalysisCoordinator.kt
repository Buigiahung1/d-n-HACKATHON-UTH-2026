package uth.antiscam.domain

import kotlin.coroutines.cancellation.CancellationException
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitError
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.core.model.TextPreprocessor
import uth.antiscam.data.repository.CaseRepository

class AnalysisCoordinator(
    private val repository: CaseRepository,
    private val analyzer: Analyzer,
    private val preprocessor: TextPreprocessor,
    private val newId: () -> String,
    private val nowMillis: () -> Long,
    private val contentHmac: (String) -> String,
) {
    suspend fun submit(request: SubmitRequest): SubmitResult {
        if (request.source == Source.SMS) {
            return SubmitResult.Rejected(SubmitError.UNSUPPORTED_SOURCE)
        }
        if (request.caseId?.isBlank() == true || request.smsMeta != null ||
            (request.expectedRevision != null && (request.caseId == null || request.expectedRevision < 1))
        ) {
            return SubmitResult.Rejected(SubmitError.INVALID_REQUEST)
        }

        return try {
            submitInteractive(request)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            SubmitResult.Rejected(SubmitError.STORAGE_ERROR)
        }
    }

    private suspend fun submitInteractive(request: SubmitRequest): SubmitResult {
        val normalized = try {
            preprocessor.normalize(request.payload)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return SubmitResult.Rejected(SubmitError.ANALYSIS_ERROR)
        }
        if (normalized.isBlank()) return SubmitResult.Rejected(SubmitError.EMPTY_PAYLOAD)

        val fingerprint = contentHmac(normalized)
        val caseId = request.caseId
        if (caseId != null) {
            val existing = repository.getCase(caseId)
                ?: return SubmitResult.Rejected(SubmitError.CASE_NOT_FOUND)
            if (request.expectedRevision != null && request.expectedRevision > existing.revision) {
                return SubmitResult.Rejected(SubmitError.REVISION_CONFLICT)
            }
            if (existing.evidence.any { it.contentHmac == fingerprint }) return existing.completed()
        }

        val evidence = analyzeEvidence(request.source, normalized, fingerprint)
            ?: return SubmitResult.Rejected(SubmitError.ANALYSIS_ERROR)

        if (caseId == null) {
            val created = buildCase(newId(), evidence, previous = null)
            repository.createCase(created)
            return created.completed()
        }

        // Re-read the case inside the write transaction so concurrent additions are preserved.
        val updated = repository.updateCase(caseId) { current ->
            if (current.evidence.any { it.contentHmac == fingerprint }) current
            else buildCase(caseId, evidence, current)
        } ?: return SubmitResult.Rejected(SubmitError.CASE_NOT_FOUND)
        return updated.completed()
    }

    private suspend fun analyzeEvidence(source: Source, normalized: String, fingerprint: String): Evidence? {
        return try {
            val masked = preprocessor.mask(normalized, source)
            if (masked.isBlank()) return null

            val evidenceId = newId()
            val analysis = analyzer.analyzeInput(evidenceId, normalized, masked, source)
            if (!analysis.isValidFor(evidenceId, masked)) return null

            Evidence(evidenceId, source, masked, fingerprint, nowMillis(), analysis)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    private fun AnalysisResult.isValidFor(evidenceId: String, masked: String): Boolean =
        summary.isNotBlank() && engineVersion.isNotBlank() &&
            verificationSteps.isNotEmpty() && verificationSteps.none { it.isBlank() } &&
            signals.all { signal ->
                signal.evidenceId == evidenceId && signal.excerptMasked.isNotBlank() &&
                    masked.contains(signal.excerptMasked)
            }

    private fun buildCase(caseId: String, added: Evidence, previous: CaseFile?): CaseFile {
        val evidence = previous?.evidence.orEmpty() + added
        val risk = CaseRiskAggregator.aggregate(evidence.map { it.analysis.risk })
        val strongest = evidence.first { it.analysis.risk == risk }.analysis
        val steps = strongest.verificationSteps + evidence.flatMap { it.analysis.verificationSteps }
        val updatedAt = maxOf(previous?.updatedAtMillis ?: added.capturedAtMillis, added.capturedAtMillis)

        return CaseFile(
            caseId = caseId,
            revision = (previous?.revision ?: 0L) + 1L,
            risk = risk,
            summary = strongest.summary,
            evidence = evidence,
            verificationSteps = steps.distinct(),
            createdAtMillis = previous?.createdAtMillis ?: updatedAt,
            updatedAtMillis = updatedAt,
        )
    }

    private fun CaseFile.completed() = SubmitResult.Completed(caseId, revision)
}
