package com.uth.smsguard.kim

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import com.uth.smsguard.platform.sms.SmsEvent

class AndroidHmac {
    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore",
        ).apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKey()
    }

    fun content(value: String): String = digest(listOf("content-v1", value))

    fun smsEvent(event: SmsEvent): String = digest(listOf(
        "sms-v1", event.metadata.subscriptionId?.toString().orEmpty(),
        event.metadata.simSlotIndex?.toString().orEmpty(), event.sender.orEmpty(),
        event.timestampMillis.toString(), event.body,
        event.metadata.concatReference?.toString().orEmpty(),
        event.metadata.concatReferenceBits?.toString().orEmpty(),
    ))

    private fun digest(parts: List<String>): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        parts.forEach { value ->
            val bytes = value.toByteArray(Charsets.UTF_8)
            mac.update(byteArrayOf(
                (bytes.size ushr 24).toByte(), (bytes.size ushr 16).toByte(),
                (bytes.size ushr 8).toByte(), bytes.size.toByte(),
            ))
            mac.update(bytes)
        }
        return mac.doFinal().joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private companion object { const val KEY_ALIAS = "anti_scam_hmac_v1" }
}
