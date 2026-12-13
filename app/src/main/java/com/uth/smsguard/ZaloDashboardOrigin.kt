package com.uth.smsguard

import java.net.URI

internal class ZaloDashboardOrigin private constructor(private val origin: URI) {
    val botsUrl: String get() = origin.resolve("/#/bots").toASCIIString()

    fun allows(address: String): Boolean {
        val url = parseUri(address) ?: return false
        return url.userInfo == null && url.scheme.equals(origin.scheme, ignoreCase = true) &&
            url.host.equals(origin.host, ignoreCase = true) && effectivePort(url) == effectivePort(origin)
    }

    companion object {
        fun forCurrentBuild(): ZaloDashboardOrigin? {
            val configured = BuildConfig.ZALO_DASHBOARD_ORIGIN
            val address = if (configured.isEmpty() && BuildConfig.DEBUG) "http://127.0.0.1:3001" else configured
            return fromConfig(address, allowLocalDebug = BuildConfig.DEBUG)
        }

        fun fromConfig(address: String, allowLocalDebug: Boolean): ZaloDashboardOrigin? {
            val uri = parseUri(address) ?: return null
            val isSecure = uri.scheme == "https"
            val isLocalDebug = allowLocalDebug && uri.scheme == "http" &&
                uri.host == "127.0.0.1" && uri.port == 3001
            if ((!isSecure && !isLocalDebug) || uri.host == null || uri.userInfo != null ||
                uri.rawPath !in listOf("", "/") || uri.query != null || uri.fragment != null ||
                effectivePort(uri) !in 1..65535
            ) return null
            return ZaloDashboardOrigin(uri)
        }

        private fun parseUri(address: String): URI? = runCatching { URI(address) }.getOrNull()

        private fun effectivePort(url: URI): Int =
            if (url.port != -1) url.port else if (url.scheme.equals("https", ignoreCase = true)) 443 else 80
    }
}
