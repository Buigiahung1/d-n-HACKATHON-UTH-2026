package com.uth.smsguard.qr

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.uth.smsguard.SmsGuardApplication
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitError
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult

internal fun verifyQrChecks(app: SmsGuardApplication): String = runBlocking {
    if (Build.VERSION.SDK_INT < 29) return@runBlocking "Skipped (MediaStore fixture requires API 29)"
    val services = app.kimServices
    val before = services.observeHistory().first().map { it.caseId }.toSet()
    val cases = mutableListOf<String>()

    try {
        val link = "http://user:hidden@example.test/private?token=secret"
        val preview = app.decodeFixture(link, rotate = true, invert = true) as QrDecodeResult.Ready
        check(preview.kind == QrKind.LINK && preview.previewText == "http://example.test")
        check(services.observeHistory().first().map { it.caseId }.toSet() == before) { "Preview created a case" }

        val created = (services.qr.submitConfirmed(preview) as SubmitResult.Completed).also { cases += it.caseId }
        val linkCase = requireNotNull(services.repository.getCase(created.caseId))
        val evidence = linkCase.evidence.single()
        check(evidence.source == Source.QR && evidence.contentMasked == "http://example.test")
        check(linkCase.risk != Risk.NO_SIGNAL)
        check(evidence.analysis.engineVersion.contains("phishvn-lr-candidate-v1"))
        check("hidden" !in evidence.toString() && "secret" !in evidence.toString())

        val payment = app.decodeFixture("000201020812345678530370454051000063040000") as QrDecodeResult.Ready
        check(payment.kind == QrKind.PAYMENT && payment.previewText == "Số tiền ghi trong mã: 10000 VND")
        val added = services.qr.submitConfirmed(payment, created.caseId, created.revision) as SubmitResult.Completed
        check(added.caseId == created.caseId && added.revision == 2L)
        val supplemented = requireNotNull(services.repository.getCase(created.caseId))
        check(supplemented.evidence.any { it == evidence })
        check(supplemented.evidence.any { it.contentMasked == "[QR thanh toán]" && it.analysis.risk == Risk.INSUFFICIENT })
        check(services.qr.submitConfirmed(payment, created.caseId, created.revision) == added)
        check(services.qr.submitConfirmed(payment, "missing-${UUID.randomUUID()}", 1L) ==
            SubmitResult.Rejected(SubmitError.CASE_NOT_FOUND))

        val manual = services.coordinator.submit(SubmitRequest(Source.MANUAL, "Nội dung kiểm thử"))
            as SubmitResult.Completed
        cases += manual.caseId
        val qrText = app.decodeFixture(
            "Hãy xác minh thông tin qua kênh chính thức", transparent = true,
        ) as QrDecodeResult.Ready
        check(qrText.kind == QrKind.TEXT)
        val manualUpdated = services.qr.submitConfirmed(qrText, manual.caseId, manual.revision)
        check(manualUpdated == SubmitResult.Completed(manual.caseId, 2L))
        check(services.repository.getCase(manual.caseId)?.evidence?.map { it.source }?.toSet() ==
            setOf(Source.MANUAL, Source.QR))

        check(app.decodeFixture() == QrDecodeResult.Error.QR_NOT_FOUND)
        check(app.withImage({ it.write(byteArrayOf(1, 2, 3)) }) { services.qr.decode(it) } ==
            QrDecodeResult.Error.IMAGE_UNREADABLE)
        check(app.decodeFixture("First QR", "Second QR") == QrDecodeResult.Error.MULTIPLE_CODES)
        val wifi = app.decodeFixture("WIFI:T:WPA;S:Test;P:private-secret;;") as QrDecodeResult.Ready
        check(wifi.kind == QrKind.OTHER && "private-secret" !in wifi.previewText)
        "Passed: preview, link, payment, append, duplicate, missing case, text, no QR, corrupt image, multiple QR, Wi-Fi"
    } finally {
        cases.forEach { services.deleteCase(it) }
    }
}

private suspend fun SmsGuardApplication.decodeFixture(
    vararg texts: String,
    rotate: Boolean = false,
    invert: Boolean = false,
    transparent: Boolean = false,
): QrDecodeResult {
    val size = 360
    val width = size * texts.size.coerceAtLeast(1)
    val background = when {
        transparent -> Color.TRANSPARENT
        invert -> Color.BLACK
        else -> Color.WHITE
    }
    val foreground = if (invert) Color.WHITE else Color.BLACK
    val pixels = IntArray(width * size) { background }
    texts.forEachIndexed { index, text ->
        val matrix = QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
        )
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dark = if (rotate) matrix[y, size - 1 - x] else matrix[x, y]
                if (dark) pixels[y * width + index * size + x] = foreground
            }
        }
    }
    val bitmap = Bitmap.createBitmap(pixels, width, size, Bitmap.Config.ARGB_8888)
    try {
        return withImage({ check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }) {
            kimServices.qr.decode(it)
        }
    } finally {
        bitmap.recycle()
    }
}

private suspend fun <T> SmsGuardApplication.withImage(
    write: (java.io.OutputStream) -> Unit,
    read: suspend (android.net.Uri) -> T,
): T {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "antiscam-qr-test-${UUID.randomUUID()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = checkNotNull(contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(contentResolver.openOutputStream(uri)).use(write)
        return read(uri)
    } finally {
        contentResolver.delete(uri, null, null)
    }
}
