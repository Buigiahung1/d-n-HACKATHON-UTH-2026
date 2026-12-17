package com.uth.smsguard

import org.junit.Assert.*
import org.junit.Test

class UserGuidanceTest {
    @Test fun reviewOnlyAllowsFixedCategoriesAndNoIdentifiers() {
        assertEquals(listOf("link_shortener", "money", "otp"),
            reviewCodes(listOf("money_request", "link_shortener", "otp", "money", "name", "https://example.invalid")))
        assertTrue(reviewCodes(listOf("link_invalid", "link_host", "link", "unrecognized")).isEmpty())
        assertEquals(listOf("otp"), reviewCodes(listOf("otp_request")))
    }

    @Test fun zaloNeedsOptInAndAndroidAccessBeforeReportingProtection() {
        assertTrue(zaloStatus(true, true, true, connected = false).startsWith("Chờ Android"))
        assertFalse(zaloStatus(true, true, true, installed = false).contains("Đã bật"))
        assertTrue(zaloStatus(false, true, true).contains("Chưa bật"))
        assertTrue(zaloStatus(true, false, true).contains("quyền"))
        assertTrue(zaloStatus(true, true, false).contains("trong ứng dụng"))
        assertTrue(zaloStatus(true, true, true).contains("nguy cơ cao"))
    }

    @Test fun defaultAccountNameIsScopedToTheSelectedRole() {
        assertEquals("phantom", loginName("judge", "previous"))
        assertEquals("phantom", loginName("owner", ""))
        assertEquals("alice", loginName("user", " alice "))
        assertEquals("", loginName("user", ""))
        assertEquals("", loginName("unknown", "phantom"))
    }

    @Test fun botOffDoesNotMeanAiOffline() {
        val full = connectionText("full", "off")
        assertTrue(full.server.contains("Đã kết nối"))
        assertTrue(full.bot.contains("Chưa bật"))
        assertFalse(full.bot.contains("Đã kết nối"))
        assertTrue(connectionText("core", "polling").server.contains("rút gọn"))
        assertTrue(connectionText("full", "webhook-local").bot.contains("chưa xác nhận"))
        assertFalse(connectionText(null, "polling").bot.contains("Đang nhận"))
        assertFalse(connectionText("full", "unknown").bot.contains("Đang nhận"))
    }

    @Test fun pendingTaskAndRoleAreExplicit() {
        assertTrue(taskTitle("check", "audio").contains("Deepfake"))
        assertTrue(taskTitle("check", "video").contains("Deepfake"))
        assertFalse(taskTitle("cases", "video").contains("Deepfake"))
        assertTrue(roleHelp("judge", true).contains("máy tính"))
        assertFalse(roleHelp("judge", false).contains("USB"))
        assertFalse(roleHelp("user", true).contains("5 số"))
    }

    @Test fun notificationPermissionIsNotReceivingPermission() {
        assertTrue(smsNotice(false, true).contains("thủ công"))
        assertTrue(smsNotice(true, false).contains("trong ứng dụng"))
        assertTrue(smsNotice(true, true).contains("nguy cơ cao"))
    }
}
