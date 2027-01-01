package com.nexora.learning.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM salted PBKDF2-HMAC-SHA256 password hashing for local account authentication.
 * Never stores plaintext passwords or logs credential material.
 */
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun generateSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val derived = SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.getEncoder().encodeToString(derived)
    }

    fun verifyPassword(password: String, saltBase64: String, expectedHashBase64: String): Boolean {
        return runCatching {
            val actual = Base64.getDecoder().decode(hashPassword(password, saltBase64))
            val expected = Base64.getDecoder().decode(expectedHashBase64)
            MessageDigest.isEqual(actual, expected)
        }.getOrDefault(false)
    }

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> "Enter an email address."
            !trimmed.matches(Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) ->
                "Enter a valid email address."
            else -> null
        }
    }

    fun validatePassword(password: String): String? = when {
        password.length < 6 -> "Password must be at least 6 characters."
        password.length > 128 -> "Password is too long."
        else -> null
    }
}
