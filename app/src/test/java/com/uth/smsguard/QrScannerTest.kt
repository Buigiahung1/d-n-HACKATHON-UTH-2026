package com.uth.smsguard

import com.google.zxing.BarcodeFormat
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test

class QrScannerTest {
    @Test fun decodesActualPixelsFromImageAndCameraFrames() {
        val payload = "https://example.org/qr-check?source=real-pixels&value=12345"
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 480, 480)
        val pixels = IntArray(480 * 480) { i -> if (matrix[i % 480, i / 480]) 0xff000000.toInt() else -1 }
        assertEquals(payload, decodeQr(RGBLuminanceSource(480, 480, pixels)))
        val yuv = ByteArray(480 * 480) { i -> if (matrix[i % 480, i / 480]) 0 else 255.toByte() }
        assertEquals(payload, decodeQr(PlanarYUVLuminanceSource(yuv, 480, 480, 0, 0, 480, 480, false)))
        val inverted = IntArray(pixels.size) { pixels[it] xor 0x00ffffff }
        assertEquals(payload, decodeQr(RGBLuminanceSource(480, 480, inverted)))
    }

    @Test fun blankImageDoesNotProduceASampleResult() {
        assertNull(decodeQr(RGBLuminanceSource(320, 320, IntArray(320 * 320) { -1 })))
    }
}
