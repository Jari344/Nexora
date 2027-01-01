package com.nexora.learning

import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.security.CredentialFormat
import com.nexora.learning.core.security.CredentialVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureCredentialAndGeminiTest {

    @Test
    fun validatesKeyFormatsAndRejectsPlaceholder() {
        assertNotNull(CredentialFormat.validateGeminiKey(""))
        assertNotNull(CredentialFormat.validateGeminiKey("YOUR_NEW_GOOGLE_GEMINI_API_KEY"))
        assertNotNull(CredentialFormat.validateGeminiKey("short"))
        assertNotNull(CredentialFormat.validateGeminiKey("has spaces inside key value 123456"))
        assertNull(CredentialFormat.validateGeminiKey("test_placeholder_key_value_for_unit_tests_12345"))
    }

    @Test
    fun supportsFullKeySaveReplaceAndRemovalLifecycle() {
        var backingBytes: ByteArray? = null
        val vault = CredentialVault(
            encrypt = { plain -> ByteArray(plain.size) { i -> (plain[i].toInt() xor 0x5A).toByte() } },
            decrypt = { cipher -> ByteArray(cipher.size) { i -> (cipher[i].toInt() xor 0x5A).toByte() } },
            writeBytes = { backingBytes = it },
            readBytes = { backingBytes },
            wipeAndDelete = { backingBytes = null },
        )

        val keyA = "TEST_KEY_ALPHA_1111222233334444_AAA1"
        val keyB = "TEST_KEY_BRAVO_5555666677778888_BBB2"

        assertFalse(vault.hasGeminiApiKey())
        assertNull(vault.loadGeminiApiKey())
        assertTrue(vault.saveGeminiApiKey(keyA).isSuccess)
        assertTrue(vault.hasGeminiApiKey())
        assertEquals(keyA, vault.loadGeminiApiKey())
        assertFalse(String(backingBytes!!, Charsets.UTF_8).contains("ALPHA"))
        assertTrue(vault.getMaskedGeminiKeyPreview()!!.endsWith("AAA1"))

        assertTrue(vault.replaceGeminiApiKey(keyB).isSuccess)
        assertEquals(keyB, vault.loadGeminiApiKey())
        assertNotEquals(keyA, vault.loadGeminiApiKey())
        assertTrue(vault.getMaskedGeminiKeyPreview()!!.endsWith("BBB2"))

        assertTrue(vault.replaceGeminiApiKey("YOUR_NEW_GOOGLE_GEMINI_API_KEY").isFailure)
        assertEquals(keyB, vault.loadGeminiApiKey())

        vault.clearGeminiApiKey()
        assertFalse(vault.hasGeminiApiKey())
        assertNull(vault.loadGeminiApiKey())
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
            model = "gemini-test",
            apiKey = "fake_unit_key_123456789012",
        )
        assertEquals(GeminiErrorKind.INVALID_KEY, badKey.kind)

        val forbidden = GeminiApiClient.mapHttpError(403, "", "gemini-test", null)
        assertEquals(GeminiErrorKind.PERMISSION_DENIED, forbidden.kind)

        val missingModel = GeminiApiClient.mapHttpError(404, """{"error":{"message":"Model not found"}}""", "bad-model", null)
        assertEquals(GeminiErrorKind.MODEL_UNAVAILABLE, missingModel.kind)

        val quota = GeminiApiClient.mapHttpError(429, """{"error":{"message":"Resource exhausted"}}""", "gemini-test", null)
        assertEquals(GeminiErrorKind.QUOTA_EXCEEDED, quota.kind)

        val unavailable503 = GeminiApiClient.mapHttpError(503, "", "gemini-test", null)
        assertEquals(GeminiErrorKind.SERVER_ERROR, unavailable503.kind)
        assertTrue(unavailable503.message.lowercase().contains("unavailable"))
    }

    @Test
    fun parsesModelsListFilteringAndRanksFastVsStrong() {
        val pageJson = """
            {
              "models": [
                {"name":"models/text-embedding-004","displayName":"Embedding","supportedGenerationMethods":["embedContent"]},
                {"name":"models/imagen-3.0-generate-002","displayName":"Imagen","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","outputTokenLimit":65536,"supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-pro","displayName":"Gemini 2.5 Pro","outputTokenLimit":65536,"supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-helium","displayName":"Gemini Helium","outputTokenLimit":65536,"supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash-tts","displayName":"Flash TTS","supportedGenerationMethods":["generateContent"]}
              ],
              "nextPageToken": "page2"
            }
        """.trimIndent()

        val (models, nextToken) = GeminiApiClient.parseModelsPage(pageJson)
        assertEquals("page2", nextToken)
        val ids = models.map { it.id }
        assertTrue("gemini-2.5-flash" in ids)
        assertTrue("gemini-2.5-pro" in ids)
        assertTrue("gemini-helium" in ids)
        assertFalse("text-embedding-004" in ids)
        assertFalse("imagen-3.0-generate-002" in ids)
        assertFalse("gemini-2.5-flash-tts" in ids)
        assertTrue(models.first { it.id == "gemini-helium" }.isCandidateHint)

        val fast = GeminiApiClient.rankFastModels(models)
        val strong = GeminiApiClient.rankStrongModels(models)
        assertEquals("gemini-helium", fast.first())
        assertEquals("gemini-helium", strong.first())
    }

    @Test
    fun filtersThoughtPartsAndSurfacesFinishReason() {
        val thinkingJson = """
            {
              "candidates": [{
                "finishReason": "STOP",
                "content": {
                  "parts": [
                    {"thought": true, "text": "Internal reasoning step..."},
                    {"text": "{\"ok\":true}"}
                  ]
                }
              }]
            }
        """.trimIndent()
        val (visible, reason, block) = GeminiApiClient.parseGenerateResponse(thinkingJson)
        assertEquals("""{"ok":true}""", visible)
        assertEquals("STOP", reason)
        assertNull(block)

        val blockedJson = """{"promptFeedback":{"blockReason":"SAFETY"},"candidates":[]}"""
        val (empty, _, blockReason) = GeminiApiClient.parseGenerateResponse(blockedJson)
        assertEquals("", empty)
        assertEquals("SAFETY", blockReason)
    }

    @Test
    fun buildsSafeStreamUrlsParsesSseAndStripsJsonFences() {
        val streamUrl = GeminiApiClient.buildStreamUrl("models/gemini-2.5-flash")
        assertTrue(streamUrl.startsWith("https://generativelanguage.googleapis.com/"))
        assertTrue(streamUrl.endsWith("/models/gemini-2.5-flash:streamGenerateContent?alt=sse"))
        assertFalse(streamUrl.contains("key="))

        val chunk = GeminiApiClient.extractTextFromSseData(
            """{"candidates":[{"content":{"parts":[{"thought":true,"text":"hmm"},{"text":"Step 1: "},{"text":"compute slope."}]}}]}""",
        )
        assertEquals("Step 1: compute slope.", chunk)

        val stripped = GeminiApiClient.stripJsonFences("Sure! Here is your JSON:\n```json\n{\"title\":\"Python\"}\n```\nEnjoy!")
        assertEquals("""{"title":"Python"}""", stripped)
    }

    @Test
    fun normalizesModelIdentifiersWithoutHardcodedFallback() {
        assertEquals("gemini-2.5-flash", GeminiApiClient.normalizeModel("models/gemini-2.5-flash"))
        assertEquals("", GeminiApiClient.normalizeModel("../evil?key=1"))
        assertEquals("", GeminiApiClient.normalizeModel(""))
    }
}
