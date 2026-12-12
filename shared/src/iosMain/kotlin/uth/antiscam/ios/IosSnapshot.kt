package uth.antiscam.ios

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source
import uth.antiscam.data.repository.CaseRepository

/** All methods are invoked serially by the iOS app on its analysis queue. */
internal class IosCaseStore(snapshot: String?, private val save: (String) -> Boolean) : CaseRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private var cases = snapshot?.let { json.decodeFromString<Snapshot>(it).restore() }.orEmpty()

    fun history(now: Long): List<CaseFile> = cases.values.filter { it.isCurrent(now) }.sortedByDescending { it.updatedAtMillis }

    override suspend fun getCase(caseId: String): CaseFile? = cases[caseId]

    override suspend fun createCase(caseFile: CaseFile) {
        check(caseFile.caseId !in cases)
        publish(cases + (caseFile.caseId to caseFile))
    }

    override suspend fun updateCase(caseId: String, update: (CaseFile) -> CaseFile): CaseFile? {
        val old = cases[caseId] ?: return null
        val replacement = update(old)
        if (replacement != old) publish(cases + (caseId to replacement))
        return replacement
    }

    fun delete(caseId: String?): Boolean = try {
        val remaining = if (caseId == null) emptyMap() else cases - caseId
        if (remaining != cases) publish(remaining)
        true
    } catch (_: Exception) {
        false
    }

    fun prune(now: Long) {
        val current = cases.filterValues { it.isCurrent(now) }
        if (current != cases) publish(current)
    }

    private fun publish(next: Map<String, CaseFile>) {
        val snapshot = Snapshot(version = 1, cases = next.values.map(::SavedCase))
        check(save(json.encodeToString(Snapshot.serializer(), snapshot))) { "Unable to write case snapshot" }
        cases = next
    }

    private fun CaseFile.isCurrent(now: Long): Boolean = updatedAtMillis > now - 30L * 24 * 60 * 60 * 1000
}

@Serializable
private data class Snapshot(val version: Int, val cases: List<SavedCase>) {
    fun restore(): Map<String, CaseFile> {
        require(version == 1)
        return cases.map(SavedCase::restore).associateBy(CaseFile::caseId)
    }
}

@Serializable
private data class SavedCase(
    val id: String, val revision: Long, val risk: String, val summary: String, val evidence: List<SavedEvidence>,
    val steps: List<String>, val created: Long, val updated: Long,
) {
    constructor(case: CaseFile) : this(
        case.caseId, case.revision, case.risk.name, case.summary, case.evidence.map(::SavedEvidence),
        case.verificationSteps, case.createdAtMillis, case.updatedAtMillis,
    )

    fun restore() = CaseFile(id, revision, Risk.valueOf(risk), summary, evidence.map(SavedEvidence::restore), steps, created, updated)
}

@Serializable
private data class SavedEvidence(
    val id: String, val source: String, val masked: String, val hmac: String, val captured: Long, val risk: String,
    val summary: String, val signals: List<SavedSignal>, val steps: List<String>, val engine: String, val score: Double?,
) {
    constructor(item: Evidence) : this(
        item.evidenceId, item.source.name, item.contentMasked, item.contentHmac, item.capturedAtMillis,
        item.analysis.risk.name, item.analysis.summary, item.analysis.signals.map(::SavedSignal),
        item.analysis.verificationSteps, item.analysis.engineVersion, item.analysis.score,
    )

    fun restore() = Evidence(
        id, Source.valueOf(source), masked, hmac, captured,
        AnalysisResult(Risk.valueOf(risk), summary, signals.map { it.restore(id) }, steps, engine, score),
    )
}

@Serializable
private data class SavedSignal(val kind: String, val excerpt: String, val reason: String) {
    constructor(signal: Signal) : this(signal.kind, signal.excerptMasked, signal.reason)
    fun restore(evidenceId: String) = Signal(evidenceId, kind, excerpt, reason)
}
