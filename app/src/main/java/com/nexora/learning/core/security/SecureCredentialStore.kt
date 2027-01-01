package com.nexora.learning.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive user-provided API credentials at rest using Android Keystore (AES-256-GCM).
 * Stored exclusively in noBackupFilesDir so credentials are never synced to cloud backup,
 * never written to DataStore/Room/SharedPreferences, and never logged.
 */
class SecureCredentialStore(context: Context) {
    private val appContext = context.applicationContext
    private val storageFile = File(appContext.noBackupFilesDir, CREDENTIAL_FILE_NAME)

    @Synchronized
    fun saveGeminiApiKey(rawKey: String): Result<Unit> = runCatching {
        val cleaned = rawKey.trim()
        val validationError = CredentialFormat.validateGeminiKey(cleaned)
        require(validationError == null) { validationError ?: "Invalid API key." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
        val payload = ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size)
            .put(iv)
            .put(encrypted)
            .array()
        val tmp = File(appContext.noBackupFilesDir, "$CREDENTIAL_FILE_NAME.tmp")
        tmp.writeBytes(payload)
        if (!tmp.renameTo(storageFile)) {
            storageFile.writeBytes(payload)
            tmp.delete()
        }
    }

    @Synchronized
    fun loadGeminiApiKey(): String? {
        if (!storageFile.exists()) return null
        return runCatching {
            val bytes = storageFile.readBytes()
            if (bytes.size < 16) return null
            val buffer = ByteBuffer.wrap(bytes)
            val ivSize = buffer.int
            if (ivSize < 12 || ivSize > 32 || bytes.size <= 4 + ivSize) return null
            val iv = ByteArray(ivSize)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    @Synchronized
    fun hasGeminiApiKey(): Boolean = !loadGeminiApiKey().isNullOrBlank()

    @Synchronized
    fun getMaskedGeminiKeyPreview(): String? = loadGeminiApiKey()?.let { CredentialFormat.maskKey(it) }

    @Synchronized
    fun clearGeminiApiKey() {
        runCatching {
            if (storageFile.exists()) {
                // Overwrite bytes before removing from flash storage.
                storageFile.writeBytes(ByteArray(storageFile.length().toInt().coerceAtLeast(32)))
                storageFile.delete()
            }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nexora_gemini_credential_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val CREDENTIAL_FILE_NAME = "nx_cred_gemini.bin"
    }
}

/**
 * Pure JVM credential validation, masking, and redaction utilities (unit-tested without Android Keystore).
 */
object CredentialFormat {
    fun validateGeminiKey(rawKey: String): String? {
        val trimmed = rawKey.trim()
        return when {
            trimmed.isEmpty() -> "Enter a Google Gemini API key."
            trimmed.contains(" ") || trimmed.contains("\n") || trimmed.contains("\t") ->
                "API keys cannot contain spaces or line breaks."
            trimmed.length < 20 ->
                "This key looks too short. Google Gemini keys are typically 39+ characters."
            trimmed.length > 256 ->
                "This key exceeds the expected length."
            else -> null
        }
    }

    fun maskKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= 10) return "••••" + trimmed.takeLast(2)
        val prefix = trimmed.take(4)
        val suffix = trimmed.takeLast(4)
        return "$prefix••••••$suffix"
    }

    fun redactSecrets(text: String, secret: String?): String {
        var sanitized = text
        if (!secret.isNullOrBlank() && secret.length >= 6) {
            sanitized = sanitized.replace(secret, "[REDACTED]")
        }
        // Defensively redact common Google API key shapes if echoed by proxies.
        sanitized = sanitized.replace(Regex("AIza[0-9A-Za-z_\\-]{16,}"), "[REDACTED_KEY]")
        sanitized = sanitized.replace(Regex("AQ\\.[0-9A-Za-z_\\-]{16,}"), "[REDACTED_KEY]")
        return sanitized
    }
}
