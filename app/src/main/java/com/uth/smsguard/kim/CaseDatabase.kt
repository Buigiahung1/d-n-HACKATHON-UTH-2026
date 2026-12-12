package com.uth.smsguard.kim

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** SQLite backing store shared by cases, evidence, Inbox items and SMS jobs. */
class CaseDatabase(context: Context, name: String = "anti_scam.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE case_files (
            case_id TEXT PRIMARY KEY, revision INTEGER NOT NULL, risk TEXT NOT NULL,
            summary TEXT NOT NULL, verification_steps TEXT NOT NULL,
            created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
        )""")
        db.execSQL("""CREATE TABLE evidence (
            evidence_id TEXT PRIMARY KEY, case_id TEXT NOT NULL REFERENCES case_files(case_id) ON DELETE CASCADE,
            source TEXT NOT NULL, content_masked TEXT NOT NULL, content_hmac TEXT NOT NULL,
            captured_at INTEGER NOT NULL, risk TEXT NOT NULL, summary TEXT NOT NULL,
            verification_steps TEXT NOT NULL, engine_version TEXT NOT NULL, score REAL,
            UNIQUE(case_id, content_hmac)
        )""")
        db.execSQL("""CREATE TABLE signals (
            signal_id INTEGER PRIMARY KEY AUTOINCREMENT,
            evidence_id TEXT NOT NULL REFERENCES evidence(evidence_id) ON DELETE CASCADE,
            kind TEXT NOT NULL, excerpt_masked TEXT NOT NULL, reason TEXT NOT NULL
        )""")
        db.execSQL("""CREATE TABLE sms_jobs (
            event_key TEXT PRIMARY KEY, state TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
            claim_token TEXT, payload_masked TEXT, received_at INTEGER NOT NULL,
            next_at INTEGER, case_id TEXT REFERENCES case_files(case_id) ON DELETE SET NULL
        )""")
        db.execSQL("""CREATE TABLE inbox_items (
            case_id TEXT PRIMARY KEY REFERENCES case_files(case_id) ON DELETE CASCADE,
            severity TEXT NOT NULL, seen INTEGER NOT NULL DEFAULT 0,
            system_state TEXT NOT NULL DEFAULT 'pending'
        )""")
        db.execSQL("CREATE INDEX idx_evidence_case ON evidence(case_id)")
        db.execSQL("CREATE INDEX idx_sms_job_state ON sms_jobs(state, next_at)")
        db.execSQL("CREATE INDEX idx_case_updated ON case_files(updated_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Database migration required from $oldVersion to $newVersion")
    }

    fun pruneExpired(now: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val caseCutoff = now - 30L * 24 * 60 * 60 * 1000
            val jobCutoff = now - 24L * 60 * 60 * 1000
            db.delete("sms_jobs", "state!='done' AND received_at<?", arrayOf(jobCutoff.toString()))
            db.execSQL("DELETE FROM sms_jobs WHERE case_id IN (SELECT case_id FROM case_files WHERE updated_at<?)",
                arrayOf(caseCutoff))
            db.delete("case_files", "updated_at<?", arrayOf(caseCutoff.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
