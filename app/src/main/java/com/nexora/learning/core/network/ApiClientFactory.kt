package com.nexora.learning.core.network

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Creates Retrofit clients strictly from user-configured backend URLs.
 * Never embeds API keys or secret tokens in the Android app.
 */
object ApiClientFactory {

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

    private val sharedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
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

    @Volatile
    private var cachedUrl: String? = null
    @Volatile
    private var cachedApi: NexoraApi? = null

    fun normalizeAndValidateUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        val parsed = withSlash.toHttpUrlOrNull() ?: return null
        val host = parsed.host.lowercase()
        val isLocalDev = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        if (parsed.scheme == "http" && !isLocalDev) return null
        if (parsed.scheme != "https" && parsed.scheme != "http") return null
        return parsed.toString()
    }

    fun getApi(rawUrl: String): NexoraApi? {
        val normalized = normalizeAndValidateUrl(rawUrl) ?: return null
        val existing = cachedApi
        if (existing != null && cachedUrl == normalized) return existing
        return synchronized(this) {
            val recheck = cachedApi
            if (recheck != null && cachedUrl == normalized) {
                recheck
            } else {
                Retrofit.Builder()
                    .baseUrl(normalized)
                    .client(sharedClient)
                    .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                    .build()
                    .create(NexoraApi::class.java)
                    .also {
                        cachedUrl = normalized
                        cachedApi = it
                    }
            }
        }
    }
}
