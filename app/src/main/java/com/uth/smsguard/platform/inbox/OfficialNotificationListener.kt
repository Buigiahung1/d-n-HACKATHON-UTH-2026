package com.uth.smsguard.platform.inbox

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.ProtectionTrace.Companion.zalo
import com.uth.smsguard.ProtectionTrace.Step

class OfficialNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        (application as SmsGuardApplication).zaloProtection.setConnected(true)
    }

    override fun onListenerDisconnected() {
        (application as SmsGuardApplication).zaloProtection.setConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(posted: StatusBarNotification) {
        val app = application as SmsGuardApplication
        if (posted.packageName == ZaloProtection.PACKAGE) {
            handleZalo(posted, app.zaloProtection)
            return
        }
        val source = OfficialSources.forPackage(posted.packageName) ?: return
        if (!app.protectionSettings.appNoticeSyncEnabled()) return
        if (!packageManager.installedFromPlay(posted.packageName)) return

        val notification = posted.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        app.smsExecutor.execute {
            if (!app.protectionSettings.appNoticeSyncEnabled()) return@execute
            try {
                val timestamp = notification.`when`.takeIf { it > 0 } ?: posted.postTime
                app.officialInbox.record(
                    source = source,
                    channel = NoticeChannel.APP,
                    identity = listOf(posted.key, timestamp.toString(), title, text),
                    title = title,
                    text = text,
                    receivedAt = posted.postTime,
                )
            } catch (_: Exception) {
                Log.w("OfficialInbox", "app_notice_write_failed")
            }
        }
    }

    private fun handleZalo(posted: StatusBarNotification, protection: ZaloProtection) {
        if (posted.user != Process.myUserHandle() || !protection.enabled()) return
        zalo.hit(Step.RECEIVED)
        if (!protection.accepts(posted.postTime)) return zalo.hit(Step.SKIP)
        val notification = posted.notification
        if (notification.category in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_TRANSPORT,
                Notification.CATEGORY_SERVICE, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_ALARM)) return
        if (!packageManager.installedFromPlay(posted.packageName)) return zalo.hit(Step.SKIP)
        // Never read the title (contact name), grouped history or outgoing direct replies.
        try {
            var hidden = false
            val body = incomingPreview(notification, protection::accepts) {
                hidden = true
                protection.unreadable(posted.postTime)
            } ?: return zalo.hit(if (hidden) Step.HIDDEN else Step.SKIP)
            zalo.hit(Step.EXTRACTED)
            // Android may reuse notification keys for different chats. Only a conversation
            // shortcut may carry signals across messages; never infer identity from a title.
            protection.submit(posted.key, body, posted.postTime, notification.shortcutId)
        } catch (_: RuntimeException) {
            // Ignore malformed or hidden previews without logging private notification data.
            zalo.hit(Step.ERROR)
            protection.unreadable(posted.postTime)
        }
    }

}

internal fun incomingPreview(notification: Notification, fresh: (Long) -> Boolean,
                             hidden: () -> Unit = {}): String? {
    if (notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return null
    val extras = notification.extras
    if (extras == null) {
        hidden()
        return null
    }
    val last = if (extras.containsKey(Notification.EXTRA_MESSAGES))
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)?.messages?.lastOrNull()
        else null
    if (last != null && last.person == null) return null
    val timestamp = last?.timestamp ?: notification.`when`
    if (timestamp > 0 && !fresh(timestamp)) return null
    val body = if (last != null) usablePreview(last.text, null)
        else usablePreview(extras.getCharSequence(Notification.EXTRA_BIG_TEXT), extras.getCharSequence(Notification.EXTRA_TEXT))
    if (body == null) hidden()
    return body
}

@Suppress("DEPRECATION")
internal fun PackageManager.installedFromPlay(packageName: String): Boolean = try {
    val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getInstallSourceInfo(packageName).installingPackageName
    } else {
        getInstallerPackageName(packageName)
    }
    installer == OfficialSources.PLAY_STORE
} catch (_: PackageManager.NameNotFoundException) {
    false
} catch (_: IllegalArgumentException) {
    false
} catch (_: SecurityException) {
    false
}
