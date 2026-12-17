package com.uth.smsguard.platform.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.uth.smsguard.platform.notification.NotificationHelper

class ProtectionSettings(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences("sms_protection", Context.MODE_PRIVATE)
    private val notifications = checkNotNull(app.getSystemService(NotificationManager::class.java))

    fun setAutoEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(AUTO_ENABLED, enabled).apply()
    }

    fun canReceiveSms(): Boolean =
        preferences.getBoolean(AUTO_ENABLED, false) && hasPermission(Manifest.permission.RECEIVE_SMS)

    fun smsHistorySyncEnabled(): Boolean = preferences.getBoolean(SMS_HISTORY_SYNC, false)

    fun setSmsHistorySyncEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(SMS_HISTORY_SYNC, enabled).apply()
    }

    fun appNoticeSyncEnabled(): Boolean = preferences.getBoolean(APP_NOTICE_SYNC, false)

    fun setAppNoticeSyncEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(APP_NOTICE_SYNC, enabled).apply()
    }

    fun setInAppOnly(quiet: Boolean) {
        if (preferences.getBoolean(IN_APP_ONLY, false) == quiet) return
        val edit = preferences.edit().putBoolean(IN_APP_ONLY, quiet)
        // Do not send a burst of old alerts after the user turns notifications back on.
        if (!quiet) edit.putLong(ALERTS_SINCE, System.currentTimeMillis())
        edit.apply()
    }

    fun alertsSince(): Long = preferences.getLong(ALERTS_SINCE, 0L)

    fun read(): ProtectionState {
        val channel = notifications.getNotificationChannel(NotificationHelper.CHANNEL_ID)
        return ProtectionState(
            autoEnabled = preferences.getBoolean(AUTO_ENABLED, false),
            inAppOnly = preferences.getBoolean(IN_APP_ONLY, false),
            smsGranted = hasPermission(Manifest.permission.RECEIVE_SMS),
            notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                hasPermission(Manifest.permission.POST_NOTIFICATIONS),
            appNotificationsEnabled = notifications.areNotificationsEnabled(),
            alertChannelEnabled = channel != null &&
                channel.importance != NotificationManager.IMPORTANCE_NONE,
        )
    }

    private fun hasPermission(permission: String): Boolean =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val IN_APP_ONLY = "alerts_in_app_only"
        const val ALERTS_SINCE = "alerts_since"
        const val AUTO_ENABLED = "auto_enabled"
        const val SMS_HISTORY_SYNC = "all_incoming_sms_history_sync"
        const val APP_NOTICE_SYNC = "app_notice_sync"
    }
}
