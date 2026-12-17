package com.uth.smsguard.platform.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.uth.smsguard.MainActivity
import com.uth.smsguard.R
import com.uth.smsguard.platform.permissions.ProtectionSettings

class NotificationHelper(
    context: Context,
    private val settings: ProtectionSettings,
) {
    private val app = context.applicationContext
    private val manager = checkNotNull(app.getSystemService(NotificationManager::class.java))

    internal fun alertsSince() = settings.alertsSince()

    internal fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                app.getString(R.string.sms_alert_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
    }

    /** The coordinator calls this after committing the Inbox item for a high-risk SMS. */
    fun postCommittedHighRiskSms(caseId: String): Boolean {
        require(caseId.isNotBlank())
        if (!settings.read().canPostSmsAlert) return false

        val openCase = PendingIntent.getActivity(
            app,
            0,
            NotificationCaseRoute.intent(app, caseId),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sms_alert)
            .setContentTitle(app.getString(R.string.sms_alert_title))
            .setContentText(app.getString(R.string.sms_alert_body))
            .setContentIntent(openCase)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()
        return try {
            manager.notify(caseId, ALERT_ID, notification)
            true
        } catch (_: SecurityException) {
            // Android permissions can change between the check and the post.
            false
        }
    }

    fun testDelivery(): Boolean {
        if (!settings.read().canPostSmsAlert) return false
        val test = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sms_alert)
            .setContentTitle("Thử cảnh báo SMS · Không phải tin thật")
            .setContentText("Kênh cảnh báo SMS hiển thị được trên máy này.")
            .setTimeoutAfter(15000L)
            .setAutoCancel(true)
            .build()
        return try { manager.notify(23, test); true } catch (_: SecurityException) { false }
    }

    fun cancel(caseId: String) {
        manager.cancel(caseId, ALERT_ID)
    }

    fun cancelAllSmsAlerts() {
        for (alert in manager.activeNotifications) {
            if (alert.id == ALERT_ID && alert.notification.channelId == CHANNEL_ID) {
                manager.cancel(alert.tag, ALERT_ID)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "sms_high_risk"
        private const val ALERT_ID = 1
    }
}

internal object NotificationCaseRoute {
    private const val OPEN_CASE = "com.uth.smsguard.action.OPEN_SMS_CASE"
    private const val SCHEME = "smsguard"
    private const val CASE_PATH = "case"

    fun intent(context: Context, caseId: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(OPEN_CASE)
            .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(
                Uri.Builder().scheme(SCHEME).authority(context.packageName)
                    .appendPath(CASE_PATH).appendPath(caseId).build(),
            )

    fun read(intent: Intent?, packageName: String): String? {
        if (intent == null || intent.action != OPEN_CASE) return null
        val data = intent.data ?: return null
        if (data.scheme != SCHEME || data.authority != packageName) return null
        val path = data.pathSegments
        if (path.size != 2 || path[0] != CASE_PATH) return null
        return path[1].takeIf { it.isNotBlank() }
    }
}
