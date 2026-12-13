package com.uth.smsguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZaloDashboardOriginTest {
    @Test
    fun dashboardNavigationStaysOnTheConfiguredHttpsOrigin() {
        val origin = checkNotNull(ZaloDashboardOrigin.fromConfig("https://bot.example.org", false))
        assertEquals("https://bot.example.org/#/bots", origin.botsUrl)
        assertTrue(origin.allows("https://bot.example.org:443/#/reset-password"))
        for (url in listOf(
            "https://bot.example.org.evil.example/",
            "https://user@bot.example.org/",
            "https://bot.example.org:444/",
            "http://bot.example.org/",
            "file:///data/local/",
        )) assertFalse(url, origin.allows(url))
    }

    @Test
    fun cleartextIsLimitedToTheDebugLoopbackDashboard() {
        val address = "http://127.0.0.1:3001"
        assertNotNull(ZaloDashboardOrigin.fromConfig(address, true))
        assertNull(ZaloDashboardOrigin.fromConfig(address, false))
        assertNull(ZaloDashboardOrigin.fromConfig("http://127.0.0.1:3000", true))
        assertNull(ZaloDashboardOrigin.fromConfig("https://bot.example.org:65536", false))
    }
}
