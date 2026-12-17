package com.uth.smsguard.platform.sms

internal data class ConcatHeader(
    val reference: Int,
    val referenceBits: Int,
    val total: Int,
    val sequence: Int,
)

internal class SmsSegment(
    val body: String,
    val sender: String?,
    val timestampMillis: Long,
    val concat: ConcatHeader? = null,
)

internal object SmsAssembler {
    fun assemble(
        segments: List<SmsSegment>,
        subscriptionId: Int?,
        slot: Int?,
        format: String?,
    ): List<SmsEvent> {
        fun event(parts: List<SmsSegment>): SmsEvent? {
            val first = parts.first()
            val body = parts.joinToString("") { it.body }
            if (body.isBlank()) return null
            return SmsEvent(
                body,
                first.sender,
                first.timestampMillis,
                SmsMetadata(
                    subscriptionId, slot, format, first.concat?.reference,
                    first.concat?.referenceBits, parts.size,
                ),
            )
        }

        if (segments.isEmpty()) return emptyList()
        if (format == "3gpp2" && segments.all { it.concat == null }) {
            // For CDMA the framework has already collected and positioned the parts.
            if (segments.any { it.sender != segments.first().sender }) return emptyList()
            return listOfNotNull(event(segments))
        }

        val (multipart, standalone) = segments.partition { it.concat != null }
        val groups = multipart.groupBy {
            val header = checkNotNull(it.concat)
            MultipartKey(it.sender, header.reference, header.referenceBits, header.total)
        }
        return standalone.mapNotNull { event(listOf(it)) } + groups.mapNotNull { (key, parts) ->
            if (parts.size != key.total) return@mapNotNull null
            val ordered = parts.sortedBy { it.concat?.sequence }
            if (ordered.withIndex().any { (index, part) -> part.concat?.sequence != index + 1 }) {
                return@mapNotNull null
            }
            event(ordered)
        }
    }

    private data class MultipartKey(
        val sender: String?,
        val reference: Int,
        val referenceBits: Int,
        val total: Int,
    )
}
