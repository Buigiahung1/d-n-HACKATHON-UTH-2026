package com.uth.smsguard.kim

import uth.antiscam.core.model.Risk

data class CaseSummary(
    val caseId: String,
    val risk: Risk,
    val summary: String,
    val revision: Long,
    val updatedAtMillis: Long,
)

data class InboxEntry(
    val caseId: String,
    val risk: Risk,
    val summary: String,
    val updatedAtMillis: Long,
    val seen: Boolean,
)

enum class JobState { QUEUED, RUNNING, RETRY, FAILED, DONE }

data class JobStatus(
    val eventKey: String,
    val state: JobState,
    val attempts: Int,
    val nextAtMillis: Long?,
    val caseId: String?,
)
