package uth.antiscam.demo

import uth.antiscam.core.model.CaseFile
import uth.antiscam.data.repository.CaseRepository

class InMemoryCaseRepository : CaseRepository {
    private val lock = Any()
    private val cases = mutableMapOf<String, CaseFile>()

    override suspend fun getCase(caseId: String): CaseFile? = synchronized(lock) {
        cases[caseId]
    }

    override suspend fun createCase(caseFile: CaseFile) {
        synchronized(lock) {
            check(caseFile.caseId !in cases)
            cases[caseFile.caseId] = caseFile
        }
    }

    override suspend fun updateCase(caseId: String, update: (CaseFile) -> CaseFile): CaseFile? =
        synchronized(lock) {
            val current = cases[caseId] ?: return@synchronized null
            val updated = update(current)
            if (updated != current) cases[caseId] = updated
            updated
        }
}
