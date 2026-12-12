package com.uth.smsguard.qr

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.domain.AnalysisCoordinator

class QrChecks internal constructor(
    resolver: ContentResolver,
    private val coordinator: AnalysisCoordinator,
) {
    private val decoder = QrDecoder(resolver)

    /** Reads the selected image locally. A decoded preview does not write a case. */
    suspend fun decode(image: Uri): QrDecodeResult = decoder.decode(image)
    suspend fun decode(cameraPreview: Bitmap): QrDecodeResult = decoder.decode(cameraPreview)

    fun preview(rawText: String): QrDecodeResult = androidQrPayload.preview(rawText)

    /** Call from the explicit confirmation action, with the target case when supplementing. */
    suspend fun submitConfirmed(
        preview: QrDecodeResult.Ready,
        caseId: String? = null,
        expectedRevision: Long? = null,
    ): SubmitResult = withContext(Dispatchers.IO) {
        coordinator.submit(preview.confirmedRequest(caseId, expectedRevision))
    }
}
