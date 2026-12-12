package com.uth.smsguard.platform.permissions

enum class ProtectionMode {
    OFF,
    SMS_PERMISSION_REQUIRED,
    NOTIFICATIONS_LIMITED,
    ACTIVE,
}

data class ProtectionState(
    val autoEnabled: Boolean,
    val smsGranted: Boolean,
    val notificationPermissionGranted: Boolean,
    val appNotificationsEnabled: Boolean,
    val alertChannelEnabled: Boolean,
    val smsReceiverReady: Boolean = true,
) {
    val canReceiveSms: Boolean get() = autoEnabled && smsGranted && smsReceiverReady
    val canPostSmsAlert: Boolean get() = canReceiveSms && canNotify
    val canNotify: Boolean get() =
        notificationPermissionGranted && appNotificationsEnabled && alertChannelEnabled

    val mode: ProtectionMode get() = when {
        !autoEnabled -> ProtectionMode.OFF
        !smsGranted || !smsReceiverReady -> ProtectionMode.SMS_PERMISSION_REQUIRED
        !canNotify -> ProtectionMode.NOTIFICATIONS_LIMITED
        else -> ProtectionMode.ACTIVE
    }
}
