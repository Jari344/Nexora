package com.nexora.learning.core.network

import com.nexora.learning.core.security.CredentialFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class GeminiErrorKind(val label: String) {
    INVALID_KEY("Authentication Error"),
    PERMISSION_DENIED("Permissions Error"),
    QUOTA_EXCEEDED("Quota Exceeded"),
    MODEL_UNAVAILABLE("Model Unavailable"),
    ENDPOINT_ERROR("Endpoint Error"),
    NETWORK_ERROR("Network Error"),
    TIMEOUT("Timeout"),
    SERVER_ERROR("Server Error"),
    INVALID_RESPONSE("Invalid Response"),
    UNCONFIGURED("Not Configured"),
}

class GeminiApiException(
    val kind: GeminiErrorKind,
    val statusCode: Int = 0,
    override val message: String,
) : Exception(message)

@Serializable
data class DiscoveredGeminiModel(
    val id: String,
    val displayName: String,
    val description: String = "",
    val inputTokenLimit: Int = 0,
    val outputTokenLimit: Int = 0,
    val supportedMethods: List<String> = emptyList(),
    val isCandidateHint: Boolean = false,
)

data class ModelProbeFailure(
    val modelId: String,
    val errorKind: GeminiErrorKind,
    val message: String,
)

data class ModelDiscoveryResult(
    val ok: Boolean,
    val availableModels: List<DiscoveredGeminiModel> = emptyList(),
    val verifiedModels: List<String> = emptyList(),
    val fastModel: String = "",
    val strongModel: String = "",
    val errorKind: GeminiErrorKind? = null,
    val message: String = "",
    val probeFailures: List<ModelProbeFailure> = emptyList(),
)

data class GeminiTurn(
    val role: String, // "user" or "model"
    val text: String,
    val imageBase64: String? = null,
    val imageMimeType: String? = null,
)

data class GeminiTextResponse(
    val text: String,
    val model: String,
    val finishReason: String = "",
)

/**
 * Repaired direct HTTPS client for the Google Gemini REST API (v1beta).
 * Key repairs over v1:
 * - Dynamic model discovery via GET /v1beta/models (paginated, header-only auth).
 * - Filters out `thought: true` parts so thinking-enabled models never corrupt text/JSON output.
 * - Uses maxOutputTokens=256 during connection probes so thinking models don't return empty text.
 * - Surfaces exact finishReason / blockReason diagnostics when output is empty.
 * - Classifies auth, permissions, quota, endpoint, model availability, network, and timeout cleanly.
 * - Redacts credentials from every surfaced message. Never attaches HTTP logging interceptors.
 */
object GeminiApiClient {
    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

    /**
     * Candidate hints requested for investigation — NEVER used unless returned by the live
     * Gemini API models.list endpoint AND verified by a real generateContent probe.
     */
    val CANDIDATE_MODEL_HINTS = listOf(
        "gemini-helium",
        "gemini-4-hydrogen",
        "gemini-4-argon",
        "gemini-3.8-flash",
    )

