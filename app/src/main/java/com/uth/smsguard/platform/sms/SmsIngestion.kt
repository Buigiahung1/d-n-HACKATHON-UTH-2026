package com.uth.smsguard.platform.sms

/** Original SMS data is handed over in memory. Use the first segment's service-center timestamp. */
class SmsEvent(
    val body: String,
    val sender: String?,
    val timestampMillis: Long,
    val metadata: SmsMetadata,
)

data class SmsMetadata(
    val subscriptionId: Int?,
    val simSlotIndex: Int?,
    val format: String?,
    val concatReference: Int?,
    val concatReferenceBits: Int?,
    val segmentCount: Int,
)

fun interface SmsIngestion {
    /**
     * Called off the main thread with a short broadcast deadline. Return only after
     * the coordinator has durably recorded or found the job. Key the original content
     * before redaction, and persist only the redacted payload. Do not analyze on this call.
     */
    fun recordJob(event: SmsEvent)
}
