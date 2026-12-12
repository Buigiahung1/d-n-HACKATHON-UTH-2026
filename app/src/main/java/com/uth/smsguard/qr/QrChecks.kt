package com.uth.smsguard.qr

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.domain.AnalysisCoordinator

class QrChecks internal constructor(
    resolver: ContentResolver,
    private val coordinator: AnalysisCoordinator,
) {
    private val decoder = QrDecoder(resolver)

    /** Reads the selected image locally. A decoded preview does not write a case. */
    suspend fun decode(image: Uri): QrDecodeResult = decoder.decode(image)

    /** Normalizes a payload obtained from a live camera reader without writing a case. */
    fun preview(rawText: String): QrDecodeResult = QrPayload.preview(rawText)

    /** Call from the explicit confirmation action, with the target case when supplementing. */
    suspend fun submitConfirmed(
        preview: QrDecodeResult.Ready,
        caseId: String? = null,
        expectedRevision: Long? = null,
    ): SubmitResult = withContext(Dispatchers.IO) {
        coordinator.submit(SubmitRequest(Source.QR, preview.rawText, caseId, expectedRevision))
    }
}
