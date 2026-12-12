package com.uth.smsguard.platform.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class OfficialSourcesTest {
    @Test
    fun recognizesOnlyPublishedSmsSenderNames() {
        assertEquals(OfficialSource.VNEID, OfficialSources.forSms(" VNeID ", "Thông báo mới."))
        assertEquals(OfficialSource.VSSID, OfficialSources.forSms("BHXHVN", "Thông báo mới."))
        assertNull(OfficialSources.forSms("+84900000000", "VNeID thông báo."))
        assertNull(OfficialSources.forSms("VNeID-1", "Thông báo mới."))
        assertNull(OfficialSources.forSms("BHXHVN", " "))
    }

    @Test
    fun onlyAcceptsLinksInTheSendersGovernmentDomains() {
        assertEquals(
            OfficialSource.VNEID,
            OfficialSources.forSms("VNeID", "Mở https://vneid.gov.vn để xem thông báo."),
        )
        assertNull(OfficialSources.forSms("VNeID", "Mở https://vneid.gov.vn.example/sms"))
        assertNull(OfficialSources.forSms("VNeID", "Mở https://baohiemxahoi.gov.vn"))
        assertNull(OfficialSources.forSms("VNeID", "Mở http://vneid.gov.vn"))
    }

    @Test
    fun ignoresNotificationsFromOtherPackageNames() {
        assertEquals(OfficialSource.VNEID, OfficialSources.forPackage("com.vnid"))
        assertEquals(OfficialSource.VSSID, OfficialSources.forPackage("com.bhxhapp"))
        assertNull(OfficialSources.forPackage("com.android.messaging"))
        assertNull(OfficialSources.forPackage("com.vnid.example"))
    }

    @Test
    fun removesCredentialNoticesFromMirroredText() {
        val (title, body) = OfficialSources.redact("Mã đăng nhập", "Mã thử AB12CD có hiệu lực 2 phút.")

        assertEquals("Thông báo xác thực", title)
        assertFalse(body.contains("AB12CD"))
    }

    @Test
    fun masksLinksAndIdentifiersWithinOrdinaryNotices() {
        val (_, body) = OfficialSources.redact(
            "Thông báo",
            "Tra cứu hồ sơ 123456 tại https://vneid.gov.vn?token=demo. Liên hệ test@example.org.",
        )

        assertFalse(body.contains("123456"))
        assertFalse(body.contains("token=demo"))
        assertFalse(body.contains("test@example.org"))
    }
}
