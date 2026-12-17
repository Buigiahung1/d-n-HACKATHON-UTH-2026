package com.uth.smsguard.kim

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

class LinkInspectorTest {
    @Test fun ordinaryPaymentAndSafetyAdviceDoNotTriggerUrgentFallback() {
        for (body in listOf("Anh đã chuyển tiền theo hợp đồng rồi nhé.",
            "Không chuyển tiền cho người lạ", "Thanh toán tiền hàng theo hóa đơn",
            "Hệ thống đã gửi mã OTP cho bạn.", "Chuyển tiền hàng giúp em theo hợp đồng.")) {
            val result = runBlocking { RuleFallbackAnalyzer().analyze("test", preprocessor.mask(body), Source.SMS) }
            assertNotEquals(body, Risk.HIGH, result.risk)
        }
        checkLink("Gửi OTP cho mình", Risk.HIGH, "otp_request")
        checkLink("Chuyển tiền gấp vào tài khoản mới, đừng gọi", Risk.HIGH, "money_request")
    }

    @Test fun normalVietnameseSecondLevelDomainsAreNotImpersonation() {
        checkLink("https://portal.example.com.vn/login", Risk.NO_SIGNAL, "link_host")
        checkLink("https://example.org.vn", Risk.NO_SIGNAL, "link_host")
        checkLink("https://example.com.vn.other.invalid/login", Risk.HIGH, "link_lookalike")
        checkLink("https://example.com.other.invalid/login", Risk.HIGH, "link_lookalike")
    }

    @Test fun neverTreatsAnEmailOrAnAttachmentNameAsABareWebsite() {
        assertNull(LinkInspector.rawRisk("Gửi giúp file hop-dong.pdf"))
        assertNull(LinkInspector.rawRisk("Gửi đến test@example.org"))
        assertNull(LinkInspector.rawRisk("Ảnh chụp hd.2026.jpg"))
        assertEquals(Risk.CAUTION, LinkInspector.rawRisk("Tải example.org/app.apk"))
    }

    private val preprocessor = ModelTextPreprocessor()

    private fun checkLink(raw: String, risk: Risk, vararg expected: String): AnalysisResult {
        val masked = preprocessor.mask(raw)
        val result = runBlocking { RuleFallbackAnalyzer().analyze("test", masked, Source.MANUAL) }
        assertEquals(risk, result.risk)
        assertTrue(result.signals.map { it.kind }.containsAll(expected.toList()))
        assertTrue(result.signals.all { it.evidenceId == "test" && it.excerptMasked in masked })
        assertTrue(result.verificationSteps.isNotEmpty())
        assertFalse(result.summary.contains("an toàn"))
        return result
    }

    @Test fun ordinaryLinksAreNotUnconditionallyInsufficientOrDeclaredSafe() {
        checkLink("https://example.org", Risk.NO_SIGNAL, "link_host")
        checkLink("www.example.org", Risk.NO_SIGNAL, "link_host")
        checkLink("example.vn", Risk.NO_SIGNAL, "link_host")
        checkLink("https://example.org/path/@name?ref=bit.ly", Risk.NO_SIGNAL, "link_host")
        checkLink("https://vneid.gov.vn/login", Risk.NO_SIGNAL, "link_host")
    }

    @Test fun hidesUrlBeforeStorageAndKeepsIndependentEvidence() {
        val input = "https://friend:private@host.invalid/sign-in?otp=765432#private"
        val masked = preprocessor.mask(input)
        val result = checkLink(input, Risk.HIGH, "link_userinfo", "link_sensitive")
        for (value in listOf("friend", "private", "host.invalid", "765432", "sign-in")) {
            assertFalse(value in masked)
            assertFalse(value in result.toString())
        }
    }

    @Test fun visibleStructuralFlagsDoNotAloneProveFraud() {
        checkLink("https://bit.ly/x", Risk.CAUTION, "link_shortener")
        checkLink("http://192.0.2.1/", Risk.CAUTION, "link_ip", "link_http")
        checkLink("https://[2001:db8::1]/", Risk.CAUTION, "link_ip")
        checkLink("https://example.org@unrelated.invalid", Risk.CAUTION, "link_userinfo")
        checkLink("https://xn--bcher-kva.example/", Risk.CAUTION, "link_lookalike")
        checkLink("https://example.org/receipt.APK?download=1", Risk.CAUTION, "link_file")
        checkLink("https://vneid.gov.vn.other.invalid/login", Risk.HIGH, "link_lookalike", "link_sensitive")
    }

    @Test fun highestRiskComesFromOneLinkNotJoiningTwoDifferentOnes() {
        checkLink("https://example.org/a.apk https://192.0.2.1", Risk.CAUTION, "link_file", "link_ip")
        checkLink("https://example.org https://192.0.2.1/a.apk", Risk.HIGH, "link_ip", "link_file")
        checkLink("Xem tài liệu tại https://example.org nhé.", Risk.NO_SIGNAL, "link_host")
        checkLink("Hãy gửi mã OTP tại https://example.org", Risk.HIGH, "otp_request", "link_host")
    }

    @Test fun malformedAddressDoesNotTurnIntoPositiveReassurance() {
        checkLink("https://", Risk.INSUFFICIENT, "link_invalid")
        checkLink("https://not-a-host:xyz/", Risk.INSUFFICIENT, "link_invalid")
        checkLink("ok", Risk.INSUFFICIENT)
    }
}
