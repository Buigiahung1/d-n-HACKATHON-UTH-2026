package com.uth.smsguard.kim

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal
import uth.antiscam.core.model.Source
import uth.antiscam.data.repository.CaseRepository

class SqliteCaseRepository(private val helper: CaseDatabase) : CaseRepository {
    private val lock = Any()

    override suspend fun getCase(caseId: String): CaseFile? = synchronized(lock) {
        readCase(helper.readableDatabase, caseId)
    }

    override suspend fun createCase(caseFile: CaseFile) = synchronized(lock) {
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

    override suspend fun updateCase(caseId: String, update: (CaseFile) -> CaseFile): CaseFile? =
        synchronized(lock) {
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
                }
                db.setTransactionSuccessful()
                changed
            } finally {
                db.endTransaction()
            }
        }

    fun deleteCase(caseId: String): Boolean = synchronized(lock) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("sms_jobs", "case_id=?", arrayOf(caseId))
            val removed = db.delete("case_files", "case_id=?", arrayOf(caseId)) > 0
            db.setTransactionSuccessful()
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun deleteAll() = synchronized(lock) {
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

    /** The case and SMS job become visible together. A stale claim cannot publish a result. */
    fun commitSmsCase(eventKey: String, claimToken: String, caseFile: CaseFile): Boolean = synchronized(lock) {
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

    fun pendingHighRiskCaseIds(): List<String> = synchronized(lock) {
        val ids = mutableListOf<String>()
        helper.readableDatabase.rawQuery(
            "SELECT case_id FROM inbox_items WHERE severity='high' AND system_state='pending'", null,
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
}
