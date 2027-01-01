package com.nexora.learning

import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.security.CredentialFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureCredentialAndGeminiTest {

    @Test
    fun validatesKeyFormatsWithoutLeaking() {
        assertNotNull(CredentialFormat.validateGeminiKey(""))
        assertNotNull(CredentialFormat.validateGeminiKey("short"))
        assertNotNull(CredentialFormat.validateGeminiKey("has spaces inside key value 123456"))
        assertNull(CredentialFormat.validateGeminiKey("test_placeholder_key_value_for_unit_tests_12345"))
    }

    @Test
    fun masksAndRedactsKeysSafely() {
        val fakeKey = "TESTKEY_FAKE_1234567890_SECRET_END9"
        val masked = CredentialFormat.maskKey(fakeKey)
        assertFalse(masked.contains("FAKE_1234567890"))
        assertTrue(masked.startsWith("TEST"))
        assertTrue(masked.endsWith("END9"))

        val redacted = CredentialFormat.redactSecrets("Error with key $fakeKey in request", fakeKey)
        assertFalse(redacted.contains(fakeKey))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun mapsGeminiHttpErrorsAccurately() {
        val badKey = GeminiApiClient.mapHttpError(
            statusCode = 400,
            rawBody = """{"error":{"message":"API key not valid. Please pass a valid API key."}}""",
            model = "gemini-2.0-flash",
            apiKey = "fake_unit_key_123456789012",
        )
        assertEquals(GeminiErrorKind.INVALID_KEY, badKey.kind)

        val forbidden = GeminiApiClient.mapHttpError(403, "", "gemini-2.0-flash", null)
        assertEquals(GeminiErrorKind.INVALID_KEY, forbidden.kind)

        val missingModel = GeminiApiClient.mapHttpError(404, """{"error":{"message":"Model not found"}}""", "bad-model", null)
        assertEquals(GeminiErrorKind.MODEL_UNAVAILABLE, missingModel.kind)

        val quota = GeminiApiClient.mapHttpError(429, """{"error":{"message":"Resource exhausted"}}""", "gemini-2.0-flash", null)
        assertEquals(GeminiErrorKind.QUOTA_EXCEEDED, quota.kind)

        val serverErr = GeminiApiClient.mapHttpError(503, "", "gemini-2.0-flash", null)
        assertEquals(GeminiErrorKind.SERVER_ERROR, serverErr.kind)
    }

    @Test
    fun normalizesModelIdentifiersSafely() {
        assertEquals("gemini-2.5-flash", GeminiApiClient.normalizeModel("models/gemini-2.5-flash"))
        assertEquals(GeminiApiClient.DEFAULT_MODEL, GeminiApiClient.normalizeModel("../evil?key=1"))
        assertEquals(GeminiApiClient.DEFAULT_MODEL, GeminiApiClient.normalizeModel(""))
    }
}
