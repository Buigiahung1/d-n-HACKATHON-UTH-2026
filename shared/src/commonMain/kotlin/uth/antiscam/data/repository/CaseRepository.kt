package uth.antiscam.data.repository

import uth.antiscam.core.model.CaseFile

interface CaseRepository {
    suspend fun getCase(caseId: String): CaseFile?

    /** Inserts a new case. An existing ID is a storage error. */
    suspend fun createCase(caseFile: CaseFile)

    /** Reads and updates an existing case atomically. An unchanged value is a no-op. */
    suspend fun updateCase(caseId: String, update: (CaseFile) -> CaseFile): CaseFile?
}
