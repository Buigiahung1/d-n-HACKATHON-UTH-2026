package com.uth.smsguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrustedNumberTest {
    @Test fun acceptsOrdinaryContactFormatting() {
        assertEquals("+12025550100", trustedDialNumber("+1 (202) 555-0100"))
        assertEquals("02025550100", trustedDialNumber("0202 555 0100"))
    }

    @Test fun rejectsCommandsExtensionsUrisAndShortCodes() {
        listOf(null, "", "112", "*123#", "tel:2025550100", "2025550100,1",
            "2025550100;1", "+12+34567890", "0".repeat(16)).forEach {
            assertNull(trustedDialNumber(it))
        }
    }
}
