package com.uth.smsguard.kim

import android.content.Context
import com.uth.smsguard.platform.sms.SmsEvent
import com.uth.smsguard.platform.sms.SmsMetadata
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

/** Runs against an isolated on-device SQLite file; no user cases are changed. */
internal fun verifyKimStorage(context: Context): Int {
    val name = "anti_scam_checks_${UUID.randomUUID()}.db"
    var database: CaseDatabase? = null
    try {
        database = CaseDatabase(context, name)
        val changes = DatabaseChanges()
        val jobs = SmsJobStore(database, ModelTextPreprocessor(), AndroidHmac(), changes)
        val repository = SqliteCaseRepository(database, changes)
        val timestamp = System.currentTimeMillis()
        val metadata = SmsMetadata(2, 1, "3gpp", null, null, 1)
        val first = SmsEvent("Ma OTP 123456. Khong chia se.", "BANK-DEMO", timestamp, metadata)
        val second = SmsEvent("Ma OTP 654321. Khong chia se.", "BANK-DEMO", timestamp, metadata)

        val firstKey = jobs.record(first)
        check(jobs.record(first) == firstKey) { "Duplicate SMS produced a second key" }
        val secondKey = jobs.record(second)
        check(secondKey != firstKey) { "Two OTP values were merged" }
        val firstClaim = checkNotNull(jobs.claim(firstKey))
        check(jobs.claim(firstKey) == null) { "A running Job was claimed twice" }
        check(!firstClaim.payloadMasked.contains("123456")) { "Raw OTP was saved" }

        val caseId = UUID.randomUUID().toString()
        val evidenceId = UUID.randomUUID().toString()
        val analysis = AnalysisResult(Risk.HIGH, "Can xac minh", emptyList(),
            listOf("Lien he kenh chinh thuc"), "storage-check", 0.9)
        val caseFile = CaseFile(caseId, 1, Risk.HIGH, analysis.summary,
            listOf(Evidence(evidenceId, Source.SMS, firstClaim.payloadMasked, firstKey,
                timestamp, analysis)), analysis.verificationSteps, timestamp, timestamp)
        check(repository.commitSmsCase(firstKey, firstClaim.claimToken, caseFile))
        check(!repository.commitSmsCase(firstKey, firstClaim.claimToken, caseFile)) {
            "The same claim committed twice"
        }
        check(repository.pendingHighRiskCaseIds() == listOf(caseId))
        check(repository.pendingHighRiskCaseIds(timestamp + 1).isEmpty()) {
            "An SMS from the quiet interval would be posted after resuming alerts"
        }
        check(repository.pendingHighRiskCaseIds(timestamp) == listOf(caseId))
        check(repository.markInboxSeen(caseId))
        check(!repository.markInboxSeen(caseId))

        val secondClaim = checkNotNull(jobs.claim(secondKey))
        check(!jobs.fail(secondClaim, permanent = true))
        check(jobs.retryFailed(secondKey))
        check(jobs.claim(secondKey) != null) { "Failed Job did not retry" }

        database.close()
        database = CaseDatabase(context, name)
        val reopened = SqliteCaseRepository(database, DatabaseChanges())
        runBlocking {
            check(reopened.getCase(caseId)?.revision == 1L) { "Case did not survive reopen" }
            check(reopened.observeInbox().first().single().seen) { "Seen state did not survive reopen" }
        }
        check(reopened.deleteCase(caseId))
        runBlocking { check(reopened.getCase(caseId) == null) }
        check(reopened.pendingHighRiskCaseIds().isEmpty())
        return 5
    } finally {
        database?.close()
        context.deleteDatabase(name)
    }
}
