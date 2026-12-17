package com.uth.smsguard.kim

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.uth.smsguard.platform.sms.SmsEvent
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ClaimedSmsJob(val eventKey: String, val payloadMasked: String, val claimToken: String, val attempts: Int)

class SmsJobStore(
    private val helper: CaseDatabase,
    private val preprocessor: ModelTextPreprocessor,
    private val hmac: AndroidHmac,
    private val changes: DatabaseChanges,
) {
    private val lock = Any()

    fun observeJobs(): Flow<List<JobStatus>> = changes.version.map {
        withContext(Dispatchers.IO) { listJobs() }
    }.distinctUntilChanged()

    fun observeJob(eventKey: String): Flow<JobStatus?> = changes.version.map {
        withContext(Dispatchers.IO) { getJob(eventKey) }
    }.distinctUntilChanged()

    private fun listJobs(): List<JobStatus> = synchronized(lock) {
        val result = mutableListOf<JobStatus>()
        helper.readableDatabase.rawQuery(
            """SELECT j.event_key,j.state,j.attempts,j.next_at,j.case_id FROM sms_jobs j
               WHERE (j.state!='done' AND j.received_at>=?) OR
                 (j.state='done' AND EXISTS (SELECT 1 FROM case_files c
                   WHERE c.case_id=j.case_id AND c.updated_at>=?))
               ORDER BY j.received_at DESC, j.event_key DESC""",
            arrayOf(jobCutoff().toString(), caseCutoff().toString()),
        ).use { rows -> while (rows.moveToNext()) result += rows.jobStatus() }
        result
    }

    private fun getJob(eventKey: String): JobStatus? = synchronized(lock) {
        helper.readableDatabase.rawQuery(
            """SELECT j.event_key,j.state,j.attempts,j.next_at,j.case_id FROM sms_jobs j
               WHERE j.event_key=? AND ((j.state!='done' AND j.received_at>=?) OR
                 (j.state='done' AND EXISTS (SELECT 1 FROM case_files c
                   WHERE c.case_id=j.case_id AND c.updated_at>=?)))""",
            arrayOf(eventKey, jobCutoff().toString(), caseCutoff().toString()),
        ).use { rows -> if (rows.moveToFirst()) rows.jobStatus() else null }
    }

    private fun Cursor.jobStatus() = JobStatus(
        eventKey = getString(0),
        state = JobState.valueOf(getString(1).uppercase(Locale.ROOT)),
        attempts = getInt(2),
        nextAtMillis = if (isNull(3)) null else getLong(3),
        caseId = if (isNull(4)) null else getString(4),
    )

    /** Called within the receiver's short async window before WorkManager enqueue. */
    fun record(event: SmsEvent): String {
        val (key, inserted) = synchronized(lock) {
            val key = hmac.smsEvent(event)
            val masked = preprocessor.mask(preprocessor.normalize(event.body))
            val values = ContentValues().apply {
                put("event_key", key)
                put("state", "queued")
                put("attempts", 0)
                put("payload_masked", masked)
                put("received_at", System.currentTimeMillis())
            }
            key to (helper.writableDatabase.insertWithOnConflict(
                "sms_jobs", null, values, SQLiteDatabase.CONFLICT_IGNORE,
            ) != -1L)
        }
        if (inserted) changes.publish()
        return key
    }

    fun claim(eventKey: String): ClaimedSmsJob? {
        val claimed = synchronized(lock) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                val job = db.rawQuery(
                    "SELECT state, attempts, payload_masked, next_at, received_at FROM sms_jobs WHERE event_key=?",
                    arrayOf(eventKey),
                ).use { rows ->
                    if (!rows.moveToFirst()) null else {
                        val nextAt = if (rows.isNull(3)) 0L else rows.getLong(3)
                        if ((rows.getString(0) != "queued" && rows.getString(0) != "retry") ||
                            rows.getInt(1) >= 3 || nextAt > System.currentTimeMillis() ||
                            rows.getLong(4) < System.currentTimeMillis() - 24L * 60 * 60 * 1000) null
                        else Pair(rows.getInt(1), rows.getString(2))
                    }
                }
                if (job == null || job.second == null) {
                    db.setTransactionSuccessful()
                    return@synchronized null
                }
                val token = UUID.randomUUID().toString()
                db.update("sms_jobs", ContentValues().apply {
                    put("state", "running")
                    put("attempts", job.first + 1)
                    put("claim_token", token)
                    putNull("next_at")
                }, "event_key=?", arrayOf(eventKey))
                db.setTransactionSuccessful()
                ClaimedSmsJob(eventKey, job.second, token, job.first + 1)
            } finally {
                db.endTransaction()
            }
        }
        if (claimed != null) changes.publish()
        return claimed
    }

    fun fail(job: ClaimedSmsJob, permanent: Boolean): Boolean {
        val retry = !permanent && job.attempts < 3
        val updated = synchronized(lock) {
            helper.writableDatabase.update("sms_jobs", ContentValues().apply {
                put("state", if (retry) "retry" else "failed")
                putNull("claim_token")
                if (retry) put("next_at", System.currentTimeMillis() + (30_000L shl (job.attempts - 1)))
            }, "event_key=? AND claim_token=?", arrayOf(job.eventKey, job.claimToken))
        }
        if (updated > 0) changes.publish()
        return updated > 0 && retry
    }

    fun recoverOrphans() {
        val updated = synchronized(lock) {
            val db = helper.writableDatabase
            val retried = db.update("sms_jobs", ContentValues().apply {
                put("state", "retry")
                putNull("claim_token")
                putNull("next_at")
            }, "state='running' AND attempts<3", null)
            val failed = db.update("sms_jobs", ContentValues().apply {
                put("state", "failed")
                putNull("claim_token")
            }, "state='running' AND attempts>=3", null)
            retried + failed
        }
        if (updated > 0) changes.publish()
    }

    fun schedulableKeys(): List<String> = synchronized(lock) {
        val keys = mutableListOf<String>()
        helper.readableDatabase.rawQuery(
            "SELECT event_key FROM sms_jobs WHERE state IN ('queued','retry') AND received_at>?",
            arrayOf((System.currentTimeMillis() - 24 * 60 * 60 * 1000L).toString()),
        ).use { rows -> while (rows.moveToNext()) keys += rows.getString(0) }
        keys
    }

    fun isPending(eventKey: String): Boolean = synchronized(lock) {
        helper.readableDatabase.rawQuery("SELECT state, received_at FROM sms_jobs WHERE event_key=?", arrayOf(eventKey)).use {
            it.moveToFirst() && it.getString(0) in setOf("queued", "retry") &&
                it.getLong(1) >= System.currentTimeMillis() - 24L * 60 * 60 * 1000
        }
    }

    fun retryFailed(eventKey: String): Boolean {
        val updated = synchronized(lock) {
            helper.writableDatabase.update("sms_jobs", ContentValues().apply {
                put("state", "queued")
                put("attempts", 0)
                putNull("claim_token")
                putNull("next_at")
            }, "event_key=? AND state='failed' AND received_at>=?",
                arrayOf(eventKey, (System.currentTimeMillis() - 24L * 60 * 60 * 1000).toString())) > 0
        }
        if (updated) changes.publish()
        return updated
    }

    private fun jobCutoff() = System.currentTimeMillis() - 24L * 60 * 60 * 1000
    private fun caseCutoff() = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
}
