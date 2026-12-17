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
    val inAppOnly: Boolean = false,
) {
    val canReceiveSms: Boolean get() = autoEnabled && smsGranted
    val canPostSmsAlert: Boolean get() = canReceiveSms && canNotify
    val canNotify: Boolean get() =
        !inAppOnly && notificationPermissionGranted && appNotificationsEnabled && alertChannelEnabled

    val mode: ProtectionMode get() = when {
        !autoEnabled -> ProtectionMode.OFF
        !smsGranted -> ProtectionMode.SMS_PERMISSION_REQUIRED
        !canNotify -> ProtectionMode.NOTIFICATIONS_LIMITED
        else -> ProtectionMode.ACTIVE
    }
}
