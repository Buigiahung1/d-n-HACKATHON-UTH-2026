package com.uth.smsguard.platform.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsAssemblerTest {
    @Test
    fun assemblesGsmBySequenceAndKeepsOriginalMetadata() {
        val partTwo = SmsSegment(" 246810 ", "BANK-DEMO", 2001, ConcatHeader(73, 8, 2, 2))
        val partOne = SmsSegment(" Mã thử:", "BANK-DEMO", 2000, ConcatHeader(73, 8, 2, 1))

        val event = SmsAssembler.assemble(listOf(partTwo, partOne), 2, 1, "3gpp").single()

        assertEquals(" Mã thử: 246810 ", event.body)
        assertEquals("BANK-DEMO", event.sender)
        assertEquals(2000L, event.timestampMillis)
        assertEquals(SmsMetadata(2, 1, "3gpp", 73, 8, 2), event.metadata)
    }

    @Test
    fun keepsTwoStandaloneOtpsWithSameSenderAndTimestampSeparate() {
        val first = SmsSegment("OTP demo 111111", "BANK-DEMO", 2000)
        val second = SmsSegment("OTP demo 222222", "BANK-DEMO", 2000)

        val events = SmsAssembler.assemble(listOf(first, second), null, null, "3gpp")

        assertEquals(listOf(first.body, second.body), events.map { it.body })
    }

    @Test
    fun keepsTwoMultipartReferencesSeparate() {
        val parts = listOf(
            SmsSegment("111111", "DEMO", 2000, ConcatHeader(7, 8, 2, 2)),
            SmsSegment("Mã B: ", "DEMO", 2000, ConcatHeader(8, 8, 2, 1)),
            SmsSegment("222222", "DEMO", 2000, ConcatHeader(8, 8, 2, 2)),
            SmsSegment("Mã A: ", "DEMO", 2000, ConcatHeader(7, 8, 2, 1)),
        )

        val events = SmsAssembler.assemble(parts, null, null, "3gpp")

        assertEquals(setOf("Mã A: 111111", "Mã B: 222222"), events.map { it.body }.toSet())
    }

    @Test
    fun dropsIncompleteOrAmbiguousMultipartGroups() {
        val part = SmsSegment("OTP demo ", "DEMO", 2000, ConcatHeader(7, 8, 2, 1))

        assertTrue(SmsAssembler.assemble(listOf(part), null, null, "3gpp").isEmpty())
        assertTrue(SmsAssembler.assemble(listOf(part, part), null, null, "3gpp").isEmpty())
    }

    @Test
    fun usesFrameworkOrderForCdmaAndRejectsMixedSenders() {
        val first = SmsSegment("Mã thử: ", "DEMO", 2000)
        val second = SmsSegment("246810", "DEMO", 1900)
        val event = SmsAssembler.assemble(listOf(first, second), null, null, "3gpp2").single()

        assertEquals("Mã thử: 246810", event.body)
        assertEquals(2000L, event.timestampMillis)
        val anotherSender = SmsSegment("mảnh khác", "OTHER", 1900)
        assertTrue(SmsAssembler.assemble(listOf(first, anotherSender), null, null, "3gpp2").isEmpty())
    }
}
