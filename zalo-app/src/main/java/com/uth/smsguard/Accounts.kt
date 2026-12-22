package com.uth.smsguard

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal class Accounts(
    private val read: (String) -> String?,
    private val write: (Map<String,String?>) -> Boolean
) {
    companion object {
        private const val SESSION = "session"
        private val lock = Any()

        fun local(context: Context): Accounts {
            val prefs = context.getSharedPreferences("accounts_v1", Context.MODE_PRIVATE)
            return Accounts({ prefs.getString(it,null) }) { changes ->
                val edit = prefs.edit()
                changes.forEach { (key,value) -> edit.putString(key,value) }
                edit.commit()
            }
        }
    }

    private fun currentKey():String? {
        val key=read(SESSION) ?: return null
        if(!key.startsWith("id:") || key.length!=47)return null
        val record=read(key) ?: return null
        return key.takeIf { record.length==64 && runCatching {
            Base64.getDecoder().decode(record).size==48
        }.getOrDefault(false) }
    }
    fun active() = currentKey()!=null
    fun logout() = synchronized(lock) { write(mapOf(SESSION to null)) }
    fun deleteCurrent() = synchronized(lock) {
        val key=currentKey() ?: return false
        write(mapOf(SESSION to null,key to null))
    }

    fun submit(alias: String, password: String, register: Boolean): Boolean = synchronized(lock) {
        if (!alias.matches(Regex("[a-zA-Z0-9_]{3,32}")) || password.length !in 8..128 || password.isBlank())
            return false
        val encoder = Base64.getEncoder()
        val digest = MessageDigest.getInstance("SHA-256").digest(alias.lowercase().toByteArray())
        val key = "id:" + encoder.encodeToString(digest)
        val stored = read(key)?.let { value ->
            runCatching { Base64.getDecoder().decode(value) }.getOrNull()?.takeIf { it.size==48 }
                ?: return false
        }
        if (register != (stored == null)) return false
        val salt = stored?.copyOfRange(0,16) ?: ByteArray(16).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(password.toCharArray(),salt,600_000,256)
        val hash = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
        val record = salt + hash
        if (stored != null && !MessageDigest.isEqual(stored,record)) return false
        val changes=if(register)mapOf(key to encoder.encodeToString(record), SESSION to key)
            else mapOf(SESSION to key)
        if(write(changes))return true
        // SharedPreferences also changes its in-memory map when a disk commit fails.
        write(changes.keys.associateWith { null })
        false
    }
}
