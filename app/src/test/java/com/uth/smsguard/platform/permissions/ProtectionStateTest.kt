package com.uth.smsguard.platform.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionStateTest {
    private val active = ProtectionState(true, true, true, true, true)

    @Test
    fun firstInstallDefaultsToOffEvenWhenSmsPermissionExists() {
        val state = ProtectionState(false, true, true, true, true)

        assertEquals(ProtectionMode.OFF, state.mode)
        assertFalse(state.canReceiveSms)
    }

    @Test
    fun disabledSmsReceiverPreventsActiveProtection() {
        val state = active.copy(smsReceiverReady = false)

        assertEquals(ProtectionMode.SMS_PERMISSION_REQUIRED, state.mode)
        assertFalse(state.canReceiveSms)
        assertFalse(state.canPostSmsAlert)
    }

    @Test
    fun optingOutStopsSmsAndNotificationsEvenWithPermissions() {
        val state = active.copy(autoEnabled = false)

        assertEquals(ProtectionMode.OFF, state.mode)
        assertFalse(state.canReceiveSms)
        assertFalse(state.canPostSmsAlert)
    }

    @Test
    fun revokedSmsPermissionBlocksAutomaticProtection() {
        val state = active.copy(smsGranted = false)

        assertEquals(ProtectionMode.SMS_PERMISSION_REQUIRED, state.mode)
        assertFalse(state.canReceiveSms)
        assertFalse(state.canPostSmsAlert)
    }

    @Test
    fun eachNotificationRestrictionLeavesSmsIntakeEnabled() {
        val restricted = listOf(
            active.copy(notificationPermissionGranted = false),
            active.copy(appNotificationsEnabled = false),
            active.copy(alertChannelEnabled = false),
        )

        for (state in restricted) {
            assertEquals(ProtectionMode.NOTIFICATIONS_LIMITED, state.mode)
            assertTrue(state.canReceiveSms)
            assertFalse(state.canPostSmsAlert)
        }
        assertEquals(ProtectionMode.ACTIVE, active.mode)
        assertTrue(active.canPostSmsAlert)
    }
}