    private val NON_TEXT_KEYWORDS = listOf(
        "embedding", "embed-", "imagen", "veo", "aqa", "tts", "audio",
        "lyria", "robotics", "computer-use", "whisper", "transcribe",
        "image-generation", "native-audio", "live",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val activeStreamCall = AtomicReference<Call?>(null)

    fun cancelActiveStream() {
        activeStreamCall.getAndSet(null)?.cancel()
    }

    fun buildStreamUrl(model: String): String =
        "$BASE_URL/models/${normalizeModel(model)}:streamGenerateContent?alt=sse"

    /**
     * Validates a Gemini model identifier against safe URL characters without falling back
     * to a blindly hardcoded deprecated model name.
     */
    fun normalizeModel(rawModel: String?): String {
        val cleaned = rawModel.orEmpty().trim().removePrefix("models/")
        if (cleaned.isEmpty()) return ""
        return if (cleaned.matches(Regex("[a-zA-Z0-9._\\-]{3,80}"))) cleaned else ""
    }

    fun parseModelsPage(rawJson: String): Pair<List<DiscoveredGeminiModel>, String?> {
        val root = json.decodeFromString<JsonObject>(rawJson)
        val arr = root["models"]?.jsonArray ?: JsonArray(emptyList())
        val nextToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val models = arr.mapNotNull { elem ->
            val obj = elem.jsonObject
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val id = normalizeModel(rawName)
            if (id.isEmpty()) return@mapNotNull null
            val methods = obj["supportedGenerationMethods"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            if ("generateContent" !in methods) return@mapNotNull null
            val lowerId = id.lowercase()
            val display = obj["displayName"]?.jsonPrimitive?.contentOrNull?.ifBlank { id } ?: id
            val lowerDisplay = display.lowercase()
            if (NON_TEXT_KEYWORDS.any { it in lowerId || it in lowerDisplay }) return@mapNotNull null
            if (!lowerId.startsWith("gemini") && !lowerId.startsWith("gemma")) return@mapNotNull null
            DiscoveredGeminiModel(
                id = id,
                displayName = display,
                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                inputTokenLimit = obj["inputTokenLimit"]?.jsonPrimitive?.intOrNull ?: 0,
                outputTokenLimit = obj["outputTokenLimit"]?.jsonPrimitive?.intOrNull ?: 0,
                supportedMethods = methods,
                isCandidateHint = CANDIDATE_MODEL_HINTS.any { lowerId == it || lowerId.startsWith("$it-") },
            )
        }
        return models to nextToken
    }

    /**
     * Ranks discovered models into two ordered lists:
     * 1. Fast general-purpose candidates (for lessons, discovery, practice, quizzes).
     * 2. Strong reasoning candidates (for complex explanations, doubts, final projects).
     */
    fun rankFastModels(models: List<DiscoveredGeminiModel>): List<String> =
        models.sortedWith(
            compareByDescending<DiscoveredGeminiModel> { m ->
                val l = m.id.lowercase()
                when {
                    l == "gemini-3.8-flash" -> 220
                    l == "gemini-helium" -> 215
                    l == "gemini-4-hydrogen" -> 210
                    l == "gemini-4-argon" -> 205
                    "flash" in l && "lite" !in l && "exp" !in l && "preview" !in l -> 95
                    "flash" in l && "lite" !in l -> 88
                    "flash-lite" in l -> 78
                    "pro" in l && "preview" !in l && "exp" !in l -> 70
                    "pro" in l -> 62
                    l.startsWith("gemini-") -> 50
                    else -> 20
                } + versionBonus(l) - penaltyForOldOrPreview(l)
            }.thenByDescending { it.outputTokenLimit },
        ).map { it.id }.distinct()

    fun rankStrongModels(models: List<DiscoveredGeminiModel>): List<String> =
        models.sortedWith(
            compareByDescending<DiscoveredGeminiModel> { m ->
                val l = m.id.lowercase()
                when {
                    l == "gemini-4-argon" -> 225
                    l == "gemini-helium" -> 220
                    l == "gemini-4-hydrogen" -> 215
                    l == "gemini-3.8-flash" -> 205
                    "pro" in l && "exp" !in l && "preview" !in l -> 96
                    "pro" in l -> 88
                    "flash" in l && "lite" !in l && "preview" !in l && "exp" !in l -> 80
                    "flash" in l -> 72
                    l.startsWith("gemini-") -> 50
                    else -> 20
                } + versionBonus(l) - penaltyForOldOrPreview(l)
            }.thenByDescending { it.outputTokenLimit },
        ).map { it.id }.distinct()

    private fun versionBonus(lowerId: String): Int {
        val m = Regex("gemini-(\\d+)(?:\\.(\\d+))?").find(lowerId) ?: return 0
        val major = m.groupValues[1].toIntOrNull() ?: 0
        val minor = m.groupValues[2].toIntOrNull() ?: 0
        return major * 10 + minor
    }

    private fun penaltyForOldOrPreview(lowerId: String): Int {
        var p = 0
        if ("deprecated" in lowerId || "legacy" in lowerId) p += 40
        if ("exp" in lowerId || "experimental" in lowerId) p += 8
        if ("-001" in lowerId) p += 4
        if ("tuning" in lowerId) p += 30
        if ("gemini-1.0" in lowerId) p += 35
        return p
    }

    /**
     * Parses visible assistant text from a standard generateContent response JSON,
     * skipping internal reasoning (`thought: true`) parts and returning finish/block diagnostics.
     */
    fun parseGenerateResponse(rawBody: String): Triple<String, String, String?> {
        val root = json.decodeFromString<JsonObject>(rawBody)
        val blockReason = root["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
        val candidates = root["candidates"]?.jsonArray ?: JsonArray(emptyList())
        val first = candidates.firstOrNull()?.jsonObject
        val finishReason = first?.get("finishReason")?.jsonPrimitive?.contentOrNull.orEmpty()
        val parts = first?.get("content")?.jsonObject?.get("parts")?.jsonArray ?: JsonArray(emptyList())
        val visibleText = parts.mapNotNull { elem ->
            val obj = elem.jsonObject
            if (obj["thought"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
            obj["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("").trim()
        return Triple(visibleText, finishReason, blockReason)
    }

    fun extractTextFromSseData(dataJson: String): String =
        runCatching {
            val (text, _, _) = parseGenerateResponse(dataJson)
            text
        }.getOrDefault("")

    fun mapHttpError(statusCode: Int, rawBody: String?, model: String, apiKey: String?): GeminiApiException {
        val serverMsg = runCatching {
            val obj = json.decodeFromString<JsonObject>(rawBody.orEmpty())
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()
        val serverStatus = runCatching {
            val obj = json.decodeFromString<JsonObject>(rawBody.orEmpty())
            obj["error"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()

        val safeDetail = CredentialFormat.redactSecrets(serverMsg.take(240), apiKey).trim()
        val lower = safeDetail.lowercase()

        return when {
            statusCode == 401 || (statusCode == 400 && ("api key" in lower || "api_key" in lower || "unauthenticated" in serverStatus.lowercase())) ->
                GeminiApiException(
                    GeminiErrorKind.INVALID_KEY,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Authentication failed: $safeDetail"
                    else "Invalid Gemini API key. Verify your key in AI Configuration.",
                )
            statusCode == 403 ->
                GeminiApiException(
                    GeminiErrorKind.PERMISSION_DENIED,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Permission denied (HTTP 403): $safeDetail"
                    else "Permission denied (HTTP 403). Enable the Generative Language API and verify key restrictions.",
                )
            statusCode == 404 && ("model" in lower || model.isNotBlank()) ->
                GeminiApiException(
                    GeminiErrorKind.MODEL_UNAVAILABLE,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Model \"$model\" unavailable: $safeDetail"
                    else "Model \"$model\" was not found for this API key. Run Discover & Verify Models.",
                )
            statusCode == 404 ->
                GeminiApiException(
                    GeminiErrorKind.ENDPOINT_ERROR,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Endpoint error (HTTP 404): $safeDetail"
                    else "Gemini API endpoint returned HTTP 404.",
                )
            statusCode == 429 || "quota" in lower || "resource exhausted" in lower || serverStatus == "RESOURCE_EXHAUSTED" ->
                GeminiApiException(
                    GeminiErrorKind.QUOTA_EXCEEDED,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Quota or rate limit reached (HTTP 429): $safeDetail"
                    else "Gemini quota or rate limit reached (HTTP 429). Check Google AI Studio billing/quota and retry.",
                )
            statusCode == 400 && ("not supported" in lower || "model" in lower) ->
                GeminiApiException(
                    GeminiErrorKind.MODEL_UNAVAILABLE,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Model \"$model\" rejected request: $safeDetail"
                    else "Model \"$model\" does not support this request.",
                )
            statusCode in listOf(502, 503, 504) ->
                GeminiApiException(
                    GeminiErrorKind.SERVER_ERROR,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Gemini service unavailable (HTTP $statusCode): $safeDetail"
                    else "Google Gemini service is temporarily unavailable (HTTP $statusCode). Please retry.",
                )
            statusCode >= 500 ->
                GeminiApiException(
                    GeminiErrorKind.SERVER_ERROR,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Gemini server error (HTTP $statusCode): $safeDetail"
                    else "Google Gemini server error (HTTP $statusCode). Please retry.",
                )
            else ->
                GeminiApiException(
                    GeminiErrorKind.ENDPOINT_ERROR,
                    statusCode,
                    if (safeDetail.isNotBlank()) "Gemini API error (HTTP $statusCode): $safeDetail"
                    else "Gemini request failed (HTTP $statusCode).",
                )
        }
    }

    /**
     * Step 1–2 of repair: Calls the official Gemini models.list endpoint (paginated)
     * using header-only authentication and filters for content-generation capable models.
     */
    suspend fun listAvailableModels(apiKey: String): Result<List<DiscoveredGeminiModel>> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        CredentialFormat.validateGeminiKey(cleanedKey)?.let {
            return@withContext Result.failure(GeminiApiException(GeminiErrorKind.INVALID_KEY, 400, it))
        }

        val collected = mutableListOf<DiscoveredGeminiModel>()
        var pageToken: String? = null
        var pagesFetched = 0

        try {
            do {
                val urlBuilder = "$BASE_URL/models".toHttpUrl().newBuilder()
                    .addQueryParameter("pageSize", "100")
                if (!pageToken.isNullOrBlank()) {
                    urlBuilder.addQueryParameter("pageToken", pageToken)
                }
                val req = Request.Builder()
                    .url(urlBuilder.build())
                    .header("x-goog-api-key", cleanedKey)
                    .get()
                    .build()

                probeClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(mapHttpError(resp.code, body, "", cleanedKey))
                    }
                    val (pageModels, next) = runCatching { parseModelsPage(body) }.getOrElse { err ->
                        return@withContext Result.failure(
                            GeminiApiException(
                                GeminiErrorKind.INVALID_RESPONSE,
                                resp.code,
                                "Unable to parse Gemini models list: ${CredentialFormat.redactSecrets(err.message ?: "invalid JSON", cleanedKey)}",
                            ),
                        )
                    }
                    collected.addAll(pageModels)
                    pageToken = next
                }
                pagesFetched += 1
            } while (!pageToken.isNullOrBlank() && pagesFetched < 4)

            Result.success(collected.distinctBy { it.id })
        } catch (e: SocketTimeoutException) {
            Result.failure(GeminiApiException(GeminiErrorKind.TIMEOUT, 0, "Timed out while listing Gemini models. Check your internet connection."))
        } catch (e: UnknownHostException) {
            Result.failure(GeminiApiException(GeminiErrorKind.NETWORK_ERROR, 0, "No internet connection or DNS error reaching generativelanguage.googleapis.com."))
        } catch (e: IOException) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.NETWORK_ERROR,
                    0,
                    "Network error while discovering models: ${CredentialFormat.redactSecrets(e.message ?: "connection failed", cleanedKey)}",
                ),
            )
        }
    }

    /**
     * Full automatic model discovery and live verification pipeline:
     * 1. Queries official GET /v1beta/models.
     * 2. Filters for generateContent-capable text/multimodal Gemini models.
     * 3. Ranks fast & strong candidates (prioritizing user hints only if actually returned).
     * 4. Probes candidates with a small real generateContent request (maxOutputTokens=256).
     * 5. Selects verified fastModel and strongModel.
     * 6. Returns exact honest API errors if no model succeeds.
     */
    suspend fun discoverAndVerifyModels(
        apiKey: String,
        preferredModel: String? = null,
        maxProbes: Int = 6,
    ): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        val listResult = listAvailableModels(cleanedKey)
        if (listResult.isFailure) {
            val err = listResult.exceptionOrNull() as? GeminiApiException
            return@withContext ModelDiscoveryResult(
                ok = false,
                errorKind = err?.kind ?: GeminiErrorKind.NETWORK_ERROR,
                message = err?.message ?: listResult.exceptionOrNull()?.message ?: "Failed to list Gemini models.",
            )
        }

        val available = listResult.getOrThrow()
        if (available.isEmpty()) {
            return@withContext ModelDiscoveryResult(
                ok = false,
                errorKind = GeminiErrorKind.MODEL_UNAVAILABLE,
                message = "The Gemini API returned zero generateContent-compatible models for this API key.",
            )
        }

        val fastRanked = rankFastModels(available)
        val strongRanked = rankStrongModels(available)
        val cleanPref = normalizeModel(preferredModel)

        val probeOrder = buildList {
            if (cleanPref.isNotEmpty() && available.any { it.id == cleanPref }) add(cleanPref)
            fastRanked.take(4).forEach { if (it !in this) add(it) }
            strongRanked.take(3).forEach { if (it !in this) add(it) }
        }.take(maxProbes.coerceIn(1, 10))

        val verified = mutableListOf<String>()
        val failures = mutableListOf<ModelProbeFailure>()
        var verifiedFast = ""
        var verifiedStrong = ""

        for (candidate in probeOrder) {
            // Stop once we have both a fast candidate and a distinct strong candidate verified
            if (verifiedFast.isNotEmpty() && verifiedStrong.isNotEmpty() && verified.size >= 2) break
            val probe = generateContentInternal(
                client = probeClient,
                apiKey = cleanedKey,
                model = candidate,
                systemInstruction = "Reply briefly with OK.",
                turns = listOf(GeminiTurn(role = "user", text = "Ping")),
                temperature = 0.0,
                maxOutputTokens = 256,
                expectJson = false,
            )
            if (probe.isSuccess) {
                verified.add(candidate)
                if (verifiedFast.isEmpty() && candidate in fastRanked.take(6)) {
                    verifiedFast = candidate
                }
                if (verifiedStrong.isEmpty() && candidate in strongRanked.take(4)) {
                    verifiedStrong = candidate
                }
            } else {
                val err = probe.exceptionOrNull() as? GeminiApiException
                val kind = err?.kind ?: GeminiErrorKind.INVALID_RESPONSE
                failures.add(
                    ModelProbeFailure(
                        modelId = candidate,
                        errorKind = kind,
                        message = err?.message ?: probe.exceptionOrNull()?.message ?: "Probe failed.",
                    ),
                )
                // If authentication/permission itself failed, abort remaining probes immediately.
                if (kind == GeminiErrorKind.INVALID_KEY || kind == GeminiErrorKind.PERMISSION_DENIED) {
                    return@withContext ModelDiscoveryResult(
                        ok = false,
                        availableModels = available,
                        errorKind = kind,
                        message = err?.message ?: "API key authentication failed.",
                        probeFailures = failures,
                    )
                }
            }
        }

        if (verified.isEmpty()) {
            val primaryFail = failures.firstOrNull()
            return@withContext ModelDiscoveryResult(
                ok = false,
                availableModels = available,
                errorKind = primaryFail?.errorKind ?: GeminiErrorKind.MODEL_UNAVAILABLE,
                message = buildString {
                    append("Listed ${available.size} model(s), but none passed live generation test. ")
                    if (primaryFail != null) append("First error (${primaryFail.modelId}): ${primaryFail.message}")
                },
                probeFailures = failures,
            )
        }

        // Choose best fast and best strong strictly from verified models
        val bestFast = verifiedFast.ifBlank {
            fastRanked.firstOrNull { it in verified } ?: verified.first()
        }
        val bestStrong = strongRanked.firstOrNull { it in verified }
            ?: verifiedStrong.ifBlank { bestFast }

        ModelDiscoveryResult(
            ok = true,
            availableModels = available,
            verifiedModels = verified.distinct(),
            fastModel = bestFast,
            strongModel = bestStrong,
            message = "Verified ${verified.size} working model(s) from ${available.size} available. Fast: $bestFast · Strong: $bestStrong",
            probeFailures = failures,
        )
    }

    suspend fun testConnection(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        CredentialFormat.validateGeminiKey(cleanedKey)?.let {
            return@withContext Result.failure(GeminiApiException(GeminiErrorKind.INVALID_KEY, 400, it))
        }
        val safeModel = normalizeModel(model)
        if (safeModel.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(GeminiErrorKind.MODEL_UNAVAILABLE, 400, "No model selected. Run Discover & Verify Models first."),
            )
        }
        generateContentInternal(
            client = probeClient,
            apiKey = cleanedKey,
            model = safeModel,
            systemInstruction = "Reply strictly with OK.",
            turns = listOf(GeminiTurn(role = "user", text = "Ping")),
            temperature = 0.0,
            maxOutputTokens = 256,
            expectJson = false,
        ).map { safeModel }
    }

    suspend fun generateContent(
        apiKey: String,
        model: String,
        systemInstruction: String,
        turns: List<GeminiTurn>,
        temperature: Double = 0.35,
        maxOutputTokens: Int = 4096,
        expectJson: Boolean = false,
    ): Result<GeminiTextResponse> = withContext(Dispatchers.IO) {
        val safeModel = normalizeModel(model)
        if (safeModel.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(GeminiErrorKind.MODEL_UNAVAILABLE, 0, "No verified Gemini model configured. Open AI Configuration and discover models."),
            )
        }
        generateContentInternal(
            client = httpClient,
            apiKey = apiKey.trim(),
            model = safeModel,
            systemInstruction = systemInstruction,
            turns = turns,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            expectJson = expectJson,
        )
    }

    private fun generateContentInternal(
        client: OkHttpClient,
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
            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(mapHttpError(resp.code, rawBody, model, apiKey))
                }
                val (parsed, finishReason, blockReason) = runCatching {
                    parseGenerateResponse(rawBody)
                }.getOrElse { err ->
                    return Result.failure(
                        GeminiApiException(
                            GeminiErrorKind.INVALID_RESPONSE,
                            resp.code,
                            "Malformed Gemini JSON response: ${CredentialFormat.redactSecrets(err.message ?: "parse error", apiKey)}",
                        ),
                    )
                }

                if (parsed.isEmpty()) {
                    val detail = when {
                        !blockReason.isNullOrBlank() -> "Request blocked ($blockReason)."
                        finishReason.equals("MAX_TOKENS", ignoreCase = true) ->
                            "Model \"$model\" hit maxOutputTokens before emitting text (try a larger budget or a non-thinking fast model)."
                        finishReason.isNotBlank() && !finishReason.equals("STOP", ignoreCase = true) ->
                            "Generation stopped with reason: $finishReason."
                        else -> "Gemini returned an empty response."
                    }
                    Result.failure(GeminiApiException(GeminiErrorKind.INVALID_RESPONSE, resp.code, detail))
                } else {
                    Result.success(GeminiTextResponse(text = parsed, model = model, finishReason = finishReason))
                }
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(
                GeminiApiException(
                    GeminiErrorKind.TIMEOUT,
                    0,
                    "Request timed out while contacting Google Gemini ($model). Check your connection and retry.",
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

    /**
     * Streams live tokens from Google Gemini via Server-Sent Events (`?alt=sse`) using header-only auth.
     */
    suspend fun streamGenerateContent(
        apiKey: String,
        model: String,
        systemInstruction: String,
        turns: List<GeminiTurn>,
        temperature: Double = 0.4,
        maxOutputTokens: Int = 2400,
        onDelta: (String) -> Unit,
    ): Result<GeminiTextResponse> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "No Google Gemini API key configured."),
            )
        }
        val safeModel = normalizeModel(model)
        if (safeModel.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(GeminiErrorKind.MODEL_UNAVAILABLE, 0, "No verified Gemini model configured. Run Discover & Verify Models."),
            )
        }
        cancelActiveStream()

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
            })
        }

        val req = Request.Builder()
            .url(buildStreamUrl(safeModel))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", cleanedKey)
            .post(bodyObj.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val call = httpClient.newCall(req)
        activeStreamCall.set(call)
        val accumulated = StringBuilder()

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    return@withContext Result.failure(mapHttpError(resp.code, errBody, safeModel, cleanedKey))
                }
                val source = resp.body?.source() ?: return@withContext Result.failure(
                    GeminiApiException(GeminiErrorKind.INVALID_RESPONSE, resp.code, "Empty stream from Google Gemini."),
                )
                while (!source.exhausted() && !call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val payload = line.removePrefix("data:").trim()
                        if (payload.isEmpty() || payload == "[DONE]") continue
                        val chunk = extractTextFromSseData(payload)
                        if (chunk.isNotEmpty()) {
                            accumulated.append(chunk)
                            onDelta(chunk)
                        }
                    }
                }
                val finalText = accumulated.toString().trim()
                if (finalText.isEmpty() && !call.isCanceled()) {
                    Result.failure(
                        GeminiApiException(
                            GeminiErrorKind.INVALID_RESPONSE,
                            resp.code,
                            "Gemini returned an empty stream from \"$safeModel\". Try re-verifying models in AI Configuration.",
                        ),
                    )
                } else {
                    Result.success(GeminiTextResponse(text = finalText, model = safeModel))
                }
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(GeminiApiException(GeminiErrorKind.TIMEOUT, 0, "Request timed out while contacting Google Gemini."))
        } catch (e: UnknownHostException) {
            Result.failure(GeminiApiException(GeminiErrorKind.NETWORK_ERROR, 0, "No internet connection reaching Google Gemini."))
        } catch (e: IOException) {
            if (call.isCanceled()) {
                Result.success(GeminiTextResponse(text = accumulated.toString(), model = safeModel))
            } else {
                Result.failure(
                    GeminiApiException(
                        GeminiErrorKind.NETWORK_ERROR,
                        0,
                        "Network error: ${CredentialFormat.redactSecrets(e.message ?: "unable to reach Gemini", cleanedKey)}",
                    ),
                )
            }
        } finally {
            activeStreamCall.compareAndSet(call, null)
        }
    }

    /**
     * Extracts clean JSON object/array payload from raw LLM text, handling markdown code fences
     * and stray preamble/postamble text safely.
     */
    fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
            .replace(Regex("^```(?:json|JSON)?\\s*"), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) return trimmed
        val firstObj = trimmed.indexOf('{')
        val lastObj = trimmed.lastIndexOf('}')
        val firstArr = trimmed.indexOf('[')
        val lastArr = trimmed.lastIndexOf(']')
        return when {
            firstArr >= 0 && lastArr > firstArr && (firstObj < 0 || firstArr < firstObj) ->
                trimmed.substring(firstArr, lastArr + 1)
            firstObj >= 0 && lastObj > firstObj ->
                trimmed.substring(firstObj, lastObj + 1)
            else -> trimmed
        }
    }
}
