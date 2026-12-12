package com.uth.smsguard.qr

import java.net.URI
import java.net.URISyntaxException

internal val androidQrPayload = QrPayload(::androidWebOrigin)

private fun androidWebOrigin(url: String): String? {
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        return null
    }
    val host = uri.host ?: return null
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return "${uri.scheme.lowercase()}://$host$port"
}
