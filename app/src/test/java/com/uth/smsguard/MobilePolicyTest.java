package com.uth.smsguard;

import org.junit.Test;
import static org.junit.Assert.*;

public class MobilePolicyTest {
    @Test public void aliasesNeverGrantStaffRoles() {
        for (String bad : new String[]{"owner","judge","admin","viewer","ABC","ab","user@example.org","x".repeat(41)})
            assertFalse(MobilePolicy.validAlias(bad));
        assertTrue(MobilePolicy.validAlias("uth-team_1"));
    }
    @Test public void caseActionsFailClosed() {
        assertEquals("demo/history", MobilePolicy.caseRoute("judge","history"));
        assertEquals("demo/resolve", MobilePolicy.caseRoute("judge","resolve"));
        assertEquals("resolve", MobilePolicy.caseRoute("owner","resolve"));
        assertThrows(IllegalArgumentException.class, () -> MobilePolicy.caseRoute("user","resolve"));
        assertThrows(IllegalArgumentException.class, () -> MobilePolicy.caseRoute("judge","evidence"));
    }
    @Test public void acceptsOnlyKnownMultiSegmentRoutes() {
        assertTrue(MobilePolicy.validRoute("accounts/create"));
        assertTrue(MobilePolicy.validRoute("accounts/status"));
        assertTrue(MobilePolicy.validRoute("demo/history"));
        for (String bad : new String[]{"../login","demo/evidence","/resolve","https://example.invalid","accounts/delete"})
            assertFalse(MobilePolicy.validRoute(bad));
    }
}
