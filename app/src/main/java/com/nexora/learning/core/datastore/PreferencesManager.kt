package com.nexora.learning.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexora.learning.BuildConfig
import com.nexora.learning.core.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.nexoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexora_prefs")

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val reducedMotion: Boolean = false,
    val dailyGoalMinutes: Int = 20,
    val dailyGoalLessons: Int = 2,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val aiBackendUrl: String = BuildConfig.DEFAULT_API_BASE_URL,
    val aiProviderHint: String = "auto",
    // Non-secret Gemini config metadata (API key itself lives strictly in Android Keystore file!)
    val geminiConnectionMode: String = "auto", // "auto", "direct", "gateway"
    val geminiModel: String = "",
    val geminiStrongModel: String = "",
    val geminiVerifiedModelsCsv: String = "",
    val geminiVerifiedAtMs: Long = 0L,
    val signedInAccountId: String = "",
    val preferredDifficulty: String = "Beginner",
    val defaultTutorMode: String = "learning_tutor",
    val defaultEli5: Boolean = false,
    val learningMemoryEnabled: Boolean = true,
    val feedbackMode: String = "immediate",
    val ttsSpeed: Float = 1.0f,
    val ttsVoiceName: String = "",
    val learningPace: String = "Steady",
    val installationId: String = "",
    val dashboardOrderCsv: String = "bento_hero,metrics,shortcuts,continue,daily_challenge,insights,recommended,recent",
    val hiddenWidgetsCsv: String = "",
    val lastSyncMs: Long = 0L,
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val DAILY_GOAL_LESSONS = intPreferencesKey("daily_goal_lessons")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val AI_BACKEND_URL = stringPreferencesKey("ai_backend_url")
        val AI_PROVIDER_HINT = stringPreferencesKey("ai_provider_hint")
        val GEMINI_CONNECTION_MODE = stringPreferencesKey("gemini_connection_mode")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GEMINI_STRONG_MODEL = stringPreferencesKey("gemini_strong_model")
        val GEMINI_VERIFIED_MODELS = stringPreferencesKey("gemini_verified_models")
        val GEMINI_VERIFIED_AT_MS = stringPreferencesKey("gemini_verified_at_ms")
        val SIGNED_IN_ACCOUNT_ID = stringPreferencesKey("signed_in_account_id")
        val PREFERRED_DIFFICULTY = stringPreferencesKey("preferred_difficulty")
        val DEFAULT_TUTOR_MODE = stringPreferencesKey("default_tutor_mode")
        val DEFAULT_ELI5 = booleanPreferencesKey("default_eli5")
        val LEARNING_MEMORY_ENABLED = booleanPreferencesKey("learning_memory_enabled")
        val FEEDBACK_MODE = stringPreferencesKey("feedback_mode")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val LEARNING_PACE = stringPreferencesKey("learning_pace")
        val INSTALLATION_ID = stringPreferencesKey("installation_id")
        val DASHBOARD_ORDER = stringPreferencesKey("dashboard_order")
        val HIDDEN_WIDGETS = stringPreferencesKey("hidden_widgets")
        val LAST_SYNC_MS = stringPreferencesKey("last_sync_ms")
    }

    val preferences: Flow<UserPreferences> = context.nexoraDataStore.data.map { p ->
        UserPreferences(
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false,
            dailyGoalMinutes = (p[Keys.DAILY_GOAL_MINUTES] ?: 20).coerceIn(5, 240),
            dailyGoalLessons = (p[Keys.DAILY_GOAL_LESSONS] ?: 2).coerceIn(1, 20),
            reminderEnabled = p[Keys.REMINDER_ENABLED] ?: false,
            reminderHour = (p[Keys.REMINDER_HOUR] ?: 19).coerceIn(0, 23),
            reminderMinute = (p[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
            aiBackendUrl = p[Keys.AI_BACKEND_URL] ?: BuildConfig.DEFAULT_API_BASE_URL,
            aiProviderHint = p[Keys.AI_PROVIDER_HINT] ?: "auto",
            geminiConnectionMode = p[Keys.GEMINI_CONNECTION_MODE] ?: "auto",
            geminiModel = p[Keys.GEMINI_MODEL] ?: "",
            geminiStrongModel = p[Keys.GEMINI_STRONG_MODEL] ?: "",
            geminiVerifiedModelsCsv = p[Keys.GEMINI_VERIFIED_MODELS] ?: "",
            geminiVerifiedAtMs = p[Keys.GEMINI_VERIFIED_AT_MS]?.toLongOrNull() ?: 0L,
            signedInAccountId = p[Keys.SIGNED_IN_ACCOUNT_ID] ?: "",
            preferredDifficulty = p[Keys.PREFERRED_DIFFICULTY] ?: "Beginner",
            defaultTutorMode = p[Keys.DEFAULT_TUTOR_MODE] ?: "learning_tutor",
            defaultEli5 = p[Keys.DEFAULT_ELI5] ?: false,
            learningMemoryEnabled = p[Keys.LEARNING_MEMORY_ENABLED] ?: true,
            feedbackMode = p[Keys.FEEDBACK_MODE] ?: "immediate",
            ttsSpeed = (p[Keys.TTS_SPEED] ?: 1.0f).coerceIn(0.6f, 2.0f),
            ttsVoiceName = p[Keys.TTS_VOICE_NAME] ?: "",
            learningPace = p[Keys.LEARNING_PACE] ?: "Steady",
            installationId = p[Keys.INSTALLATION_ID] ?: "",
            dashboardOrderCsv = p[Keys.DASHBOARD_ORDER] ?: "bento_hero,metrics,shortcuts,continue,daily_challenge,insights,recommended,recent",
            hiddenWidgetsCsv = p[Keys.HIDDEN_WIDGETS] ?: "",
            lastSyncMs = p[Keys.LAST_SYNC_MS]?.toLongOrNull() ?: 0L,
        )
    }

    suspend fun ensureInstallationId(): String {
        var result = ""
        context.nexoraDataStore.edit { p ->
            val existing = p[Keys.INSTALLATION_ID]
            if (existing.isNullOrBlank()) {
                result = "nx_${UUID.randomUUID().toString().replace("-", "")}"
                p[Keys.INSTALLATION_ID] = result
            } else {
                result = existing
            }
        }
        return result
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.nexoraDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.nexoraDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.nexoraDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setDailyGoals(minutes: Int, lessons: Int) {
        context.nexoraDataStore.edit {
            it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(5, 240)
            it[Keys.DAILY_GOAL_LESSONS] = lessons.coerceIn(1, 20)
        }
    }

    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.nexoraDataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setAiConfig(baseUrl: String, providerHint: String = "auto") {
        context.nexoraDataStore.edit {
            it[Keys.AI_BACKEND_URL] = baseUrl.trim()
            it[Keys.AI_PROVIDER_HINT] = providerHint.trim().ifBlank { "auto" }
        }
    }

    suspend fun setGeminiSettings(
        connectionMode: String,
        model: String,
        strongModel: String? = null,
        verifiedModels: List<String>? = null,
        verifiedAtMs: Long? = null,
    ) {
        context.nexoraDataStore.edit {
            it[Keys.GEMINI_CONNECTION_MODE] = connectionMode.ifBlank { "auto" }
            it[Keys.GEMINI_MODEL] = model.trim()
            if (strongModel != null) it[Keys.GEMINI_STRONG_MODEL] = strongModel.trim()
            if (verifiedModels != null) it[Keys.GEMINI_VERIFIED_MODELS] = verifiedModels.joinToString(",")
            if (verifiedAtMs != null) it[Keys.GEMINI_VERIFIED_AT_MS] = verifiedAtMs.toString()
        }
    }

    suspend fun clearGeminiVerification() {
        context.nexoraDataStore.edit {
            it[Keys.GEMINI_MODEL] = ""
            it[Keys.GEMINI_STRONG_MODEL] = ""
            it[Keys.GEMINI_VERIFIED_MODELS] = ""
            it[Keys.GEMINI_VERIFIED_AT_MS] = "0"
        }
    }

    suspend fun setSignedInAccountId(accountId: String) {
        context.nexoraDataStore.edit {
            it[Keys.SIGNED_IN_ACCOUNT_ID] = accountId.trim()
        }
    }

    suspend fun setPreferredDifficulty(difficulty: String) {
        context.nexoraDataStore.edit {
            it[Keys.PREFERRED_DIFFICULTY] = difficulty.trim().ifBlank { "Beginner" }
        }
    }

    suspend fun setTutorDefaults(mode: String, eli5: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.DEFAULT_TUTOR_MODE] = mode
            it[Keys.DEFAULT_ELI5] = eli5
        }
    }

    suspend fun setLearningMemoryEnabled(enabled: Boolean) {
        context.nexoraDataStore.edit { it[Keys.LEARNING_MEMORY_ENABLED] = enabled }
    }

    suspend fun setFeedbackMode(mode: String) {
        context.nexoraDataStore.edit { it[Keys.FEEDBACK_MODE] = mode }
    }

    suspend fun setVoicePrefs(speed: Float, voiceName: String) {
        context.nexoraDataStore.edit {
            it[Keys.TTS_SPEED] = speed.coerceIn(0.6f, 2.0f)
            it[Keys.TTS_VOICE_NAME] = voiceName
        }
    }

    suspend fun setLearningPace(pace: String) {
        context.nexoraDataStore.edit { it[Keys.LEARNING_PACE] = pace }
    }

    suspend fun setDashboardConfig(order: List<String>, hidden: Set<String>) {
        context.nexoraDataStore.edit {
            it[Keys.DASHBOARD_ORDER] = order.joinToString(",")
            it[Keys.HIDDEN_WIDGETS] = hidden.joinToString(",")
        }
    }

    suspend fun setLastSyncMs(ms: Long) {
        context.nexoraDataStore.edit { it[Keys.LAST_SYNC_MS] = ms.toString() }
    }

    suspend fun resetAll() {
        context.nexoraDataStore.edit { it.clear() }
    }
}
