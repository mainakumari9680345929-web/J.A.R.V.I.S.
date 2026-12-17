package com.example.jarvis

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Separate app PIN verifier. The salted PBKDF2 hash is stored inside EncryptedLocalStore;
 * the PIN itself is never persisted.
 */
class JarvisPinAuth(private val store: EncryptedLocalStore) {
    fun isConfigured(): Boolean = store.getString(STORAGE_KEY) != null

    fun setPin(pin: String) {
        require(pin.length in 6..12 && pin.all(Char::isDigit)) {
            "PIN must contain 6–12 digits."
        }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        val encoded = Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(hash, Base64.NO_WRAP)
        store.putString(STORAGE_KEY, encoded)
    }

    fun verify(pin: String): Boolean {
        if (pin.length !in 6..12 || !pin.all(Char::isDigit)) return false
        val saved = store.getString(STORAGE_KEY) ?: return false
        val parts = saved.split(":")
        if (parts.size != 2) return false
        val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return false
        if (salt.size != SALT_BYTES || expected.size != HASH_BYTES) return false
        val actual = derive(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val STORAGE_KEY = "jarvis_private_pin_verifier_v1"
        const val SALT_BYTES = 16
        const val HASH_BYTES = 32
        const val HASH_BITS = HASH_BYTES * 8
        const val ITERATIONS = 160_000
    }
}
