package com.uth.smsguard.platform.inbox

import android.content.ContentValues
import android.content.ContentResolver
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.BaseColumns
import android.provider.Telephony
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.uth.smsguard.analysis.ModelSmsAnalyzer
import com.uth.smsguard.analysis.RiskLevel
import com.uth.smsguard.analysis.SmsInput
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal data class OfficialNotice(
    val id: String,
    val source: OfficialSource?,
    val senderLabel: String,
    val channel: NoticeChannel,
    val title: String,
    val text: String,
    val receivedAt: Long,
    val category: InboxCategory,
)

internal enum class InboxCategory { GOVERNMENT, SUSPICIOUS, OTHER }

internal data class SmsHistoryResult(val count: Int, val oldestReceivedAt: Long?)
internal data class InboxSyncState(
    val lastSuccessAt: Long?,
    val lastSuccessCount: Int,
    val lastError: String?,
)

internal class OfficialInboxStore(context: Context, databaseName: String = "official_inbox.db") {
    private val database = InboxDatabase(context.applicationContext, databaseName)
    private val smsAnalyzer = ModelSmsAnalyzer(context)
    private val revision = MutableStateFlow(0L)
    private val lock = Any()
    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                .apply { init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN).build()) }
                .generateKey()
    }

    fun observe(): Flow<List<OfficialNotice>> = revision.map { readNotices() }.flowOn(Dispatchers.IO)

    fun refresh() {
        revision.update { it + 1 }
    }

    fun record(
        source: OfficialSource,
        channel: NoticeChannel,
        identity: List<String>,
        title: String,
        text: String,
        receivedAt: Long,
        sourceTimestamp: Long = receivedAt,
    ) {
        val inserted = synchronized(lock) {
            val db = database.writableDatabase
            if (sourceTimestamp <= clearedAt(db)) return
            removeExpired(db)
            val id = eventId(listOf(channel.name, source.name) + identity)
            insert(db, source, channel, id, title, text, receivedAt,
                System.currentTimeMillis() + RETENTION_MILLIS, category = InboxCategory.GOVERNMENT)
        }
        if (inserted) refresh()
    }

    fun recordSms(source: OfficialSource, body: String, sentAt: Long, receivedAt: Long) {
        record(source, NoticeChannel.SMS, listOf("sent", sentAt.toString(), body), "", body, receivedAt,
            sourceTimestamp = sentAt.takeIf { it > 0 } ?: receivedAt)
    }

    fun importSmsHistory(resolver: ContentResolver): SmsHistoryResult {
        val result = synchronized(lock) {
            val db = database.writableDatabase
            val cutoff = clearedAt(db)
            val cursor = checkNotNull(resolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(BaseColumns._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
                "${Telephony.Sms.DATE} > ?",
                arrayOf(cutoff.toString()),
                null,
            )) { "SMS inbox query returned no cursor" }
            var count = 0
            var oldestReceivedAt: Long? = null
            val expiresAt = System.currentTimeMillis() + RETENTION_MILLIS
            db.beginTransaction()
            try {
                removeExpired(db)
                val storedNotices = mutableMapOf<String, Boolean>()
                db.query("notices", arrayOf("event_id", "category"), null, null, null, null, null).use { stored ->
                    while (stored.moveToNext()) storedNotices[stored.getString(0)] = !stored.isNull(1)
                }
                cursor.use {
                    while (cursor.moveToNext()) {
                        val receivedAt = cursor.getLong(3)
                        count++
                        oldestReceivedAt = oldestReceivedAt?.let { minOf(it, receivedAt) } ?: receivedAt
                        val sender = cursor.getString(1).orEmpty()
                        val source = OfficialSources.forSender(sender)
                        val id = if (source == null) {
                            "sms:inbox:${cursor.getLong(0)}:$receivedAt"
                        } else {
                            val sentAt = cursor.getLong(4)
                            val body = cursor.getString(2).orEmpty()
                            val identity = if (sentAt > 0) listOf("sent", sentAt.toString(), body)
                            else listOf("inbox", cursor.getString(0), receivedAt.toString(), body)
                            eventId(listOf(NoticeChannel.SMS.name, source.name) + identity)
                        }
                        if (storedNotices[id] == true) continue
                        val body = cursor.getString(2).orEmpty()
                        val category = classifySms(sender, body)
                        if (id in storedNotices) {
                            db.update("notices", ContentValues().apply { put("category", category.name) },
                                "event_id = ?", arrayOf(id))
                            storedNotices[id] = true
                        } else {
                            val senderLabel = if (source == null) OfficialSources.redact("", sender).second else ""
                            insert(db, source, NoticeChannel.SMS, id, "", body, receivedAt,
                                expiresAt, senderLabel, category)
                            storedNotices[id] = true
                        }
                    }
                }
                check(db.update("inbox_sync_state", ContentValues().apply {
                    put("last_success_at", System.currentTimeMillis())
                    put("last_success_count", count)
                    putNull("last_error")
                }, "id=1", null) == 1) { "Missing inbox sync state row" }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            SmsHistoryResult(count, oldestReceivedAt)
        }
        refresh() // Emits the persisted inbox and sync status after the transaction commits.
        return result
    }

    private fun classifySms(sender: String, body: String): InboxCategory = when {
        OfficialSources.forSms(sender, body) != null -> InboxCategory.GOVERNMENT
        sender.trim().equals("QUANGCAO", ignoreCase = true) ||
            body.trimStart().startsWith("[QC]", ignoreCase = true) -> InboxCategory.SUSPICIOUS
        smsAnalyzer.analyze(SmsInput(body, sender)).riskLevel == RiskLevel.SUSPICIOUS -> InboxCategory.SUSPICIOUS
        else -> InboxCategory.OTHER
    }

    private fun insert(
        db: SQLiteDatabase,
        source: OfficialSource?,
        channel: NoticeChannel,
        id: String,
        title: String,
        text: String,
        receivedAt: Long,
        expiresAt: Long,
        senderLabel: String = "",
        category: InboxCategory,
    ): Boolean {
        if (db.rawQuery("SELECT 1 FROM deleted_notices WHERE event_id=?", arrayOf(id)).use { it.moveToFirst() }) return false
        val (safeTitle, safeText) = OfficialSources.redact(title, text)
        val values = ContentValues().apply {
            put("event_id", id)
            put("source", source?.name.orEmpty())
            put("sender_label", senderLabel)
            put("channel", channel.name)
            put("title", safeTitle)
            put("body", safeText)
            put("received_at", receivedAt)
            put("expires_at", expiresAt)
            put("category", category.name)
        }
        return db.insertWithOnConflict("notices", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun deleteNotice(id: String) {
        synchronized(lock) {
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                db.insertOrThrow("deleted_notices", null, ContentValues().apply { put("event_id", id) })
                check(db.delete("notices", "event_id=?", arrayOf(id)) == 1) { "Notice no longer exists" }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        refresh()
    }

    fun clear() {
        synchronized(lock) {
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                db.delete("notices", null, null)
                check(db.update("inbox_sync_state", ContentValues().apply {
                    putNull("last_success_at")
                    put("last_success_count", 0)
                    putNull("last_error")
                    put("cleared_at", System.currentTimeMillis())
                }, "id=1", null) == 1) { "Missing inbox sync state row" }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        refresh()
    }

    fun syncState(): InboxSyncState = synchronized(lock) {
        database.readableDatabase.query(
            "inbox_sync_state", arrayOf("last_success_at", "last_success_count", "last_error"),
            "id=1", null, null, null, null,
        ).use { row ->
            if (!row.moveToFirst()) InboxSyncState(null, 0, null)
            else InboxSyncState(
                if (row.isNull(0)) null else row.getLong(0),
                row.getInt(1),
                if (row.isNull(2)) null else row.getString(2),
            )
        }
    }

    fun recordSyncFailure(message: String) = synchronized(lock) {
        database.writableDatabase.update("inbox_sync_state", ContentValues().apply {
            put("last_error", message)
        }, "id=1", null)
    }

    internal fun close() = database.close()

    private fun readNotices(): List<OfficialNotice> {
        val db = database.writableDatabase
        removeExpired(db)
        return db.query(
            "notices", arrayOf("event_id", "source", "channel", "title", "body", "received_at", "sender_label", "category"),
            null, null, null, null, "received_at DESC, rowid DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val channel = NoticeChannel.valueOf(cursor.getString(2))
                    add(
                        OfficialNotice(
                            id = cursor.getString(0),
                            source = cursor.getString(1).takeIf { it.isNotEmpty() }?.let { OfficialSource.valueOf(it) },
                            senderLabel = cursor.getString(6),
                            channel = channel,
                            title = cursor.getString(3),
                            text = cursor.getString(4),
                            receivedAt = cursor.getLong(5),
                            category = cursor.getString(7)?.let { InboxCategory.valueOf(it) }
                                ?: if (channel == NoticeChannel.APP) InboxCategory.GOVERNMENT else InboxCategory.OTHER,
                        ),
                    )
                }
            }
        }
    }

    private fun removeExpired(db: SQLiteDatabase) {
        db.delete("notices", "expires_at <= ?", arrayOf(System.currentTimeMillis().toString()))
    }

    private fun clearedAt(db: SQLiteDatabase): Long = db.rawQuery(
        "SELECT cleared_at FROM inbox_sync_state WHERE id=1", null,
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    private fun eventId(parts: List<String>): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        for (part in parts) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            mac.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            mac.update(bytes)
        }
        return Base64.encodeToString(mac.doFinal(), Base64.NO_WRAP)
    }

    private class InboxDatabase(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 5) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE notices (
                    event_id TEXT NOT NULL PRIMARY KEY,
                    source TEXT NOT NULL,
                    sender_label TEXT NOT NULL DEFAULT '',
                    channel TEXT NOT NULL,
                    title TEXT NOT NULL,
                    body TEXT NOT NULL,
                    received_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    category TEXT
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX notices_expiry ON notices(expires_at)")
            createSyncState(db)
            db.execSQL("CREATE TABLE deleted_notices (event_id TEXT NOT NULL PRIMARY KEY)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            check(newVersion == 5 && oldVersion in 1..4) { "Missing inbox migration from $oldVersion to $newVersion" }
            if (oldVersion <= 2 && !hasColumn(db, "sender_label")) {
                db.execSQL("ALTER TABLE notices ADD COLUMN sender_label TEXT NOT NULL DEFAULT ''")
            }
            if (oldVersion <= 2 && !hasColumn(db, "category")) db.execSQL("ALTER TABLE notices ADD COLUMN category TEXT")
            if (oldVersion == 1) {
                db.execSQL("UPDATE notices SET category='GOVERNMENT' WHERE source IN ('VNEID', 'VSSID')")
            }
            if (oldVersion < 4) createSyncState(db)
            db.execSQL("CREATE TABLE deleted_notices (event_id TEXT NOT NULL PRIMARY KEY)")
        }

        private fun createSyncState(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE inbox_sync_state (
                    id INTEGER NOT NULL PRIMARY KEY CHECK(id=1),
                    last_success_at INTEGER,
                    last_success_count INTEGER NOT NULL DEFAULT 0,
                    last_error TEXT,
                    cleared_at INTEGER NOT NULL DEFAULT 0
                )""".trimIndent(),
            )
            db.execSQL("INSERT INTO inbox_sync_state(id) VALUES(1)")
        }

        private fun hasColumn(db: SQLiteDatabase, column: String): Boolean =
            db.rawQuery("PRAGMA table_info(notices)", null).use { rows ->
                while (rows.moveToNext()) if (rows.getString(1) == column) return@use true
                false
            }
    }

    private companion object {
        const val KEY_ALIAS = "official_inbox_event_id_v1"
        const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
