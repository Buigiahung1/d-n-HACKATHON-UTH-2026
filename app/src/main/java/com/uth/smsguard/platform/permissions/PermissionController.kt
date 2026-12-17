package com.uth.smsguard.platform.permissions

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.uth.smsguard.platform.notification.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Create from the activity's onCreate so permission results survive recreation. */
class PermissionController(
    private val activity: ComponentActivity,
    private val settings: ProtectionSettings,
) : DefaultLifecycleObserver {
    private val currentState = MutableStateFlow(settings.read())
    val state = currentState.asStateFlow()

    private val smsPermission = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh() }

    private val notificationPermission = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh() }

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onResume(owner: LifecycleOwner) = refresh()

    fun setAutoEnabled(enabled: Boolean) {
        settings.setAutoEnabled(enabled)
        refresh()
    }

    fun requestSmsPermission() {
        val latest = settings.read()
        if (latest.autoEnabled && !latest.smsGranted) {
            smsPermission.launch(Manifest.permission.RECEIVE_SMS)
        }
    }

    fun setInAppOnly(quiet: Boolean) {
        settings.setInAppOnly(quiet)
        refresh()
    }

    fun requestNotificationPermission() {
        setInAppOnly(false)
        val latest = settings.read()
        if (!latest.canReceiveSms) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !latest.notificationPermissionGranted
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!latest.canNotify) {
            openNotificationSettings()
        }
    }

    fun openAppSettings() {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", activity.packageName, null)),
        )
    }

    fun openNotificationSettings() {
        val latest = settings.read()
        val intent = if (latest.appNotificationsEnabled && !latest.alertChannelEnabled) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
        activity.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
    }

    fun refresh() {
        currentState.value = settings.read()
    }
}
