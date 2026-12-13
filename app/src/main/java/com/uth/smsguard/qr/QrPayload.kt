package com.uth.smsguard.qr

import java.net.URI
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Signal

internal object QrPayload {
    fun paymentAnalysis(raw: String): AnalysisResult {
        var valid = false
        try {
            require(raw.length <= 4096 && raw.all { it.code < 128 } && raw.startsWith("000201"))
            val fields = paymentFields(raw)
            var crc = 0xffff
            raw.dropLast(4).toByteArray(Charsets.US_ASCII).forEach { b ->
                crc = crc xor ((b.toInt() and 255) shl 8)
                repeat(8) { crc = ((crc shl 1) xor (if ((crc and 0x8000)!=0) 0x1021 else 0)) and 0xffff }
            }
            valid = raw.takeLast(8).startsWith("6304") && fields["63"]?.uppercase() == crc.toString(16).uppercase().padStart(4,'0') && fields["00"] == "01"
        } catch (_: Exception) { }
        return AnalysisResult(Risk.INSUFFICIENT,
            if(valid) "QR đúng cấu trúc/CRC; chưa xác minh người nhận." else "QR thanh toán sai cấu trúc/CRC hoặc chưa hỗ trợ.",
            emptyList(),listOf("EMV-TLV/CRC: đã chạy; tính hợp lệ không xác minh độ tin cậy người nhận. Không tự thực hiện giao dịch."),"emv-tlv-crc-v1")
    }
    private const val PAYMENT = "[QR thanh toán]"
    private const val OTHER = "[QR định dạng khác]"
    private const val UNREADABLE_LINK = "[QR liên kết thiếu tên miền]"
    private val webPrefix = Regex("^(https?://|www\\.|(?:[a-z0-9-]+\\.)+[a-z]{2,63}(?:[/:?#]|$))", RegexOption.IGNORE_CASE)
    private val actionPrefix = Regex(
        "^[a-z][a-z0-9+.-]*:",
        RegexOption.IGNORE_CASE,
    )
    private val amountFormat = Regex("[0-9]{1,13}(?:\\.[0-9]{1,2})?")
    private val currencyFormat = Regex("[0-9]{3}")
    private val paymentPrefix = Regex("^000201[0-9]{4}")
    private val limitedPayloads = setOf(PAYMENT, OTHER, UNREADABLE_LINK)

    fun preview(rawText: String): QrDecodeResult {
        val text = rawText.trim()
        if (text.isBlank() || text.length > 4096 || text.any { it.isISOControl() && it !in "\r\n\t" }) {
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
        val url = if (!text.contains("://")) "https://$text" else text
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
            if (!tag.all { it in '0'..'9' } || length !in 1..99 || end > text.length || tag in fields) return emptyMap()
            fields[tag] = text.substring(start, end)
            offset = end
        }
        return if (offset == text.length) fields else emptyMap()
    }
}
