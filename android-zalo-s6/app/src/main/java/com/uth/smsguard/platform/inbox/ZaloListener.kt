package com.uth.smsguard.platform.inbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.uth.smsguard.MainActivity
import com.uth.smsguard.R
import com.uth.smsguard.kim.LinkInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object ZaloMonitor {
    const val CHANNEL = "zalo_high_risk"
    const val QUIET_CHANNEL = "zalo_high_risk_silent"
    private const val ALERT = 21
    private const val TEST = 22
    private const val ENABLED_SINCE = "enabled_since"
    private val window = ZaloContextWindow()
    private val seen = ZaloNoticeWindow()
    private val history = MutableStateFlow(emptyList<ZaloNotice>())
    val alerts = history.asStateFlow()
    val connected = MutableStateFlow(false)
    val hidden = MutableStateFlow(false)
    private val live = MutableStateFlow(SessionStats())
    val stats = live.asStateFlow()

    fun count(event: Observation, ms: Long? = null) {
        live.value = live.value.add(event, ms)
    }
    fun clearStats() { live.value = SessionStats() }

    // Channel absence is normal before the first attempted notification.
    fun canPost(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = if (quiet(context)) QUIET_CHANNEL else CHANNEL
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun prefs(context: Context) = context.getSharedPreferences("zalo", Context.MODE_PRIVATE)
    private fun since(context: Context) = prefs(context).getLong(ENABLED_SINCE, 0L)
    fun enabled(context: Context) = since(context) > 0L
    fun hasAccess(context: Context) =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    fun fresh(context: Context, timestamp: Long) =
        ZaloContextPolicy.isFresh(since(context), timestamp, System.currentTimeMillis())

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putLong(ENABLED_SINCE, if (enabled) System.currentTimeMillis() else 0L).apply()
        if (!enabled) clear(context)
    }

    fun clearSignals() {
        Research.stop()
        window.clear()
        seen.clear()
        hidden.value = false
        clearStats()
    }

    fun clear(context: Context) {
        clearSignals()
        history.value = emptyList()
        context.getSystemService(NotificationManager::class.java).apply {
            cancel(ALERT)
            cancel(TEST)
        }
    }

    fun analyze(context: Context, key: String, body: String, thread: String?, receivedAt: Long) {
        val now = SystemClock.elapsedRealtime()
        if (!seen.accept(key, body, now)) return count(Observation.DUPLICATE)
        val direct = ZaloContextPolicy.classify(body, LinkInspector.rawRisk(body))
        val decision = window.resolve(thread, body, now, direct)
        count(if (thread == null) Observation.SINGLE else Observation.ROUTABLE)
        if (decision == ZaloNotice.REVIEW) count(Observation.REVIEW)
        if (decision.urgent) {
            count(Observation.HIGH)
            if (post(context, decision, test = false)) {
                history.value = (listOf(decision) + history.value).take(30)
                count(Observation.POSTED, SystemClock.elapsedRealtime() - receivedAt)
            } else count(Observation.BLOCKED)
        }
        Research.observe(thread,body,SystemClock.elapsedRealtime(),decision.urgent)
    }

    fun post(context: Context, notice: ZaloNotice, test: Boolean): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channels = listOf(
            NotificationChannel(CHANNEL, "Cảnh báo Zalo", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(QUIET_CHANNEL, "Cảnh báo Zalo yên lặng", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        manager.createNotificationChannels(channels)
        val channel = if (quiet(context)) QUIET_CHANNEL else CHANNEL
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, ALERT, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_sms_alert)
            .setContentTitle(if (test) "Cảnh báo thử · Không phải tin thật" else "Cảnh báo Zalo")
            .setContentText(notice.advice)
            .setStyle(Notification.BigTextStyle().bigText(notice.advice))
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        return try {
            manager.notify(if (test) TEST else ALERT, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun dismissLatest() { history.value = history.value.drop(1) }

    fun quiet(context: Context) = prefs(context).getBoolean("quiet", false)
    fun setQuiet(context: Context, quiet: Boolean) {
        prefs(context).edit().putBoolean("quiet", quiet).apply()
    }
}

class ZaloListener : NotificationListenerService() {
    override fun onListenerConnected() { ZaloMonitor.connected.value = true }

    override fun onListenerDisconnected() {
        ZaloMonitor.connected.value = false
        ZaloMonitor.clearSignals()
    }

    override fun onNotificationPosted(posted: StatusBarNotification) {
        val receivedAt = SystemClock.elapsedRealtime()
        if (posted.packageName != "com.zing.zalo" || posted.user != Process.myUserHandle() ||
            !ZaloMonitor.hasAccess(this) || !ZaloMonitor.enabled(this)) return
        ZaloMonitor.count(Observation.RECEIVED)
        if (!ZaloMonitor.fresh(this, posted.postTime)) return ZaloMonitor.count(Observation.SKIPPED)
        val notice = posted.notification
        if (notice.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0 ||
            notice.category in ignoredCategories) return ZaloMonitor.count(Observation.SKIPPED)
        try {
            val extras = notice.extras ?: return markHidden()
            val styled = extras.containsKey(Notification.EXTRA_MESSAGES)
            val style = if (styled) NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notice) else null
            val newest = style?.messages?.lastOrNull()
            if (styled && newest == null) return markHidden()
            val sender = newest?.person
            val localUser = style?.user
            if (newest != null && (sender == null ||
                    isOwnSender(sender.key, localUser?.key, sender.uri, localUser?.uri))) {
                return ZaloMonitor.count(Observation.SKIPPED)
            }
            val timestamp = newest?.timestamp ?: notice.`when`
            if (timestamp > 0 && !ZaloMonitor.fresh(this, timestamp)) return ZaloMonitor.count(Observation.SKIPPED)
            val preview = if (newest != null) usablePreview(newest.text, null)
                else usablePreview(extras.getCharSequence(Notification.EXTRA_BIG_TEXT), extras.getCharSequence(Notification.EXTRA_TEXT))
            if (preview == null) return markHidden()

            // Stable sender and shortcut keys are routing metadata only, never model features.
            val shortcut = notice.shortcutId?.takeIf { it.isNotBlank() }
            val senderKey = sender?.key?.takeIf { it.isNotBlank() }
            val thread = if (shortcut != null && senderKey != null) "${shortcut.length}:$shortcut$senderKey" else null
            val delivery = "${posted.key}:${newest?.timestamp ?: 0L}:${thread.orEmpty()}"
            ZaloMonitor.count(Observation.EXTRACTED)
            ZaloMonitor.analyze(this, delivery, preview, thread, receivedAt)
        } catch (_: RuntimeException) {
            ZaloMonitor.count(Observation.ERROR)
        }
    }

    private fun markHidden() {
        ZaloMonitor.count(Observation.HIDDEN)
        ZaloMonitor.hidden.value = true
    }

    private companion object {
        val ignoredCategories = setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_SERVICE, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_ALARM)
    }
}
