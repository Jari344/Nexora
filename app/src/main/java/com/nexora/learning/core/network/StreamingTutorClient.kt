package com.nexora.learning.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

sealed class StreamEvent {
    data class Delta(val text: String) : StreamEvent()
    data class Done(val response: TutorChatResponse) : StreamEvent()
    data class Failure(val message: String, val statusCode: Int = 502, val code: String = "") : StreamEvent()
}

/**
 * True Server-Sent Events (SSE) streaming client backed by OkHttp with instant cancellation.
 * Guarantees no duplicate concurrent requests via AtomicReference active-call tracking.
 */
object StreamingTutorClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Volatile
    private var appTokenProvider: () -> String? = { null }

    fun setAppTokenProvider(provider: () -> String?) {
        appTokenProvider = provider
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val token = appTokenProvider()?.trim()
                val req = if (!token.isNullOrEmpty()) {
                    chain.request().newBuilder().header("X-Nexora-Token", token).build()
                } else {
                    chain.request()
                }
                chain.proceed(req)
            }
            .retryOnConnectionFailure(false)
            .build()
    }

    private val activeCall = AtomicReference<Call?>(null)

    fun cancelActive() {
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun stream(
        rawBaseUrl: String,
        request: TutorChatRequest,
        onEvent: (StreamEvent) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val base = ApiClientFactory.normalizeAndValidateUrl(rawBaseUrl)
        if (base == null) {
            onEvent(StreamEvent.Failure("Invalid backend URL. Use https:// for remote servers."))
            return@withContext
        }
        cancelActive()
        val bodyStr = json.encodeToString(request)
        val httpReq = Request.Builder()
            .url("${base}api/tutor/stream")
            .header("Accept", "text/event-stream")
            .post(bodyStr.toRequestBody("application/json".toMediaType()))
            .build()
        val call = client.newCall(httpReq)
        activeCall.set(call)

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    onEvent(StreamEvent.Failure("Server returned HTTP ${resp.code}", resp.code))
                    return@withContext
                }
                val source = resp.body?.source() ?: run {
                    onEvent(StreamEvent.Failure("Empty streaming response body."))
                    return@withContext
                }
                var currentEvent = "message"
                var gotDone = false
                while (!source.exhausted() && !call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> {
                            val data = line.removePrefix("data:").trim()
                            if (data.isEmpty()) continue
                            when (currentEvent) {
                                "delta" -> {
                                    runCatching {
                                        val obj = json.decodeFromString<JsonObject>(data)
                                        obj["text"]?.jsonPrimitive?.content.orEmpty()
                                    }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                                        onEvent(StreamEvent.Delta(it))
                                    }
                                }
                                "done" -> {
                                    gotDone = true
                                    val parsed = runCatching {
                                        json.decodeFromString<TutorChatResponse>(data)
                                    }.getOrNull()
                                    if (parsed != null) onEvent(StreamEvent.Done(parsed))
                                }
                                "error" -> {
                                    gotDone = true
                                    val obj = runCatching { json.decodeFromString<JsonObject>(data) }.getOrNull()
                                    val msg = obj?.get("error")?.jsonPrimitive?.content ?: "Streaming error"
                                    val code = obj?.get("code")?.jsonPrimitive?.content.orEmpty()
                                    val status = obj?.get("statusCode")?.jsonPrimitive?.content?.toIntOrNull() ?: 502
                                    onEvent(StreamEvent.Failure(msg, status, code))
                                }
                            }
                        }
                    }
                }
                if (!gotDone && !call.isCanceled()) {
                    onEvent(StreamEvent.Failure("Stream ended unexpectedly."))
                }
            }
        } catch (e: IOException) {
            if (!call.isCanceled()) {
                onEvent(StreamEvent.Failure(e.message ?: "Network error during streaming."))
            }
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }
}
