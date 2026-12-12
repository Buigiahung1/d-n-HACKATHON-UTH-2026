package com.uth.smsguard.kim

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.uth.smsguard.platform.sms.SmsEvent
import java.util.UUID

data class ClaimedSmsJob(val eventKey: String, val payloadMasked: String, val claimToken: String, val attempts: Int)

class SmsJobStore(
    private val helper: CaseDatabase,
    private val preprocessor: ModelTextPreprocessor,
    private val hmac: AndroidHmac,
) {
    private val lock = Any()

    /** Called within the receiver's short async window before WorkManager enqueue. */
    fun record(event: SmsEvent): String = synchronized(lock) {
        val key = hmac.smsEvent(event)
        val masked = preprocessor.mask(preprocessor.normalize(event.body))
        val values = ContentValues().apply {
            put("event_key", key)
            put("state", "queued")
            put("attempts", 0)
            put("payload_masked", masked)
            put("received_at", System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict("sms_jobs", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        key
    }

    fun claim(eventKey: String): ClaimedSmsJob? = synchronized(lock) {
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

    fun fail(job: ClaimedSmsJob, permanent: Boolean): Boolean = synchronized(lock) {
        val retry = !permanent && job.attempts < 3
        helper.writableDatabase.update("sms_jobs", ContentValues().apply {
            put("state", if (retry) "retry" else "failed")
            putNull("claim_token")
            if (retry) put("next_at", System.currentTimeMillis() + (30_000L shl (job.attempts - 1)))
        }, "event_key=? AND claim_token=?", arrayOf(job.eventKey, job.claimToken))
        retry
    }

    fun recoverOrphans() = synchronized(lock) {
        helper.writableDatabase.execSQL("UPDATE sms_jobs SET state='retry', claim_token=NULL, next_at=NULL WHERE state='running' AND attempts<3")
        helper.writableDatabase.execSQL("UPDATE sms_jobs SET state='failed', claim_token=NULL WHERE state='running' AND attempts>=3")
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
}
