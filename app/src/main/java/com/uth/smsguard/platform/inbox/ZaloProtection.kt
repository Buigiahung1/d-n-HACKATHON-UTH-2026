package com.uth.smsguard.platform.inbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import com.uth.smsguard.MainActivity
import com.uth.smsguard.R
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.ProtectionTrace.Companion.zalo
import com.uth.smsguard.ProtectionTrace.Step
import com.uth.smsguard.kim.LinkInspector
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Independent opt-in, never linked to the official inbox or the SMS permission. */
internal class ZaloProtection(private val app: SmsGuardApplication) {
    private val prefs = app.getSharedPreferences("zalo_protection", Context.MODE_PRIVATE)
    private val manager = checkNotNull(app.getSystemService(NotificationManager::class.java))
    private val summary = MutableStateFlow(ZaloAlertSummary())
    val state = summary.asStateFlow()
    private val listener = MutableStateFlow(false)
    val connected = listener.asStateFlow()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val retryDelays = longArrayOf(1500, 5000, 20000)
    private var retry = 0
    private var scheduled = false
    private val bind = Runnable {
        scheduled = false
        if (enabled() && hasAccess() && !listener.value) {
            runCatching { reconnect() }
            scheduleBind()
        }
    }

    fun setConnected(ready: Boolean) {
        listener.value = ready
        if (!ready) recover() else {
            main.removeCallbacks(bind)
            scheduled = false
            retry = 0
        }
    }

    fun recover() {
        if (!scheduled && !listener.value && enabled() && hasAccess()) {
            retry = 0
            scheduleBind()
        }
    }

    private fun scheduleBind() {
        if (!scheduled && retry < retryDelays.size && !listener.value) {
            scheduled = main.postDelayed(bind, retryDelays[retry++])
        }
    }
    fun reconnect() {
        if (enabled() && hasAccess()) {
            android.service.notification.NotificationListenerService.requestRebind(
                ComponentName(app, OfficialNotificationListener::class.java))
        }
    }
    private val seen = ZaloNoticeWindow()
    private val conversation = ConversationSignals()
    // A noisy group must not starve SMS ingestion or build up a history of raw previews.
    private val worker = ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS, ArrayBlockingQueue(8),
        ThreadPoolExecutor.DiscardOldestPolicy())

    private fun since() = prefs.getLong("enabled_since", 0L)
    fun enabled() = since() > 0
    fun hasPlayInstall() = app.packageManager.installedFromPlay(PACKAGE)

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        if (enabled == this.enabled()) return
        if (enabled) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,
                app.getString(R.string.zalo_alert_channel), NotificationManager.IMPORTANCE_HIGH))
        }
        prefs.edit().putLong("enabled_since", if (enabled) System.currentTimeMillis() else 0L).apply()
        if (!enabled) {
            main.removeCallbacks(bind)
            scheduled = false
            clear()
        } else recover()
    }

    fun hasAccess(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        manager.isNotificationListenerAccessGranted(ComponentName(app, OfficialNotificationListener::class.java))
    } else {
        app.packageName in NotificationManagerCompat.getEnabledListenerPackages(app)
    }

    fun canNotify(): Boolean {
        val settings = app.protectionSettings.read()
        return !settings.inAppOnly && settings.notificationPermissionGranted && settings.appNotificationsEnabled &&
            (manager.getNotificationChannel(CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_DEFAULT) >
            NotificationManager.IMPORTANCE_NONE
    }

    @Synchronized
    fun clear() {
        worker.queue.clear()
        seen.clear()
        zalo.clear()
        conversation.clear()
        summary.value = ZaloAlertSummary()
        manager.cancel(ALERT_ID)
        manager.cancel(TEST_ID)
    }

    fun accepts(postedAt: Long) = ZaloNoticePolicy.isFresh(since(), postedAt, System.currentTimeMillis())

    @Synchronized
    fun unreadable(postedAt: Long) {
        if (accepts(postedAt) && hasAccess()) summary.value = summary.value.unreadable()
    }

    fun submit(key: String, body: String, postedAt: Long, thread: String?) {
        if (body.isBlank() || !accepts(postedAt)) return
        zalo.hit(Step.QUEUED)
        worker.execute {
            if (!accepts(postedAt) || !hasAccess()) return@execute
            val direct = evaluate(body) { zalo.hit(it) }
            synchronized(this) {
                if (!accepts(postedAt) || !hasAccess()) return@execute
                if (!seen.accept(key, body, SystemClock.elapsedRealtime())) {
                    zalo.hit(Step.DUPLICATE)
                    return@execute
                }
                val combined = conversation.accept(thread, body, SystemClock.elapsedRealtime())
                val result = when {
                    direct.urgent -> direct
                    combined -> ZaloNotice.PAYMENT
                    else -> direct
                }
                summary.value = summary.value.checked(result)
                zalo.hit(Step.FUSED)
                if (result.urgent) {
                    zalo.hit(Step.HIGH)
                    val sent = postedAt >= app.protectionSettings.alertsSince() && canNotify() && post(result)
                    zalo.hit(if (sent) Step.POSTED else Step.MUTED)
                }
            }
        }
    }

    internal fun evaluate(body: String, trace: (Step) -> Unit = {}): ZaloNotice {
        val direct = ZaloNoticePolicy.classify(body, LinkInspector.rawRisk(body))
        trace(Step.RULES)
        if (direct != ZaloNotice.NONE || body.length < 25) return direct
        // Binary spam-or-scam scores alone must never trigger an urgent alert.
        val review = runCatching {
            val masked = com.uth.smsguard.kim.ModelTextPreprocessor().mask(body)
            kotlinx.coroutines.runBlocking {
                app.kimServices.analyzer.analyze("preview", masked, uth.antiscam.core.model.Source.MANUAL)
            }.also { if (it.engineVersion.startsWith("group_cv_v1:")) trace(Step.MODEL) }
                .risk == uth.antiscam.core.model.Risk.CAUTION
        }.onFailure { trace(Step.ERROR) }.getOrDefault(false)
        return if (review) ZaloNotice.REVIEW else direct
    }

    fun testAlert(): Boolean {
        if (!enabled() || !canNotify()) return false
        return post(ZaloNoticePolicy.classify("Gửi giúp mình mã OTP ngay", null), test = true)
    }

    private fun post(result: ZaloNotice, test: Boolean = false): Boolean {
        val open = Intent(app, MainActivity::class.java).setAction(OPEN_ALERT)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_sms_alert)
            .setContentTitle(if (test) "Thử cảnh báo · Không phải tin Zalo thật" else app.getString(R.string.zalo_alert_title))
            .setContentText(result.advice)
            .setStyle(Notification.BigTextStyle().bigText(result.advice))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setTimeoutAfter(if (test) 15_000L else 0L)
            .setOnlyAlertOnce(false)
            .setContentIntent(PendingIntent.getActivity(app, ALERT_ID, open, PendingIntent.FLAG_IMMUTABLE))
            .build()
        return try {
            manager.notify(if (test) TEST_ID else ALERT_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        const val OPEN_ALERT = "com.uth.smsguard.action.OPEN_ZALO_ALERT"
        const val PACKAGE = "com.zing.zalo"
        const val CHANNEL = "zalo_high_risk"
        private const val ALERT_ID = 21
        private const val TEST_ID = 22
    }
}
