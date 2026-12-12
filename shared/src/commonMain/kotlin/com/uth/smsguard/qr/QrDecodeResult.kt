package com.uth.smsguard.qr

enum class QrKind { LINK, PAYMENT, TEXT, OTHER }

sealed interface QrDecodeResult {
    class Ready internal constructor(
        val kind: QrKind,
        val previewText: String,
        private val rawText: String,
    ) : QrDecodeResult {
        fun confirmedRequest(caseId: String?, expectedRevision: Long?) =
            uth.antiscam.core.model.SubmitRequest(
                uth.antiscam.core.model.Source.QR, rawText, caseId, expectedRevision,
            )
    }

    enum class Error : QrDecodeResult {
        IMAGE_UNREADABLE, QR_NOT_FOUND, MULTIPLE_CODES, UNSUPPORTED_CONTENT,
    }
}
