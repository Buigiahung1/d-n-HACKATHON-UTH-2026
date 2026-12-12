package com.uth.smsguard.platform.inbox

import android.content.ContentValues
import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Upgrades an isolated v1 inbox without touching the user's inbox. */
internal fun verifyInboxMigration(context: Context): Boolean {
    val name = "official_inbox_checks_${UUID.randomUUID()}.db"
    var store: OfficialInboxStore? = null
    try {
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { legacy ->
            legacy.execSQL("""CREATE TABLE notices (
                event_id TEXT NOT NULL PRIMARY KEY, source TEXT NOT NULL,
                channel TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL,
                received_at INTEGER NOT NULL, expires_at INTEGER NOT NULL
            )""")
            legacy.insertOrThrow("notices", null, ContentValues().apply {
                put("event_id", "legacy-id")
                put("source", "VNEID")
                put("channel", "SMS")
                put("title", "")
                put("body", "Thong bao mau")
                put("received_at", System.currentTimeMillis())
                put("expires_at", System.currentTimeMillis() + 60_000)
            })
            legacy.version = 1
        }
        val opened = OfficialInboxStore(context, name)
        store = opened
        val notices = runBlocking { opened.observe().first() }
        check(notices.single().category == InboxCategory.GOVERNMENT) {
            "Legacy official SMS lost its category"
        }
        return true
    } finally {
        store?.close()
        context.deleteDatabase(name)
    }
}
