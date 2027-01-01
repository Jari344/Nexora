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
 * Pure JVM vault abstraction over encrypted bytes so save/load/replace/clear semantics
 * can be rigorously unit-tested without Android hardware Keystore.
 */
class CredentialVault(
    private val encrypt: (ByteArray) -> ByteArray,
    private val decrypt: (ByteArray) -> ByteArray,
    private val writeBytes: (ByteArray) -> Unit,
    private val readBytes: () -> ByteArray?,
    private val wipeAndDelete: () -> Unit,
) {
    @Synchronized
    fun saveGeminiApiKey(rawKey: String): Result<Unit> = runCatching {
        val cleaned = rawKey.trim()
        val validationError = CredentialFormat.validateGeminiKey(cleaned)
        require(validationError == null) { validationError ?: "Invalid API key." }
        val payload = encrypt(cleaned.toByteArray(Charsets.UTF_8))
        writeBytes(payload)
    }

    @Synchronized
    fun replaceGeminiApiKey(newRawKey: String): Result<Unit> = saveGeminiApiKey(newRawKey)

    @Synchronized
    fun loadGeminiApiKey(): String? {
        val payload = readBytes() ?: return null
        if (payload.isEmpty()) return null
        return runCatching {
            String(decrypt(payload), Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    @Synchronized
    fun hasGeminiApiKey(): Boolean = !loadGeminiApiKey().isNullOrBlank()

    @Synchronized
    fun getMaskedGeminiKeyPreview(): String? = loadGeminiApiKey()?.let { CredentialFormat.maskKey(it) }

    @Synchronized
    fun clearGeminiApiKey() {
        runCatching { wipeAndDelete() }
    }
}

/**
 * Encrypts sensitive user-provided API credentials at rest using Android Keystore (AES-256-GCM).
 * Stored exclusively in noBackupFilesDir so credentials are never synced to cloud backup,
 * never written to DataStore/Room/SharedPreferences, and never logged.
 *
 * Security note: A key stored inside an APK/device can potentially be extracted on a compromised
 * device even when encrypted locally. Prefer NEXORA's private backend proxy for production builds.
 */
class SecureCredentialStore(context: Context) {
    private val appContext = context.applicationContext
    private val storageFile = File(appContext.noBackupFilesDir, CREDENTIAL_FILE_NAME)
    private val proxyTokenFile = File(appContext.noBackupFilesDir, PROXY_TOKEN_FILE_NAME)

    private fun buildVault(file: File): CredentialVault = CredentialVault(
        encrypt = { plain ->
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain)
            ByteBuffer.allocate(4 + iv.size + encrypted.size)
                .putInt(iv.size)
                .put(iv)
                .put(encrypted)
                .array()
        },
        decrypt = { payload ->
            require(payload.size >= 16) { "Corrupted credential payload." }
            val buffer = ByteBuffer.wrap(payload)
            val ivSize = buffer.int
            require(ivSize in 12..32 && payload.size > 4 + ivSize) { "Invalid IV size." }
            val iv = ByteArray(ivSize)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext)
        },
        writeBytes = { payload ->
            val tmp = File(appContext.noBackupFilesDir, "${file.name}.tmp")
            tmp.writeBytes(payload)
            if (!tmp.renameTo(file)) {
                file.writeBytes(payload)
                tmp.delete()
            }
        },
        readBytes = { if (file.exists()) file.readBytes() else null },
        wipeAndDelete = {
            if (file.exists()) {
                file.writeBytes(ByteArray(file.length().toInt().coerceAtLeast(32)))
                file.delete()
            }
        },
    )

    private val vault = buildVault(storageFile)
    private val proxyVault = buildVault(proxyTokenFile)

    fun saveGeminiApiKey(rawKey: String): Result<Unit> = vault.saveGeminiApiKey(rawKey)
    fun replaceGeminiApiKey(newRawKey: String): Result<Unit> = vault.replaceGeminiApiKey(newRawKey)
    fun loadGeminiApiKey(): String? = vault.loadGeminiApiKey()
    fun hasGeminiApiKey(): Boolean = vault.hasGeminiApiKey()
    fun getMaskedGeminiKeyPreview(): String? = vault.getMaskedGeminiKeyPreview()
    fun clearGeminiApiKey() = vault.clearGeminiApiKey()

    private fun writeRawSecret(file: File, value: String): Result<Unit> = runCatching {
        val cleaned = value.trim()
        require(cleaned.length >= 8 && !cleaned.contains(" ") && !cleaned.contains("\n")) {
            "App token must be at least 8 characters with no spaces."
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
        val payload = ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size).put(iv).put(encrypted).array()
        val tmp = File(appContext.noBackupFilesDir, "${file.name}.tmp")
        tmp.writeBytes(payload)
        if (!tmp.renameTo(file)) { file.writeBytes(payload); tmp.delete() }
    }

    fun saveBackendAppToken(rawToken: String): Result<Unit> = writeRawSecret(proxyTokenFile, rawToken)
    fun loadBackendAppToken(): String? = proxyVault.loadGeminiApiKey()
    fun hasBackendAppToken(): Boolean = !loadBackendAppToken().isNullOrBlank()
    fun getMaskedBackendAppTokenPreview(): String? = loadBackendAppToken()?.let { CredentialFormat.maskKey(it) }
    fun clearBackendAppToken() = proxyVault.clearGeminiApiKey()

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
        private const val PROXY_TOKEN_FILE_NAME = "nx_cred_proxy.bin"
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
            trimmed == "YOUR_NEW_GOOGLE_GEMINI_API_KEY" ->
                "Replace the placeholder with your real Google AI Studio API key."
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
        return "${trimmed.take(4)}••••••${trimmed.takeLast(4)}"
    }

    fun redactSecrets(text: String, secret: String?): String {
        var sanitized = text
        if (!secret.isNullOrBlank() && secret.length >= 6) {
            sanitized = sanitized.replace(secret, "[REDACTED]")
        }
        sanitized = sanitized.replace(Regex("AIza[0-9A-Za-z_\\-]{16,}"), "[REDACTED_KEY]")
        sanitized = sanitized.replace(Regex("AQ\\.[0-9A-Za-z_\\-]{16,}"), "[REDACTED_KEY]")
        return sanitized
    }
}
