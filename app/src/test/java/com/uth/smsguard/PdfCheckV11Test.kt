package com.uth.smsguard

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfCheckV11Test {
    @Test fun verifiesCompleteStream() {
        val data = "abc".toByteArray()
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(data)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            verifiedSha256(hash, data.inputStream()))
        for (bad in listOf("", "ab", "abb", "abcd"))
            assertThrows(IOException::class.java) { verifiedSha256(hash, bad.byteInputStream()) }
    }
}
