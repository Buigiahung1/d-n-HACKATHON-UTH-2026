package com.uth.smsguard.platform.inbox

import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer
import com.uth.smsguard.kim.LinkInspector

class VivoProbeTest {
    private fun run(vararg input: String): List<ZaloNotice> {
        val context = ZaloContextWindow()
        return input.mapIndexed { n, text ->
            context.resolve("probe",text,n*3000L,ZaloContextPolicy.classify(text,LinkInspector.rawRisk(text)))
        }
    }
    @Test fun accentChangesMustNotInventANegation() {
        val sample = "Số mới đây nhé"
        val pay = "Chuyển khoản tiền ăn giúp nhé"
        val baseline = run(sample,pay,"Mai gọi lại cho mình được không")
        assertFalse(baseline.last().urgent)
        for (name in listOf("Dũng","DŨNG","Minh","Thùy",Normalizer.normalize("Dũng",Normalizer.Form.NFD))) {
            assertEquals(baseline,run(sample,pay,"$name gọi lại cho mình được không"))
        }
        assertTrue(run(sample,pay,"Đừng gọi lại").last().urgent)
        assertTrue(run(sample,pay,"Dung goi lai").last().urgent)
    }
    @Test fun distinguishUseFromDoNot() {
        assertTrue(run("Dùng tài khoản mới", "Chuyển tiền gấp").last().urgent)
        assertFalse(run("Đừng chuyển tiền", "Số mới", "Đừng gọi lại").last().urgent)
        assertFalse(run("Đừng gửi OTP").last().urgent)
    }
    @Test fun linksRemainSupported() {
        for (s in listOf("Cài ứng dụng","Cai ung dung")) {
            assertTrue(run("$s http://example.invalid/x").last().urgent)
        }
    }
    @Test fun separateAnonymousCounts() {
        val s = SessionStats().add(Observation.SINGLE).add(Observation.ROUTABLE)
            .add(Observation.BLOCKED,150L).add(Observation.HIDDEN)
        assertEquals(2,s.classified)
        assertEquals(0,s.sampleCount)
        assertNull(s.percentile(95))
        assertEquals(0,SessionStats().classified)
    }
    @Test fun boundedSamplesAndNearestRank() {
        var s = SessionStats()
        for (i in 1L..120L) s = s.add(Observation.POSTED,i)
        assertEquals(120,s[Observation.POSTED])
        assertEquals(100,s.sampleCount)
        assertEquals(70L,s.percentile(50))
        assertEquals(115L,s.percentile(95))
    }
}
