package com.uth.smsguard.qr

import java.net.URI
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal

internal object QrPayload {
    private const val PAYMENT = "[QR thanh toán]"
    private const val OTHER = "[QR định dạng khác]"
    private const val UNREADABLE_LINK = "[QR liên kết thiếu tên miền]"
    private val webPrefix = Regex("^(https?://|www\\.)", RegexOption.IGNORE_CASE)
    private val actionPrefix = Regex(
        "^(?:[a-z][a-z0-9+.-]*://|(?:wifi|mailto|tel|sms|smsto|geo|mecard|matmsg|begin|upi|bitcoin):)",
        RegexOption.IGNORE_CASE,
    )
    private val amountFormat = Regex("[0-9]{1,13}(?:\\.[0-9]{1,2})?")
    private val currencyFormat = Regex("[0-9]{3}")
    private val paymentPrefix = Regex("^000201[0-9]{4}")
    private val limitedPayloads = setOf(PAYMENT, OTHER, UNREADABLE_LINK)

    fun preview(rawText: String): QrDecodeResult {
        val text = rawText.trim()
        if (text.isBlank() || text.any { it.isISOControl() && it !in "\r\n\t" }) {
            return QrDecodeResult.Error.UNSUPPORTED_CONTENT
        }
        val kind = kindOf(text)
        val previewText = when (kind) {
            QrKind.LINK -> webOrigin(text) ?: UNREADABLE_LINK
            QrKind.PAYMENT -> paymentPreview(text)
            QrKind.TEXT -> text
            QrKind.OTHER -> OTHER
        }
        return QrDecodeResult.Ready(kind, previewText, text)
    }

    fun storageText(normalized: String): String = when (kindOf(normalized)) {
        QrKind.LINK -> webOrigin(normalized) ?: UNREADABLE_LINK
        QrKind.PAYMENT -> PAYMENT
        QrKind.TEXT -> normalized
        QrKind.OTHER -> OTHER
    }

    fun limitedAnalysis(evidenceId: String, text: String): AnalysisResult? {
        val webLink = webPrefix.containsMatchIn(text)
        if (!webLink && text !in limitedPayloads) return null

        val plainHttp = text.startsWith("http://", ignoreCase = true)
        val summary = when {
            plainHttp -> "Liên kết QR sử dụng HTTP, không mã hóa kết nối."
            text == PAYMENT -> "Chưa đủ căn cứ để xác minh mã thanh toán."
            webLink || text == UNREADABLE_LINK -> "Chưa đủ căn cứ để xác minh liên kết trong mã QR."
            else -> "Ứng dụng chưa hỗ trợ phân tích định dạng QR này."
        }
        val step = when {
            text == PAYMENT -> "Đối chiếu người nhận và số tiền qua kênh chính thức trước khi thanh toán."
            webLink || text == UNREADABLE_LINK -> "Đối chiếu tên miền qua trang hoặc ứng dụng chính thức."
            else -> "Hỏi lại người gửi về nội dung và mục đích của mã QR."
        }
        return AnalysisResult(
            risk = if (plainHttp) Risk.CAUTION else Risk.INSUFFICIENT,
            summary = summary,
            signals = if (plainHttp) listOf(Signal(evidenceId, "qr_http", "http://", summary)) else emptyList(),
            verificationSteps = listOf(step),
            engineVersion = "qr-rules-v1",
        )
    }

    private fun kindOf(text: String): QrKind = when {
        webPrefix.containsMatchIn(text) -> QrKind.LINK
        paymentPrefix.containsMatchIn(text) -> QrKind.PAYMENT
        actionPrefix.containsMatchIn(text) -> QrKind.OTHER
        else -> QrKind.TEXT
    }

    private fun webOrigin(text: String): String? {
        val url = if (text.startsWith("www.", ignoreCase = true)) "https://$text" else text
        val uri = try {
            URI(url)
        } catch (_: java.net.URISyntaxException) {
            return null
        }
        val host = uri.host ?: return null
        val port = if (uri.port == -1) "" else ":${uri.port}"
        return "${uri.scheme.lowercase()}://$host$port"
    }

    private fun paymentPreview(text: String): String {
        val fields = paymentFields(text)
        val amount = fields["54"]?.takeIf(amountFormat::matches) ?: return PAYMENT
        val currency = fields["53"]?.takeIf(currencyFormat::matches)
        return when (currency) {
            "704" -> "Số tiền ghi trong mã: $amount VND"
            null -> "Số tiền ghi trong mã: $amount"
            else -> "Số tiền ghi trong mã: $amount (mã tiền tệ $currency)"
        }
    }

    // Read EMV top-level fields for preview. The values do not verify a payee or a payment.
    private fun paymentFields(text: String): Map<String, String> {
        val fields = mutableMapOf<String, String>()
        var offset = 0
        while (offset + 4 <= text.length) {
            val tag = text.substring(offset, offset + 2)
            val length = text.substring(offset + 2, offset + 4).toIntOrNull() ?: return emptyMap()
            val start = offset + 4
            val end = start + length
            if (length !in 1..99 || end > text.length || tag in fields) return emptyMap()
            fields[tag] = text.substring(start, end)
            offset = end
        }
        return if (offset == text.length) fields else emptyMap()
    }
}
