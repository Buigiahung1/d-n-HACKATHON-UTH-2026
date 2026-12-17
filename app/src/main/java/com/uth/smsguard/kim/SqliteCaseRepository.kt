package com.uth.smsguard.kim

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source
import uth.antiscam.data.repository.CaseRepository

class SqliteCaseRepository(
    private val helper: CaseDatabase,
    private val changes: DatabaseChanges,
) : CaseRepository {
    private val lock = Any()

    fun observeHistory(): Flow<List<CaseSummary>> = changes.version.map {
        withContext(Dispatchers.IO) { listHistory() }
    }.distinctUntilChanged()

    fun observeInbox(): Flow<List<InboxEntry>> = changes.version.map {
        withContext(Dispatchers.IO) { listInbox() }
    }.distinctUntilChanged()

    fun observeCase(caseId: String): Flow<CaseFile?> = changes.version.map {
        withContext(Dispatchers.IO) { getCase(caseId) }
    }.distinctUntilChanged()

    private fun listHistory(): List<CaseSummary> = synchronized(lock) {
        val result = mutableListOf<CaseSummary>()
        helper.readableDatabase.rawQuery(
            """SELECT case_id, risk, summary, revision, updated_at FROM case_files
               WHERE updated_at>=? ORDER BY updated_at DESC, case_id DESC""",
            arrayOf(caseCutoff().toString()),
        ).use { rows ->
            while (rows.moveToNext()) result += CaseSummary(
                rows.string("case_id"), riskOf(rows.string("risk")), rows.string("summary"),
                rows.long("revision"), rows.long("updated_at"),
            )
        }
        result
    }

    private fun listInbox(): List<InboxEntry> = synchronized(lock) {
        val result = mutableListOf<InboxEntry>()
        helper.readableDatabase.rawQuery(
            """SELECT c.case_id, c.risk, c.summary, c.updated_at, i.seen
               FROM inbox_items i JOIN case_files c ON c.case_id=i.case_id
               WHERE c.updated_at>=? ORDER BY c.updated_at DESC, c.case_id DESC""",
            arrayOf(caseCutoff().toString()),
        ).use { rows ->
            while (rows.moveToNext()) result += InboxEntry(
                rows.string("case_id"), riskOf(rows.string("risk")), rows.string("summary"),
                rows.long("updated_at"), rows.getInt(rows.getColumnIndexOrThrow("seen")) != 0,
            )
        }
        result
    }

    override suspend fun getCase(caseId: String): CaseFile? = synchronized(lock) {
        readCase(helper.readableDatabase, caseId)
    }

    override suspend fun createCase(caseFile: CaseFile) {
        synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                insertCase(db, caseFile)
                caseFile.evidence.forEach { insertEvidence(db, caseFile.caseId, it) }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        changes.publish()
    }

    override suspend fun updateCase(caseId: String, update: (CaseFile) -> CaseFile): CaseFile? {
        var didChange = false
        val result = synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                val current = readCase(db, caseId)
                if (current == null) {
                    db.setTransactionSuccessful()
                    return@synchronized null
                }
                val changed = update(current)
                if (changed != current) {
                    check(changed.caseId == caseId && changed.revision == current.revision + 1)
                    db.update("case_files", caseValues(changed), "case_id=?", arrayOf(caseId))
                    val existingIds = current.evidence.mapTo(mutableSetOf()) { it.evidenceId }
                    changed.evidence.filterNot { it.evidenceId in existingIds }
                        .forEach { insertEvidence(db, caseId, it) }
                    didChange = true
                }
                db.setTransactionSuccessful()
                changed
            } finally {
                db.endTransaction()
            }
        }
        if (didChange) changes.publish()
        return result
    }

    fun deleteCase(caseId: String): Boolean {
        val removed = synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.delete("sms_jobs", "case_id=?", arrayOf(caseId))
                val deleted = db.delete("case_files", "case_id=?", arrayOf(caseId)) > 0
                db.setTransactionSuccessful()
                deleted
            } finally {
                db.endTransaction()
            }
        }
        if (removed) changes.publish()
        return removed
    }

    fun deleteAll() {
        synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.delete("sms_jobs", null, null)
                db.delete("case_files", null, null)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        changes.publish()
    }

    fun markInboxSeen(caseId: String): Boolean {
        val updated = synchronized(lock) {
            helper.writableDatabase.update("inbox_items", ContentValues().apply { put("seen", 1) },
                "case_id=? AND seen=0", arrayOf(caseId)) > 0
        }
        if (updated) changes.publish()
        return updated
    }

    /** The case and SMS job become visible together. A stale claim cannot publish a result. */
    fun commitSmsCase(eventKey: String, claimToken: String, caseFile: CaseFile): Boolean {
        val committed = synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                val owner = db.rawQuery(
                    "SELECT 1 FROM sms_jobs WHERE event_key=? AND state='running' AND claim_token=?",
                    arrayOf(eventKey, claimToken),
                ).use { it.moveToFirst() }
                if (!owner) {
                    db.setTransactionSuccessful()
                    return@synchronized false
                }
                insertCase(db, caseFile)
                caseFile.evidence.forEach { insertEvidence(db, caseFile.caseId, it) }
                if (caseFile.risk == Risk.HIGH || caseFile.risk == Risk.CAUTION) {
                    db.insertOrThrow("inbox_items", null, ContentValues().apply {
                        put("case_id", caseFile.caseId)
                        put("severity", caseFile.risk.code)
                        put("system_state", if (caseFile.risk == Risk.HIGH) "pending" else "none")
                    })
                }
                val changed = db.update("sms_jobs", ContentValues().apply {
                    put("state", "done")
                    put("case_id", caseFile.caseId)
                    putNull("payload_masked")
                    putNull("claim_token")
                }, "event_key=? AND claim_token=?", arrayOf(eventKey, claimToken))
                check(changed == 1)
                db.setTransactionSuccessful()
                true
            } finally {
                db.endTransaction()
            }
        }
        if (committed) changes.publish()
        return committed
    }

    fun pendingHighRiskCaseIds(since: Long = 0L): List<String> = synchronized(lock) {
        val ids = mutableListOf<String>()
        helper.readableDatabase.rawQuery(
            """SELECT i.case_id FROM inbox_items i JOIN case_files c ON c.case_id=i.case_id
               WHERE i.severity='high' AND i.system_state='pending' AND c.updated_at>=?""",
            arrayOf(maxOf(caseCutoff(), since).toString()),
        ).use { rows -> while (rows.moveToNext()) ids += rows.getString(0) }
        ids
    }

    fun markNotificationPosted(caseId: String) = synchronized(lock) {
        helper.writableDatabase.update("inbox_items", ContentValues().apply {
            put("system_state", "posted")
        }, "case_id=?", arrayOf(caseId))
        Unit
    }

    private fun insertCase(db: SQLiteDatabase, case: CaseFile) {
        db.insertOrThrow("case_files", null, caseValues(case))
    }

    private fun caseValues(case: CaseFile) = ContentValues().apply {
        put("case_id", case.caseId)
        put("revision", case.revision)
        put("risk", case.risk.code)
        put("summary", case.summary)
        put("verification_steps", strings(case.verificationSteps))
        put("created_at", case.createdAtMillis)
        put("updated_at", case.updatedAtMillis)
    }

    private fun insertEvidence(db: SQLiteDatabase, caseId: String, item: Evidence) {
        val result = item.analysis
        db.insertOrThrow("evidence", null, ContentValues().apply {
            put("evidence_id", item.evidenceId)
            put("case_id", caseId)
            put("source", item.source.name)
            put("content_masked", item.contentMasked)
            put("content_hmac", item.contentHmac)
            put("captured_at", item.capturedAtMillis)
            put("risk", result.risk.code)
            put("summary", result.summary)
            put("verification_steps", strings(result.verificationSteps))
            put("engine_version", result.engineVersion)
            if (result.score == null) putNull("score") else put("score", result.score)
        })
        result.signals.forEach { signal ->
            db.insertOrThrow("signals", null, ContentValues().apply {
                put("evidence_id", item.evidenceId)
                put("kind", signal.kind)
                put("excerpt_masked", signal.excerptMasked)
                put("reason", signal.reason)
            })
        }
    }

    private fun readCase(db: SQLiteDatabase, caseId: String): CaseFile? {
        db.rawQuery("SELECT * FROM case_files WHERE case_id=?", arrayOf(caseId)).use { caseRows ->
            if (!caseRows.moveToFirst()) return null
            if (caseRows.long("updated_at") < System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000) return null
            val evidence = mutableListOf<Evidence>()
            db.rawQuery("SELECT * FROM evidence WHERE case_id=? ORDER BY captured_at, rowid", arrayOf(caseId)).use { rows ->
                while (rows.moveToNext()) {
                    val evidenceId = rows.string("evidence_id")
                    val signals = mutableListOf<Signal>()
                    db.rawQuery("SELECT * FROM signals WHERE evidence_id=? ORDER BY signal_id", arrayOf(evidenceId)).use { signalRows ->
                        while (signalRows.moveToNext()) {
                            signals += Signal(evidenceId, signalRows.string("kind"),
                                signalRows.string("excerpt_masked"), signalRows.string("reason"))
                        }
                    }
                    val scoreIndex = rows.getColumnIndexOrThrow("score")
                    evidence += Evidence(
                        evidenceId, Source.valueOf(rows.string("source")), rows.string("content_masked"),
                        rows.string("content_hmac"), rows.long("captured_at"),
                        AnalysisResult(
                            riskOf(rows.string("risk")), rows.string("summary"), signals,
                            parseStrings(rows.string("verification_steps")), rows.string("engine_version"),
                            if (rows.isNull(scoreIndex)) null else rows.getDouble(scoreIndex),
                        ),
                    )
                }
            }
            return CaseFile(caseId, caseRows.long("revision"), riskOf(caseRows.string("risk")),
                caseRows.string("summary"), evidence, parseStrings(caseRows.string("verification_steps")),
                caseRows.long("created_at"), caseRows.long("updated_at"))
        }
    }

    private fun Cursor.string(column: String) = getString(getColumnIndexOrThrow(column))
    private fun Cursor.long(column: String) = getLong(getColumnIndexOrThrow(column))
    private fun strings(values: List<String>) = JSONArray(values).toString()
    private fun parseStrings(json: String) = JSONArray(json).let { array ->
        List(array.length()) { array.getString(it) }
    }
    private fun riskOf(code: String) = Risk.entries.single { it.code == code }
    private fun caseCutoff() = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
}
