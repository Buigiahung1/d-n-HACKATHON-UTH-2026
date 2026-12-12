package com.uth.smsguard.platform.inbox

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.uth.smsguard.SmsGuardApplication

class OfficialNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(posted: StatusBarNotification) {
        val source = OfficialSources.forPackage(posted.packageName) ?: return
        val app = application as SmsGuardApplication
        if (!app.protectionSettings.appNoticeSyncEnabled()) return
        if (!installedFromPlay(posted.packageName)) return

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

    @Suppress("DEPRECATION")
    private fun installedFromPlay(packageName: String): Boolean = try {
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.getInstallSourceInfo(packageName).installingPackageName
        } else {
            packageManager.getInstallerPackageName(packageName)
        }
        installer == OfficialSources.PLAY_STORE
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
