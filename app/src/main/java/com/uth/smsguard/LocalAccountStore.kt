package com.uth.smsguard

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Local demo accounts use salted PBKDF2 hashes; the password itself is never persisted. */
internal class LocalAccountStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("local_accounts", Context.MODE_PRIVATE)
    private val random = SecureRandom()

    fun create(email: String, password: String): Boolean {
        val key = normalized(email)
        if (preferences.contains(key)) return false
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(password, salt)
        return preferences.edit()
            .putString("$key.salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(key, Base64.encodeToString(hash, Base64.NO_WRAP))
            .commit()
    }

    fun verify(email: String, password: String): Boolean {
        val key = normalized(email)
        val saltText = preferences.getString("$key.salt", null) ?: return false
        val hashText = preferences.getString(key, null) ?: return false
        val salt = Base64.decode(saltText, Base64.NO_WRAP)
        val expected = Base64.decode(hashText, Base64.NO_WRAP)
        return java.security.MessageDigest.isEqual(expected, derive(password, salt))
    }

    /** Stores only the local account identifier; never includes a password. */
    fun saveSession(email: String): Boolean = preferences.edit()
        .putString(SESSION_EMAIL, email.trim().lowercase(java.util.Locale.ROOT))
        .commit()

    /** A local session is valid only while its account hash and salt still exist. */
    fun restoreSessionEmail(): String? {
        val email = preferences.getString(SESSION_EMAIL, null) ?: return null
        val key = normalized(email)
        if (preferences.contains(key) && preferences.contains("$key.salt")) return email
        clearSession()
        return null
    }

    fun clearSession() {
        preferences.edit().remove(SESSION_EMAIL).commit()
    }

    fun reset(email: String, newPassword: String): Boolean {
        val key = normalized(email)
        if (!preferences.contains(key) || !preferences.contains("$key.salt")) return false
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(newPassword, salt)
        return preferences.edit()
            .putString("$key.salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(key, Base64.encodeToString(hash, Base64.NO_WRAP))
            .commit()
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun normalized(email: String) = "account:${email.trim().lowercase(java.util.Locale.ROOT)}"

    private companion object {
        const val SALT_BYTES = 16
        const val ITERATIONS = 120_000
        const val KEY_BITS = 256
        const val SESSION_EMAIL = "session.email"
    }
}
