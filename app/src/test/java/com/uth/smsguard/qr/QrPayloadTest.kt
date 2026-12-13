package com.uth.smsguard.qr

import org.junit.Assert.*
import org.junit.Test
import uth.antiscam.core.model.Risk

class QrPayloadTest {
    @Test fun crcDoesNotProvePayeeTrust() {
        val prefix="00020153037045405100006304"
        var crc=0xffff
        for(b in prefix.toByteArray()) {
            crc=crc xor ((b.toInt() and 255) shl 8)
            repeat(8) {crc=((crc shl 1) xor (if(crc and 0x8000!=0) 0x1021 else 0)) and 0xffff}
        }
        val result=QrPayload.paymentAnalysis(prefix+crc.toString(16).uppercase().padStart(4,'0'))
        assertEquals(Risk.INSUFFICIENT,result.risk)
        assertTrue(result.summary.contains("đúng cấu trúc/CRC"))
        assertEquals(Risk.INSUFFICIENT,QrPayload.paymentAnalysis(prefix+"0000").risk)
        assertEquals("[QR định dạng khác]",QrPayload.storageText("javascript:alert(1)"))
    }
}
