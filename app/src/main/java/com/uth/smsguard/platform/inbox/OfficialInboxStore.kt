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

internal class OfficialInboxStore(context: Context, databaseName: String = "official_inbox.db") {
    private val database = InboxDatabase(context.applicationContext, databaseName)
    private val smsAnalyzer = ModelSmsAnalyzer(context)
    private val revision = MutableStateFlow(0L)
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
    ) {
        val db = database.writableDatabase
        removeExpired(db)
        val id = eventId(listOf(channel.name, source.name) + identity)
        if (insert(db, source, channel, id, title, text, receivedAt, System.currentTimeMillis() + RETENTION_MILLIS,
                category = InboxCategory.GOVERNMENT)) {
            refresh()
        }
    }

    fun recordSms(source: OfficialSource, body: String, sentAt: Long, receivedAt: Long) {
        record(source, NoticeChannel.SMS, listOf("sent", sentAt.toString(), body), "", body, receivedAt)
    }

    fun importSmsHistory(resolver: ContentResolver): SmsHistoryResult {
        val expiresAt = System.currentTimeMillis() + RETENTION_MILLIS
        val cursor = checkNotNull(resolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(BaseColumns._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            null,
            null,
            null,
        ))
        var count = 0
        var oldestReceivedAt: Long? = null
        cursor.use {
            val db = database.writableDatabase
            removeExpired(db)
            val storedNotices = mutableMapOf<String, Boolean>()
            db.query("notices", arrayOf("event_id", "category"), null, null, null, null, null).use { stored ->
                while (stored.moveToNext()) storedNotices[stored.getString(0)] = !stored.isNull(1)
            }
            var changed = false
            try {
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
                        changed = db.update("notices", ContentValues().apply { put("category", category.name) },
                            "event_id = ?", arrayOf(id)) > 0 || changed
                        storedNotices[id] = true
                    } else {
                        val senderLabel = if (source == null) OfficialSources.redact("", sender).second else ""
                        val inserted = insert(db, source, NoticeChannel.SMS, id, "", body, receivedAt,
                            expiresAt, senderLabel, category)
                        changed = inserted || changed
                        if (inserted) storedNotices[id] = true
                    }
                }
            } finally {
                if (changed) refresh()
            }
        }
        return SmsHistoryResult(count, oldestReceivedAt)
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

    fun clear() {
        database.writableDatabase.delete("notices", null, null)
        refresh()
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

    private fun eventId(parts: List<String>): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        for (part in parts) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            mac.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            mac.update(bytes)
        }
        return Base64.encodeToString(mac.doFinal(), Base64.NO_WRAP)
    }

    private class InboxDatabase(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 3) {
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
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            check(newVersion == 3 && oldVersion in 1..2) { "Missing inbox migration from $oldVersion to $newVersion" }
            if (!hasColumn(db, "sender_label")) {
                db.execSQL("ALTER TABLE notices ADD COLUMN sender_label TEXT NOT NULL DEFAULT ''")
            }
            if (!hasColumn(db, "category")) db.execSQL("ALTER TABLE notices ADD COLUMN category TEXT")
            if (oldVersion == 1) {
                db.execSQL("UPDATE notices SET category='GOVERNMENT' WHERE source IN ('VNEID', 'VSSID')")
            }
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
