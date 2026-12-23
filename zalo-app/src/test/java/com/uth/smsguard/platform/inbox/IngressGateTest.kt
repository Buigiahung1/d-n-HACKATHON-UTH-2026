package com.uth.smsguard.platform.inbox

import org.junit.Assert.assertEquals
import org.junit.Test

class IngressGateTest {
    @Test fun syntheticNotificationPreconditions() {
        assertEquals(IngressGate.ACCEPT, ingressGate("com.zing.zalo", true, true, true))
        assertEquals(IngressGate.OTHER_APP, ingressGate("com.example.demo", true, true, true))
        assertEquals(IngressGate.OTHER_PROFILE, ingressGate("com.zing.zalo", false, true, true))
        assertEquals(IngressGate.PROTECTION_OFF, ingressGate("com.zing.zalo", true, false, true))
        assertEquals(IngressGate.ACCESS_MISSING, ingressGate("com.zing.zalo", true, true, false))
    }
}
