package com.uth.smsguard

/** Only ordinary numbers from the system picker, never links, pauses or service codes. */
internal fun trustedDialNumber(raw: String?): String? {
    if (raw == null || raw.length > 64) return null
    val digits = raw.filterNot { it in " ()-." }
    return digits.takeIf { Regex("""\+?[0-9]{7,15}""").matches(it) }
}
