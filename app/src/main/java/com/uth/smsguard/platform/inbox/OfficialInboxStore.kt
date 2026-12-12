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
    val source: OfficialSource,
    val channel: NoticeChannel,
    val title: String,
    val text: String,
    val receivedAt: Long,
)

internal class OfficialInboxStore(context: Context) {
    private val database = InboxDatabase(context.applicationContext)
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
        if (insert(db, source, channel, identity, title, text, receivedAt, System.currentTimeMillis() + RETENTION_MILLIS)) {
            refresh()
        }
    }

    fun recordSms(source: OfficialSource, body: String, sentAt: Long, receivedAt: Long) {
        record(source, NoticeChannel.SMS, listOf("sent", sentAt.toString(), body), "", body, receivedAt)
    }

    fun importSmsHistory(resolver: ContentResolver): Int {
        val cutoff = System.currentTimeMillis() - RETENTION_MILLIS
        val senders = OfficialSource.entries.map { it.smsSender }
        val placeholders = senders.joinToString(", ") { "?" }
        val cursor = checkNotNull(resolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(BaseColumns._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            "UPPER(TRIM(${Telephony.Sms.ADDRESS})) IN ($placeholders) AND ${Telephony.Sms.DATE} > ?",
            (senders + cutoff.toString()).toTypedArray(),
            null,
        ))
        var matched = 0
        cursor.use {
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                removeExpired(db)
                while (cursor.moveToNext()) {
                    val body = cursor.getString(2) ?: continue
                    val source = OfficialSources.forSms(cursor.getString(1), body) ?: continue
                    val receivedAt = cursor.getLong(3)
                    val sentAt = cursor.getLong(4)
                    val identity = if (sentAt > 0) {
                        listOf("sent", sentAt.toString(), body)
                    } else {
                        listOf("inbox", cursor.getString(0), receivedAt.toString(), body)
                    }
                    matched++
                    insert(db, source, NoticeChannel.SMS, identity, "", body, receivedAt, receivedAt + RETENTION_MILLIS)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        refresh()
        return matched
    }

    private fun insert(
        db: SQLiteDatabase,
        source: OfficialSource,
        channel: NoticeChannel,
        identity: List<String>,
        title: String,
        text: String,
        receivedAt: Long,
        expiresAt: Long,
    ): Boolean {
        val (safeTitle, safeText) = OfficialSources.redact(title, text)
        val eventId = eventId(listOf(channel.name, source.name) + identity)
        val values = ContentValues().apply {
            put("event_id", eventId)
            put("source", source.name)
            put("channel", channel.name)
            put("title", safeTitle)
            put("body", safeText)
            put("received_at", receivedAt)
            put("expires_at", expiresAt)
        }
        return db.insertWithOnConflict("notices", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun clear() {
        database.writableDatabase.delete("notices", null, null)
        refresh()
    }

    private fun readNotices(): List<OfficialNotice> {
        val db = database.writableDatabase
        removeExpired(db)
        return db.query(
            "notices", arrayOf("event_id", "source", "channel", "title", "body", "received_at"),
            null, null, null, null, "received_at DESC, rowid DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        OfficialNotice(
                            id = cursor.getString(0),
                            source = OfficialSource.valueOf(cursor.getString(1)),
                            channel = NoticeChannel.valueOf(cursor.getString(2)),
                            title = cursor.getString(3),
                            text = cursor.getString(4),
                            receivedAt = cursor.getLong(5),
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

    private class InboxDatabase(context: Context) : SQLiteOpenHelper(context, "official_inbox.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE notices (
                    event_id TEXT NOT NULL PRIMARY KEY,
                    source TEXT NOT NULL,
                    channel TEXT NOT NULL,
                    title TEXT NOT NULL,
                    body TEXT NOT NULL,
                    received_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX notices_expiry ON notices(expires_at)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("Missing inbox migration from $oldVersion to $newVersion")
        }
    }

    private companion object {
        const val KEY_ALIAS = "official_inbox_event_id_v1"
        const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}

