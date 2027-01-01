package com.nexora.learning.core.network

import com.nexora.learning.core.security.CredentialFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

enum class GeminiErrorKind {
    INVALID_KEY,
    QUOTA_EXCEEDED,
    MODEL_UNAVAILABLE,
    NETWORK_ERROR,
    TIMEOUT,
    SERVER_ERROR,
    INVALID_RESPONSE,
    UNCONFIGURED,
}

class GeminiApiException(
    val kind: GeminiErrorKind,
    val statusCode: Int = 0,
    override val message: String,
) : Exception(message)

data class GeminiTurn(
    val role: String, // "user" or "model"
    val text: String,
    val imageBase64: String? = null,
    val imageMimeType: String? = null,
)

data class GeminiTextResponse(
    val text: String,
    val model: String,
)

/**
 * Direct HTTPS client for the Google Gemini REST API (BYOK mode).
 * Security guarantees:
 * - Never embeds or hardcodes any API key.
 * - Transmits credentials strictly in the `x-goog-api-key` HTTP header (never in URLs).
 * - Never attaches HTTP logging interceptors.
 * - Redacts keys from all surfaced error messages.
 */
object GeminiApiClient {
    const val DEFAULT_MODEL = "gemini-2.0-flash"
    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    val SUGGESTED_MODELS = listOf(
        "gemini-2.0-flash",
        "gemini-2.5-flash",
        "gemini-2.5-pro",
        "gemini-1.5-flash",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun normalizeModel(rawModel: String?): String {
        val cleaned = rawModel.orEmpty().trim().removePrefix("models/")
        if (cleaned.isEmpty()) return DEFAULT_MODEL
        // Allow only valid Gemini model identifier characters to prevent URL injection.
        val valid = cleaned.matches(Regex("[a-zA-Z0-9._\\-]{3,64}"))
        return if (valid) cleaned else DEFAULT_MODEL
    }

    fun mapHttpError(statusCode: Int, rawBody: String?, model: String, apiKey: String?): GeminiApiException {
        val serverMsg = runCatching {
            val obj = json.decodeFromString<JsonObject>(rawBody.orEmpty())
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()
        val safeDetail = CredentialFormat.redactSecrets(serverMsg.take(180), apiKey).trim()
        val lower = safeDetail.lowercase()

        return when {
            statusCode == 401 || (statusCode == 400 && ("api key" in lower || "api_key" in lower || "invalid argument" in lower && "key" in lower)) ->
                GeminiApiException(
                    GeminiErrorKind.INVALID_KEY,
                    statusCode,
                    "Invalid Gemini API key. Check your key in Settings → Google Gemini API.",
                )
            statusCode == 403 ->
                GeminiApiException(
                    GeminiErrorKind.INVALID_KEY,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Access denied ($safeDetail). Verify your Gemini API key permissions."
                    else "API key was rejected (HTTP 403). Verify Generative Language API is enabled.",
                )
            statusCode == 404 || ("not found" in lower && "model" in lower) ->
                GeminiApiException(
                    GeminiErrorKind.MODEL_UNAVAILABLE,
                    statusCode,
                    "Model \"$model\" is unavailable for this API key. Pick another model in Gemini Settings.",
                )
            statusCode == 429 || "quota" in lower || "resource exhausted" in lower ->
                GeminiApiException(
                    GeminiErrorKind.QUOTA_EXCEEDED,
                    statusCode,
                    "Gemini quota or rate limit reached (HTTP 429). Wait a moment or check your billing quota.",
                )
            statusCode >= 500 ->
                GeminiApiException(
                    GeminiErrorKind.SERVER_ERROR,
                    statusCode,
                    "Google Gemini is temporarily unavailable (HTTP $statusCode). Please retry.",
                )
            else ->
                GeminiApiException(
                    GeminiErrorKind.SERVER_ERROR,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Gemini error (HTTP $statusCode): $safeDetail"
                    else "Gemini request failed (HTTP $statusCode).",
                )
        }
    }

    suspend fun testConnection(apiKey: String, model: String = DEFAULT_MODEL): Result<String> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        CredentialFormat.validateGeminiKey(cleanedKey)?.let {
            return@withContext Result.failure(GeminiApiException(GeminiErrorKind.INVALID_KEY, 400, it))
        }
        val safeModel = normalizeModel(model)
        val result = generateContentInternal(
            apiKey = cleanedKey,
            model = safeModel,
            systemInstruction = "Respond strictly with OK.",
            turns = listOf(GeminiTurn(role = "user", text = "Ping")),
            temperature = 0.0,
            maxOutputTokens = 8,
            expectJson = false,
        )
        result.map { safeModel }
    }

    suspend fun generateContent(
        apiKey: String,
        model: String = DEFAULT_MODEL,
        systemInstruction: String,
        turns: List<GeminiTurn>,
        temperature: Double = 0.35,
        maxOutputTokens: Int = 2048,
        expectJson: Boolean = false,
    ): Result<GeminiTextResponse> = withContext(Dispatchers.IO) {
        generateContentInternal(
            apiKey = apiKey.trim(),
            model = normalizeModel(model),
            systemInstruction = systemInstruction,
            turns = turns,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            expectJson = expectJson,
        )
    }

    private fun generateContentInternal(
        apiKey: String,
        model: String,
        systemInstruction: String,
        turns: List<GeminiTurn>,
        temperature: Double,
        maxOutputTokens: Int,
        expectJson: Boolean,
    ): Result<GeminiTextResponse> {
        if (apiKey.isEmpty()) {
            return Result.failure(
                GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "No Google Gemini API key configured."),
            )
        }
        val url = "$BASE_URL/models/$model:generateContent"
        val bodyObj = buildJsonObject {
            if (systemInstruction.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemInstruction) })
                    })
                })
            }
            put("contents", buildJsonArray {
                turns.forEach { turn ->
                    add(buildJsonObject {
                        put("role", if (turn.role == "model" || turn.role == "assistant") "model" else "user")
                        put("parts", buildJsonArray {
                            if (!turn.imageBase64.isNullOrBlank() && !turn.imageMimeType.isNullOrBlank()) {
                                add(buildJsonObject {
                                    put("inlineData", buildJsonObject {
                                        put("mimeType", turn.imageMimeType)
                                        put("data", turn.imageBase64)
                                    })
                                })
                            }
                            add(buildJsonObject { put("text", turn.text) })
                        })
                    })
                }
            })
            put("generationConfig", buildJsonObject {
                put("temperature", temperature)
                put("maxOutputTokens", maxOutputTokens)
                if (expectJson) {
                    put("responseMimeType", "application/json")
                }
            })
        }

        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .post(bodyObj.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            httpClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(mapHttpError(resp.code, rawBody, model, apiKey))
                }
                val parsed = runCatching {
                    val root = json.decodeFromString<JsonObject>(rawBody)
                    val candidates = root["candidates"]?.jsonArray ?: JsonArray(emptyList())
                    val first = candidates.firstOrNull()?.jsonObject
                    val parts = first?.get("content")?.jsonObject?.get("parts")?.jsonArray ?: JsonArray(emptyList())
                    parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("").trim()
                }.getOrDefault("")

                if (parsed.isEmpty()) {
                    Result.failure(
                        GeminiApiException(
                            GeminiErrorKind.INVALID_RESPONSE,
                            resp.code,
                            "Gemini returned an empty response. Try rephrasing or switching models.",
                        ),
                    )
                } else {
                    Result.success(GeminiTextResponse(text = parsed, model = model))
                }
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.TIMEOUT,
                    0,
                    "Request timed out while contacting Google Gemini. Check your connection and retry.",
                ),
            )
        } catch (e: UnknownHostException) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.NETWORK_ERROR,
                    0,
                    "No internet connection or DNS error reaching Google Gemini.",
                ),
            )
        } catch (e: IOException) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.NETWORK_ERROR,
                    0,
                    "Network error: ${CredentialFormat.redactSecrets(e.message ?: "unable to reach Gemini", apiKey)}",
                ),
            )
        } catch (e: Exception) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.INVALID_RESPONSE,
                    0,
                    CredentialFormat.redactSecrets(e.message ?: "Unexpected Gemini error.", apiKey),
                ),
            )
        }
    }

    fun stripJsonFences(raw: String): String =
        raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
}
