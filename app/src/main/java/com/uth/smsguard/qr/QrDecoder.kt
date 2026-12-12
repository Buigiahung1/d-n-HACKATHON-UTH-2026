package com.uth.smsguard.qr

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.ColorUtils
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class QrKind { LINK, PAYMENT, TEXT, OTHER }

sealed interface QrDecodeResult {
    class Ready internal constructor(
        val kind: QrKind,
        val previewText: String,
        internal val rawText: String,
    ) : QrDecodeResult

    enum class Error : QrDecodeResult {
        IMAGE_UNREADABLE, QR_NOT_FOUND, MULTIPLE_CODES, UNSUPPORTED_CONTENT,
    }
}

internal class QrDecoder(private val resolver: ContentResolver) {
    suspend fun decode(image: Uri): QrDecodeResult = withContext(Dispatchers.IO) {
        if (image.scheme != ContentResolver.SCHEME_CONTENT) {
            return@withContext QrDecodeResult.Error.IMAGE_UNREADABLE
        }
        val bitmap = try {
            readImage(image)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@withContext QrDecodeResult.Error.IMAGE_UNREADABLE

        try {
            val texts = readCodes(bitmap)
            when (texts.size) {
                0 -> QrDecodeResult.Error.QR_NOT_FOUND
                1 -> QrPayload.preview(texts.single())
                else -> QrDecodeResult.Error.MULTIPLE_CODES
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readImage(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val longestEdge = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longestEdge.toLong() > MAX_EDGE.toLong() * sample) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun readCodes(bitmap: Bitmap): List<String> {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        if (bitmap.hasAlpha()) {
            for (i in pixels.indices) {
                val color = pixels[i]
                if (Color.alpha(color) < 255) pixels[i] = ColorUtils.compositeColors(color, Color.WHITE)
            }
        }
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        return decodeCodes(BinaryBitmap(HybridBinarizer(source))).ifEmpty {
            decodeCodes(BinaryBitmap(HybridBinarizer(source.invert())))
        }
    }

    private fun decodeCodes(image: BinaryBitmap): List<String> {
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        try {
            val codes = QRCodeMultiReader().decodeMultiple(image, hints)
            if (codes.isNotEmpty()) return codes.map { it.text }
        } catch (_: ReaderException) {
            // Fall back to the single-code detector for images the multi-code detector misses.
        }
        return try {
            listOf(QRCodeReader().decode(image, hints).text)
        } catch (_: ReaderException) {
            emptyList()
        }
    }

    private companion object {
        const val MAX_EDGE = 2560
    }
}
