package com.uth.smsguard.platform.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GsmConcatHeaderTest {
    @Test
    fun reads8BitReferenceAndSkipsUnrelatedHeaderElement() {
        assertEquals(
            ConcatHeader(250, 8, 3, 2),
            GsmConcatHeader.read(deliverPdu(0x24, 1, 0, 0x00, 3, 250, 3, 2)),
        )
    }

    @Test
    fun reads16BitReference() {
        assertEquals(
            ConcatHeader(0xbeef, 16, 2, 1),
            GsmConcatHeader.read(deliverPdu(0x08, 4, 0xbe, 0xef, 2, 1)),
        )
    }

    @Test
    fun allowsHeaderWithoutConcatenation() {
        assertNull(GsmConcatHeader.read(deliverPdu(0x24, 1, 0)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidSequence() {
        GsmConcatHeader.read(deliverPdu(0x00, 3, 3, 2, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedElement() {
        GsmConcatHeader.read(deliverPdu(0x08, 4, 0xbe, 0xef, 2))
    }

    private fun deliverPdu(vararg elements: Int): ByteArray {
        val precedingBytes = byteArrayOf(
            0, 0x40, 4, 0x81.toByte(), 0x21, 0x43, // SMSC, flags and originator
            0, 8, 0, 0, 0, 0, 0, 0, 0, // PID, DCS and service-center timestamp
            (elements.size + 1).toByte(), elements.size.toByte(),
        )
        return precedingBytes + elements.map { it.toByte() }.toByteArray()
    }
}
