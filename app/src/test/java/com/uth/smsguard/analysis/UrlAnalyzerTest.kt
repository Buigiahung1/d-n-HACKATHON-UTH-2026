package com.uth.smsguard.analysis

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import uth.antiscam.core.model.Risk
import uth.antiscam.domain.CaseRiskAggregator

class UrlAnalyzerTest {
    private fun scorer() = UrlAnalyzer(JSONObject(File("src/main/assets/url_candidate_v1.json").readText()))

    @Test fun trueDomainAndUnavailableChecks() {
        val scorer=scorer()
        val f=scorer.extract("https://bank.example:secret@evil.example/private?token=secret")
        assertEquals("evil.example",f.domain)
        assertTrue(f.userinfo)
        assertTrue(scorer.extract("https://bücher.de").idn)
        assertTrue(scorer.extract("http://[0:0:0:0:0:0:0:1]").ip)
        assertEquals(scorer.extract("http://[::1]").values[1],scorer.extract("http://[0:0:0:0:0:0:0:1]").values[1],1e-9)
        for(url in listOf("http://127.1","http://0x7f000001","http://a.com:99999","https://exa\u200bmple.com")) {
            assertEquals("url-unavailable",scorer.analyze(url).engineVersion)
        }
        assertEquals(Risk.INSUFFICIENT,CaseRiskAggregator.aggregate(listOf(Risk.NO_SIGNAL,Risk.INSUFFICIENT)))
        assertEquals(Risk.HIGH,CaseRiskAggregator.aggregate(listOf(Risk.HIGH,Risk.INSUFFICIENT)))
    }

    @Test fun pythonParityOnActualHeldoutDataset() {
        val path=System.getenv("URL_PARITY_FIXTURES")
        assumeTrue("Run pipeline all then set URL_PARITY_FIXTURES to external parity-fixtures.json",path!=null)
        val fixtures=JSONArray(File(requireNotNull(path)).readText())
        assertTrue(fixtures.length()>=1000)
        val scorer=scorer()
        for(i in 0 until fixtures.length()) {
            val item=fixtures.getJSONObject(i)
            val raw=item.getString("url")
            val actual=scorer.extract(raw)
            val expected=item.getJSONArray("features")
            assertEquals(item.getString("domain"),actual.domain)
            for(j in actual.values.indices) assertEquals("row=$i feature=$j",expected.getDouble(j),actual.values[j],1e-9)
            assertEquals(item.getDouble("score"),requireNotNull(scorer.analyze(raw).score),1e-9)
        }
    }
}
