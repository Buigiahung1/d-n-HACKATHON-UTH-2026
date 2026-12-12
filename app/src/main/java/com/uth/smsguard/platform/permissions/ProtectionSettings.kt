package com.uth.smsguard.platform.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import com.uth.smsguard.platform.notification.NotificationHelper

class ProtectionSettings(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences("sms_protection", Context.MODE_PRIVATE)
    private val notifications = checkNotNull(app.getSystemService(NotificationManager::class.java))

    fun setAutoEnabled(enabled: Boolean) {
        val editor = preferences.edit().putBoolean(USER_DECISION_RECORDED, true)
        if (!enabled) editor.putBoolean(AUTO_ENABLED, false).putBoolean(ENABLE_PENDING, false)
        else if (hasPermission(Manifest.permission.RECEIVE_SMS)) editor.putBoolean(AUTO_ENABLED, true).putBoolean(ENABLE_PENDING, false)
        else editor.putBoolean(AUTO_ENABLED, false).putBoolean(ENABLE_PENDING, true)
        editor.apply()
    }

    fun completeEnableRequest(granted: Boolean) {
        val wasRequested = preferences.getBoolean(ENABLE_PENDING, false)
        preferences.edit().putBoolean(USER_DECISION_RECORDED, true)
            .putBoolean(AUTO_ENABLED, granted && wasRequested).putBoolean(ENABLE_PENDING, false).apply()
    }

    fun hasPendingEnableRequest(): Boolean = preferences.getBoolean(ENABLE_PENDING, false)

    fun canReceiveSms(): Boolean =
        isUserEnabled() && hasPermission(Manifest.permission.RECEIVE_SMS) && isSmsReceiverReady()

    fun smsHistorySyncEnabled(): Boolean = preferences.getBoolean(SMS_HISTORY_SYNC, false)

    fun setSmsHistorySyncEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(SMS_HISTORY_SYNC, enabled).apply()
    }

    fun appNoticeSyncEnabled(): Boolean = preferences.getBoolean(APP_NOTICE_SYNC, false)

    fun setAppNoticeSyncEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(APP_NOTICE_SYNC, enabled).apply()
    }

    fun read(): ProtectionState {
        val channel = notifications.getNotificationChannel(NotificationHelper.CHANNEL_ID)
        return ProtectionState(
            autoEnabled = isUserEnabled(),
            smsGranted = hasPermission(Manifest.permission.RECEIVE_SMS),
            notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                hasPermission(Manifest.permission.POST_NOTIFICATIONS),
            appNotificationsEnabled = notifications.areNotificationsEnabled(),
            alertChannelEnabled = channel != null &&
                channel.importance != NotificationManager.IMPORTANCE_NONE,
            smsReceiverReady = isSmsReceiverReady(),
        )
    }

    private fun isUserEnabled(): Boolean = preferences.getBoolean(USER_DECISION_RECORDED, false) &&
        preferences.getBoolean(AUTO_ENABLED, false)

    private fun isSmsReceiverReady(): Boolean = runCatching {
        val component = ComponentName(app, com.uth.smsguard.platform.sms.SmsReceiver::class.java)
        val info = app.packageManager.getReceiverInfo(component, 0)
        info.enabled && app.packageManager.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }.getOrDefault(false)

    private fun hasPermission(permission: String): Boolean =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val AUTO_ENABLED = "auto_enabled"
        const val USER_DECISION_RECORDED = "user_decision_recorded_v2"
        const val ENABLE_PENDING = "enable_pending"
        const val SMS_HISTORY_SYNC = "all_incoming_sms_history_sync"
        const val APP_NOTICE_SYNC = "app_notice_sync"
    }
}
