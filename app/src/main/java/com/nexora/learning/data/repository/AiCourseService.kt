package com.nexora.learning.data.repository

import com.nexora.learning.core.database.AiChapterEntity
import com.nexora.learning.core.database.AiCourseEntity
import com.nexora.learning.core.database.AiLessonEntity
import com.nexora.learning.core.database.AiModelConfigEntity
import com.nexora.learning.core.database.AiPracticeItemEntity
import com.nexora.learning.core.database.AiQuestionEntity
import com.nexora.learning.core.database.CourseEnrollmentEntity
import com.nexora.learning.core.database.LessonAiCacheEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.database.UserAnswerEntity
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.engine.GeneratedLearnPayload
import com.nexora.learning.core.engine.GeneratedPracticePayload
import com.nexora.learning.core.engine.GeneratedQuizPayload
import com.nexora.learning.core.engine.LearnSection
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonPracticeItem
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.CourseBlueprintDto
import com.nexora.learning.core.network.CourseDiscoverRequest
import com.nexora.learning.core.network.CourseFinalProjectDto
import com.nexora.learning.core.network.CourseGenerateRequest
import com.nexora.learning.core.network.CourseSuggestionDto
import com.nexora.learning.core.network.DiscoveredGeminiModel
import com.nexora.learning.core.network.FullLessonContentDto
import com.nexora.learning.core.network.FullLessonGenerateRequest
import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiApiException
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.network.GeminiTurn
import com.nexora.learning.core.network.ModelDiscoveryResult
import com.nexora.learning.core.network.NetworkMonitor
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.model.Course
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID

class AiCourseException(
    val errorKind: GeminiErrorKind,
    override val message: String,
) : Exception(message)

/**
 * Pure JVM validator & normalizer helpers (unit-tested without Android).
 */
object AiCourseValidator {
    fun normalizeTopic(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    fun mapCategoryId(raw: String): Pair<String, String> {
        val l = raw.trim().lowercase()
        return when {
            "ai" in l || "machine" in l || "deep learning" in l || "llm" in l -> "AI" to "Artificial Intelligence"
            "python" in l || "code" in l || "web" in l || "program" in l || "tech" in l || "cyber" in l || "data" in l -> "TECHNOLOGY" to "Technology"
            "math" in l || "calc" in l || "algebra" in l || "stat" in l -> "MATHEMATICS" to "Mathematics"
            "phys" in l || "chem" in l || "bio" in l || "sci" in l || "astro" in l -> "SCIENCE" to "Science"
            "law" in l || "bus" in l || "fin" in l || "econ" in l || "design" in l -> "OTHER" to raw.trim().ifBlank { "General" }
            else -> "OTHER" to raw.trim().ifBlank { "General" }
        }
    }

    fun validateBlueprint(dto: CourseBlueprintDto): String? {
        if (dto.title.isBlank()) return "Generated course is missing a title."
        if (dto.chapters.isEmpty()) return "Generated course has zero chapters."
        val totalLessons = dto.chapters.sumOf { it.lessons.count { l -> l.title.isNotBlank() } }
        if (totalLessons == 0) return "Generated course has zero lessons."
        return null
    }

    fun sanitizePractice(raw: List<LessonPracticeItem>, lessonId: String): List<LessonPracticeItem> =
        raw.mapIndexedNotNull { idx, item ->
            val prompt = item.prompt.trim()
            if (prompt.isEmpty()) return@mapIndexedNotNull null
            val normType = when (item.type.uppercase()) {
                "FILL_BLANK" -> "FILL_BLANK"
                "SHORT_ANSWER" -> "SHORT_ANSWER"
                else -> if (item.options.size >= 2) "MCQ" else "SHORT_ANSWER"
            }
            item.copy(
                id = "${lessonId}-p-$idx",
                difficulty = when (item.difficulty.lowercase()) {
                    "easy", "beginner" -> "Easy"
                    "hard", "advanced" -> "Hard"
                    else -> "Medium"
                },
                type = normType,
                correctIndex = if (item.options.isNotEmpty()) item.correctIndex.coerceIn(0, item.options.lastIndex) else 0,
                isAiGenerated = true,
            )
        }.take(6)

    fun sanitizeQuestions(raw: List<LessonQuizItem>, lessonId: String): List<LessonQuizItem> =
        raw.mapIndexedNotNull { idx, item ->
            val prompt = item.prompt.trim()
            if (prompt.isEmpty()) return@mapIndexedNotNull null
            val normType = when (item.type.uppercase()) {
                "MULTI_SELECT" -> if (item.options.size >= 3) "MULTI_SELECT" else "MCQ"
                "TRUE_FALSE" -> "TRUE_FALSE"
                "SHORT_ANSWER" -> "SHORT_ANSWER"
                else -> if (item.options.size >= 2) "MCQ" else "SHORT_ANSWER"
            }
            val options = if (normType == "TRUE_FALSE") listOf("True", "False") else item.options
            val validIndices = when (normType) {
                "TRUE_FALSE", "MCQ" -> listOf((item.correctIndices.firstOrNull() ?: 0).coerceIn(0, (options.size - 1).coerceAtLeast(0)))
                "MULTI_SELECT" -> item.correctIndices.filter { it in options.indices }.distinct().ifEmpty { listOf(0) }
                else -> emptyList()
            }
            item.copy(
                id = "${lessonId}-q-$idx",
                type = normType,
                options = options,
                correctIndices = validIndices,
                isAiGenerated = true,
            )
        }.take(10)
}

/**
 * NEXORA 2.0 Core AI Course Generation & Model Discovery Orchestrator.
 * Guarantees:
 * - Zero preloaded demo courses or fake AI responses.
 * - Real connectivity checks via NetworkMonitor.
 * - Dynamic Gemini model discovery & verification with persistent fast/strong model roles.
 * - Strict JSON validation before saving to Room.
 * - Automatic single rediscovery when a saved model becomes unavailable (HTTP 404).
 */
class AiCourseService(
    private val db: NexoraDatabase,
    private val prefs: PreferencesManager,
    private val credentials: SecureCredentialStore,
    private val curriculum: CurriculumRepository,
    private val networkMonitor: NetworkMonitor,
) {
    private val courseDao = db.aiCourseDao()
    private val modelDao = db.aiModelConfigDao()
    private val cacheDao = db.lessonAiCacheDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun observeModelConfig(): Flow<AiModelConfigEntity?> = modelDao.observeConfig()
    fun observeAllCourseEntities(): Flow<List<AiCourseEntity>> = courseDao.observeAllCourses()
    fun observeRecentAnswers(): Flow<List<UserAnswerEntity>> = courseDao.observeRecentAnswers()

    fun isOnline(): Boolean = networkMonitor.isOnline()

    suspend fun resolveActiveMode(): AiConnectionMode {
        val p = prefs.preferences.first()
        val hasKey = credentials.hasGeminiApiKey()
        val hasGateway = ApiClientFactory.normalizeAndValidateUrl(p.aiBackendUrl) != null
        return when (p.geminiConnectionMode) {
            "direct" -> if (hasKey) AiConnectionMode.DIRECT_BYOK else AiConnectionMode.UNCONFIGURED
            "gateway" -> if (hasGateway) AiConnectionMode.SERVER_GATEWAY else AiConnectionMode.UNCONFIGURED
            else -> when {
                hasGateway && p.aiBackendUrl.isNotBlank() -> AiConnectionMode.SERVER_GATEWAY
                hasKey -> AiConnectionMode.DIRECT_BYOK
                else -> AiConnectionMode.UNCONFIGURED
            }
        }
    }

    suspend fun discoverAndVerifyDirect(
        apiKeyOverride: String? = null,
        preferredModel: String? = null,
    ): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        if (!networkMonitor.isOnline()) {
            val res = ModelDiscoveryResult(
                ok = false,
                errorKind = GeminiErrorKind.NETWORK_ERROR,
                message = "No internet connection detected. Connect to Wi-Fi or mobile data and retry.",
            )
            persistModelResult("direct", res)
            return@withContext res
        }
        val key = apiKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: credentials.loadGeminiApiKey().orEmpty()
        if (key.isEmpty()) {
            return@withContext ModelDiscoveryResult(
                ok = false,
                errorKind = GeminiErrorKind.UNCONFIGURED,
                message = "Enter your Google Gemini API key first.",
            )
        }
        val result = GeminiApiClient.discoverAndVerifyModels(key, preferredModel)
        persistModelResult("direct", result)
        if (result.ok) {
            prefs.setGeminiSettings(
                connectionMode = "direct",
                model = result.fastModel,
                strongModel = result.strongModel,
                verifiedModels = result.verifiedModels,
                verifiedAtMs = System.currentTimeMillis(),
            )
        }
        result
    }

    suspend fun discoverAndVerifyGateway(urlOverride: String? = null): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        val p = prefs.preferences.first()
        val rawUrl = (urlOverride ?: p.aiBackendUrl).trim()
        val api = ApiClientFactory.getApi(rawUrl)
            ?: return@withContext ModelDiscoveryResult(
                ok = false,
                errorKind = GeminiErrorKind.ENDPOINT_ERROR,
                message = "Invalid backend URL. Use https:// for remote hosts (http:// allowed only for localhost/127.0.0.1/10.0.2.2).",
            )
        if (!networkMonitor.isOnline() && !rawUrl.contains("127.0.0.1") && !rawUrl.contains("localhost")) {
            return@withContext ModelDiscoveryResult(
                ok = false,
                errorKind = GeminiErrorKind.NETWORK_ERROR,
                message = "No internet connection detected.",
            )
        }
        return@withContext try {
            val health = api.health()
            if (!health.liveAiEnabled) {
                val res = ModelDiscoveryResult(
                    ok = false,
                    errorKind = GeminiErrorKind.UNCONFIGURED,
                    message = "Server reached (v${health.version}), but AI_API_KEY is not configured in the server environment.",
                )
                persistModelResult("gateway", res)
                res
            } else {
                val disc = api.discoverGeminiModels()
                val res = ModelDiscoveryResult(
                    ok = disc.ok,
                    availableModels = disc.availableModels,
                    verifiedModels = disc.verifiedModels,
                    fastModel = disc.fastModel,
                    strongModel = disc.strongModel,
                    errorKind = disc.errorKind?.let { runCatching { GeminiErrorKind.valueOf(it) }.getOrNull() },
                    message = disc.message,
                )
                persistModelResult("gateway", res)
                if (res.ok) {
                    prefs.setGeminiSettings(
                        connectionMode = "gateway",
                        model = res.fastModel,
                        strongModel = res.strongModel,
                        verifiedModels = res.verifiedModels,
                        verifiedAtMs = System.currentTimeMillis(),
                    )
                }
                res
            }
        } catch (e: HttpException) {
            val kind = when (e.code()) {
                401 -> GeminiErrorKind.INVALID_KEY
                403 -> GeminiErrorKind.PERMISSION_DENIED
                404 -> GeminiErrorKind.ENDPOINT_ERROR
                429 -> GeminiErrorKind.QUOTA_EXCEEDED
                else -> GeminiErrorKind.SERVER_ERROR
            }
            val res = ModelDiscoveryResult(ok = false, errorKind = kind, message = "Backend returned HTTP ${e.code()}.")
            persistModelResult("gateway", res)
            res
        } catch (e: SocketTimeoutException) {
            ModelDiscoveryResult(ok = false, errorKind = GeminiErrorKind.TIMEOUT, message = "Timed out contacting backend proxy.")
        } catch (e: IOException) {
            ModelDiscoveryResult(ok = false, errorKind = GeminiErrorKind.NETWORK_ERROR, message = "Network error reaching backend proxy: ${e.message ?: "offline"}.")
        }
    }

    private suspend fun persistModelResult(mode: String, res: ModelDiscoveryResult) {
        modelDao.upsertConfig(
            AiModelConfigEntity(
                id = 1,
                mode = mode,
                fastModel = res.fastModel,
                strongModel = res.strongModel,
                availableModelsJson = json.encodeToString(res.availableModels),
                verifiedModelsJson = json.encodeToString(res.verifiedModels),
                lastVerifiedMs = if (res.ok) System.currentTimeMillis() else 0L,
                lastStatus = if (res.ok) "VERIFIED" else (res.errorKind?.name ?: "ERROR"),
                lastError = if (res.ok) "" else res.message,
            ),
        )
    }

    suspend fun clearModelConfig() {
        modelDao.clearConfig()
        prefs.clearGeminiVerification()
    }

    /**
     * Returns a verified Gemini model ID for direct requests, running automatic discovery
     * if none is saved yet.
     */
    suspend fun ensureDirectModel(preferStrong: Boolean): Result<String> {
        val p = prefs.preferences.first()
        val saved = if (preferStrong) p.geminiStrongModel.ifBlank { p.geminiModel } else p.geminiModel
        val normalized = GeminiApiClient.normalizeModel(saved)
        if (normalized.isNotEmpty()) return Result.success(normalized)
        val disc = discoverAndVerifyDirect()
        if (!disc.ok || disc.fastModel.isEmpty()) {
            return Result.failure(
                AiCourseException(disc.errorKind ?: GeminiErrorKind.MODEL_UNAVAILABLE, disc.message),
            )
        }
        return Result.success(if (preferStrong) disc.strongModel.ifBlank { disc.fastModel } else disc.fastModel)
    }

    private suspend fun callDirectWithAutoRediscover(
        systemInstruction: String,
        userText: String,
        preferStrong: Boolean,
        temperature: Double,
        maxOutputTokens: Int,
        expectJson: Boolean,
    ): Result<Pair<String, String>> {
        if (!networkMonitor.isOnline()) {
            return Result.failure(AiCourseException(GeminiErrorKind.NETWORK_ERROR, "No internet connection. Connect to generate AI content."))
        }
        val key = credentials.loadGeminiApiKey()
            ?: return Result.failure(AiCourseException(GeminiErrorKind.UNCONFIGURED, "Configure your Google Gemini API key in AI Configuration."))
        val modelRes = ensureDirectModel(preferStrong)
        if (modelRes.isFailure) return Result.failure(modelRes.exceptionOrNull()!!)
        val firstModel = modelRes.getOrThrow()

        val firstAttempt = GeminiApiClient.generateContent(
            apiKey = key,
            model = firstModel,
            systemInstruction = systemInstruction,
            turns = listOf(GeminiTurn("user", userText)),
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            expectJson = expectJson,
        )
        if (firstAttempt.isSuccess) {
            val resp = firstAttempt.getOrThrow()
            return Result.success(resp.text to resp.model)
        }

        val err = firstAttempt.exceptionOrNull() as? GeminiApiException
        if (err?.kind == GeminiErrorKind.MODEL_UNAVAILABLE) {
            // Re-run automatic discovery once when a saved model stops working!
            val rediscovered = discoverAndVerifyDirect(key)
            if (rediscovered.ok) {
                val retryModel = if (preferStrong) rediscovered.strongModel.ifBlank { rediscovered.fastModel } else rediscovered.fastModel
                if (retryModel.isNotEmpty() && retryModel != firstModel) {
                    val second = GeminiApiClient.generateContent(
                        apiKey = key,
                        model = retryModel,
                        systemInstruction = systemInstruction,
                        turns = listOf(GeminiTurn("user", userText)),
                        temperature = temperature,
                        maxOutputTokens = maxOutputTokens,
                        expectJson = expectJson,
                    )
                    if (second.isSuccess) {
                        val r = second.getOrThrow()
                        return Result.success(r.text to r.model)
                    }
                    val e2 = second.exceptionOrNull() as? GeminiApiException
                    return Result.failure(AiCourseException(e2?.kind ?: GeminiErrorKind.SERVER_ERROR, e2?.message ?: "Gemini request failed."))
                }
            }
        }
        return Result.failure(AiCourseException(err?.kind ?: GeminiErrorKind.SERVER_ERROR, err?.message ?: firstAttempt.exceptionOrNull()?.message ?: "Gemini request failed."))
    }

    /**
     * AI-powered course discovery — dynamically generates course suggestions for ANY topic.
     * Never relies on a predefined or hardcoded catalog.
     */
    suspend fun discoverCourses(
        query: String,
        level: String = "Beginner",
        goal: String = "",
    ): Result<List<CourseSuggestionDto>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Enter a topic to discover AI courses."))
        }
        if (!networkMonitor.isOnline()) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.NETWORK_ERROR, "Internet required to discover new courses with Gemini. Your saved courses remain available in Courses."))
        }
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.UNCONFIGURED, "Connect your Gemini API key or backend proxy in AI Configuration to discover courses."))
        }

        return@withContext try {
            val suggestions = when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val prompt = """
                        The student searched for "$cleanQuery" (preferred level: $level${if (goal.isNotBlank()) ", goal: $goal" else ""}).
                        Generate 5 tailored, distinct course suggestions dynamically.
                        Return STRICT JSON ARRAY ONLY (no markdown fences):
                        [{"topic":"...","title":"...","category":"Technology|AI|Science|Mathematics|Business|Language|Design|Other","difficulty":"Beginner|Intermediate|Advanced","estimatedHours":6,"shortDescription":"...","keyTopics":["...","...","..."],"whyLearn":"..."}]
                    """.trimIndent()
                    val (rawText, _) = callDirectWithAutoRediscover(
                        systemInstruction = "You are NEXORA's AI curriculum discovery engine. Output strict valid JSON array only.",
                        userText = prompt,
                        preferStrong = false,
                        temperature = 0.45,
                        maxOutputTokens = 2200,
                        expectJson = true,
                    ).getOrThrow()
                    json.decodeFromString<List<CourseSuggestionDto>>(GeminiApiClient.stripJsonFences(rawText))
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val p = prefs.preferences.first()
                    val api = ApiClientFactory.getApi(p.aiBackendUrl)
                        ?: throw AiCourseException(GeminiErrorKind.ENDPOINT_ERROR, "Invalid server gateway URL.")
                    api.discoverCourses(CourseDiscoverRequest(cleanQuery, level, goal)).suggestions
                }
                AiConnectionMode.UNCONFIGURED -> emptyList()
            }
            val valid = suggestions.filter { it.title.isNotBlank() }.take(6)
            if (valid.isEmpty()) {
                Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Gemini returned no valid course suggestions. Please retry."))
            } else {
                Result.success(valid)
            }
        } catch (e: AiCourseException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(AiCourseException(mapThrowableKind(e), friendlyError(e)))
        }
    }

    suspend fun findDuplicateCourse(topic: String, difficulty: String): AiCourseEntity? =
        courseDao.findDuplicateCourse(AiCourseValidator.normalizeTopic(topic), difficulty)

    /**
     * Generates a complete structured course blueprint via Gemini, validates strict JSON,
     * persists course + chapters + lesson outlines in Room, and enrolls the learner.
     */
    suspend fun generateCourse(
        topic: String,
        level: String,
        goal: String,
        forceNew: Boolean = false,
    ): Result<Course> = withContext(Dispatchers.IO) {
        val cleanTopic = topic.trim()
        if (cleanTopic.length < 2) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Enter a clear course topic."))
        }
        val normTopic = AiCourseValidator.normalizeTopic(cleanTopic)
        if (!forceNew) {
            val dup = courseDao.findDuplicateCourse(normTopic, level)
            if (dup != null) {
                curriculum.ensureLoaded()
                curriculum.course(dup.id)?.let { return@withContext Result.success(it) }
            }
        }
        if (!networkMonitor.isOnline()) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.NETWORK_ERROR, "Internet required to generate a new AI course. Saved courses remain usable offline."))
        }
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return@withContext Result.failure(AiCourseException(GeminiErrorKind.UNCONFIGURED, "Configure your Gemini API key or backend proxy in AI Configuration first."))
        }

        return@withContext try {
            val cleanGoal = goal.trim().ifBlank { "Build strong practical mastery" }
            val (dto, provider, model) = when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val prompt = """
                        Design a complete, accurate, structured course on "$cleanTopic" for a $level learner.
                        Learning goal: $cleanGoal.
                        Return STRICT JSON OBJECT ONLY (no markdown fences):
                        {
                          "title": "...",
                          "category": "Technology|AI|Science|Mathematics|Business|Language|Design|Other",
                          "shortDescription": "1-2 crisp sentences",
                          "introduction": "2-3 concise sentences",
                          "difficulty": "$level",
                          "estimatedHours": 8,
                          "estimatedDuration": "8 hours · 4 chapters",
                          "prerequisites": ["..."],
                          "objectives": ["..."],
                          "skills": ["..."],
                          "roadmap": ["Phase 1: ...", "Phase 2: ...", "Phase 3: ..."],
                          "finalProject": {"title": "...", "description": "...", "deliverables": ["..."]},
                          "chapters": [
                            {
                              "title": "Chapter 1: ...",
                              "summary": "...",
                              "lessons": [
                                {"title": "...", "durationMin": 15, "summary": "...", "objectives": ["..."], "keyConcepts": ["..."]}
                              ]
                            }
                          ]
                        }
                        Include 3-4 chapters with 3-4 lessons each. Tailor everything strictly to "$cleanTopic".
                    """.trimIndent()
                    val (rawText, usedModel) = callDirectWithAutoRediscover(
                        systemInstruction = "You are NEXORA's senior curriculum architect. Output strict valid JSON object only.",
                        userText = prompt,
                        preferStrong = true,
                        temperature = 0.35,
                        maxOutputTokens = 4500,
                        expectJson = true,
                    ).getOrThrow()
                    val parsed = json.decodeFromString<CourseBlueprintDto>(GeminiApiClient.stripJsonFences(rawText))
                    Triple(parsed, "gemini", usedModel)
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val p = prefs.preferences.first()
                    val api = ApiClientFactory.getApi(p.aiBackendUrl)
                        ?: throw AiCourseException(GeminiErrorKind.ENDPOINT_ERROR, "Invalid server gateway URL.")
                    val resp = api.generateCourse(CourseGenerateRequest(cleanTopic, level, cleanGoal))
                    Triple(resp.course, resp.provider.ifBlank { "backend" }, resp.model)
                }
                AiConnectionMode.UNCONFIGURED -> throw AiCourseException(GeminiErrorKind.UNCONFIGURED, "AI not configured.")
            }

            AiCourseValidator.validateBlueprint(dto)?.let { validationError ->
                return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, validationError))
            }

            val now = System.currentTimeMillis()
            val courseId = "ai_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val (catId, catTitle) = AiCourseValidator.mapCategoryId(dto.category)
            val totalLessons = dto.chapters.sumOf { it.lessons.size }
            val durationLabel = dto.estimatedDuration.ifBlank { "${dto.estimatedHours.coerceAtLeast(1)}h · $totalLessons lessons" }

            val courseEntity = AiCourseEntity(
                id = courseId,
                topicNormalized = normTopic,
                title = dto.title.trim(),
                categoryId = catId,
                categoryTitle = catTitle,
                shortDescription = dto.shortDescription.trim().ifBlank { "AI-generated course on $cleanTopic." },
                introduction = dto.introduction.trim().ifBlank { dto.shortDescription.trim() },
                difficulty = dto.difficulty.ifBlank { level },
                learningGoal = cleanGoal,
                estimatedDuration = durationLabel,
                estimatedHours = dto.estimatedHours.coerceIn(1, 200),
                prerequisitesJson = json.encodeToString(dto.prerequisites),
                objectivesJson = json.encodeToString(dto.objectives),
                skillsJson = json.encodeToString(dto.skills),
                roadmapJson = json.encodeToString(dto.roadmap),
                finalProjectJson = json.encodeToString(dto.finalProject),
                provider = provider,
                model = model,
                generatedAtMs = now,
                lastAccessedMs = now,
                isFeatured = true,
                isSavedOffline = true,
            )

            val chapterEntities = mutableListOf<AiChapterEntity>()
            val lessonEntities = mutableListOf<AiLessonEntity>()
            var globalOrder = 0
            dto.chapters.forEachIndexed { chIdx, ch ->
                val chId = "${courseId}_ch$chIdx"
                chapterEntities.add(
                    AiChapterEntity(
                        id = chId,
                        courseId = courseId,
                        orderIndex = chIdx,
                        title = ch.title.trim().ifBlank { "Chapter ${chIdx + 1}" },
                        summary = ch.summary.trim(),
                        generatedAtMs = now,
                    ),
                )
                ch.lessons.filter { it.title.isNotBlank() }.forEach { l ->
                    val lId = "${courseId}_l$globalOrder"
                    lessonEntities.add(
                        AiLessonEntity(
                            id = lId,
                            courseId = courseId,
                            chapterId = chId,
                            orderIndex = globalOrder,
                            title = l.title.trim(),
                            durationMin = l.durationMin.coerceIn(5, 90),
                            summary = l.summary.trim(),
                            objectivesJson = json.encodeToString(l.objectives),
                            keyConceptsJson = json.encodeToString(l.keyConcepts),
                            hasFullContent = false,
                            provider = provider,
                            model = model,
                            generatedAtMs = now,
                        ),
                    )
                    globalOrder++
                }
            }

            courseDao.upsertCourse(courseEntity)
            courseDao.upsertChapters(chapterEntities)
            courseDao.upsertLessons(lessonEntities)

            val firstLessonId = lessonEntities.firstOrNull()?.id
            db.learningDao().upsertEnrollment(
                CourseEnrollmentEntity(
                    courseId = courseId,
                    enrolledAtMs = now,
                    lastLessonId = firstLessonId,
                    lastOpenedMs = now,
                ),
            )
            curriculum.reloadFromDatabase()
            val built = curriculum.course(courseId)
                ?: return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Failed to reload saved course."))
            Result.success(built)
        } catch (e: AiCourseException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(AiCourseException(mapThrowableKind(e), friendlyError(e)))
        }
    }

    /**
     * Phase 2 — Generates complete Lesson Learn sections + quickTip + tryItCode + Practice + Questions
     * and stores them permanently in Room so offline revisits work without duplicate API calls.
     */
    suspend fun ensureFullLessonContent(
        courseId: String,
        lessonId: String,
        difficulty: LearningDifficulty,
        forceRefresh: Boolean = false,
    ): Result<FullLessonContentDto> = withContext(Dispatchers.IO) {
        val existingLesson = courseDao.getLesson(lessonId)
            ?: return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Lesson not found in database."))
        val courseEntity = courseDao.getCourse(courseId)
            ?: return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Course not found in database."))
        val chapter = courseDao.getChaptersForCourse(courseId).firstOrNull { it.id == existingLesson.chapterId }

        if (!forceRefresh && existingLesson.hasFullContent && existingLesson.contentJson.isNotBlank()) {
            val cached = runCatching { json.decodeFromString<FullLessonContentDto>(existingLesson.contentJson) }.getOrNull()
            if (cached != null && cached.sections.isNotEmpty()) {
                return@withContext Result.success(cached)
            }
        }

        if (!networkMonitor.isOnline()) {
            return@withContext Result.failure(
                AiCourseException(
                    GeminiErrorKind.NETWORK_ERROR,
                    "This lesson hasn't been downloaded yet. Connect to the internet to generate it with Gemini.",
                ),
            )
        }
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return@withContext Result.failure(
                AiCourseException(GeminiErrorKind.UNCONFIGURED, "Configure your Gemini API key or backend proxy in AI Configuration."),
            )
        }

        return@withContext try {
            val (dto, provider, model) = when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val prompt = """
                        Generate a complete, crisp, interactive lesson for "${existingLesson.title}" inside "${courseEntity.title}" (${chapter?.title.orEmpty()}).
                        Summary: ${existingLesson.summary}
                        Level: ${difficulty.label}. Goal: ${courseEntity.learningGoal}.
                        Return STRICT JSON OBJECT ONLY (no markdown fences):
                        {
                          "sections": [{"id":"overview","title":"...","body":"Clear Markdown explanation","kind":"OVERVIEW|CONCEPT|EXAMPLE|TAKEAWAYS","bullets":["..."],"codeSnippet":"","walkthroughSteps":["..."]}],
                          "quickTip": "One memorable tip",
                          "tryItCode": "Optional short runnable Python snippet if programming-related, else empty string",
                          "summary": "Concise 2-sentence takeaway",
                          "practice": [{"difficulty":"Easy|Medium|Hard","type":"MCQ|FILL_BLANK|SHORT_ANSWER","prompt":"...","options":["A","B","C","D"],"correctIndex":0,"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"...","solutionSteps":["..."]}],
                          "questions": [{"type":"MCQ|MULTI_SELECT|TRUE_FALSE|SHORT_ANSWER","prompt":"...","options":["..."],"correctIndices":[0],"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"..."}]
                        }
                        Include 4-5 sections, 3 progressive practice exercises (Easy, Medium, Hard), and 6 questions covering MCQ, MULTI_SELECT, TRUE_FALSE, and SHORT_ANSWER.
                    """.trimIndent()
                    val (rawText, usedModel) = callDirectWithAutoRediscover(
                        systemInstruction = "You are NEXORA's AI teacher. Output strict valid JSON object only.",
                        userText = prompt,
                        preferStrong = false,
                        temperature = 0.35,
                        maxOutputTokens = 4800,
                        expectJson = true,
                    ).getOrThrow()
                    val parsed = json.decodeFromString<FullLessonContentDto>(GeminiApiClient.stripJsonFences(rawText))
                    Triple(parsed, "gemini", usedModel)
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val p = prefs.preferences.first()
                    val api = ApiClientFactory.getApi(p.aiBackendUrl)
                        ?: throw AiCourseException(GeminiErrorKind.ENDPOINT_ERROR, "Invalid server gateway URL.")
                    val resp = api.generateFullLesson(
                        FullLessonGenerateRequest(
                            courseTitle = courseEntity.title,
                            chapterTitle = chapter?.title.orEmpty(),
                            lessonTitle = existingLesson.title,
                            lessonSummary = existingLesson.summary,
                            difficulty = difficulty.label,
                            goal = courseEntity.learningGoal,
                        ),
                    )
                    Triple(resp.lessonContent, resp.provider.ifBlank { "backend" }, resp.model)
                }
                AiConnectionMode.UNCONFIGURED -> throw AiCourseException(GeminiErrorKind.UNCONFIGURED, "AI not configured.")
            }

            if (dto.sections.isEmpty()) {
                return@withContext Result.failure(AiCourseException(GeminiErrorKind.INVALID_RESPONSE, "Gemini returned empty lesson sections. Please retry."))
            }

            val cleanPractice = AiCourseValidator.sanitizePractice(dto.practice, lessonId)
            val cleanQuestions = AiCourseValidator.sanitizeQuestions(dto.questions, lessonId)
            val cleanDto = dto.copy(practice = cleanPractice, questions = cleanQuestions)
            val now = System.currentTimeMillis()
            val fullJson = json.encodeToString(cleanDto)

            courseDao.upsertLesson(
                existingLesson.copy(
                    contentJson = fullJson,
                    quickTip = dto.quickTip.trim(),
                    tryItCode = dto.tryItCode.trim(),
                    hasFullContent = true,
                    provider = provider,
                    model = model,
                    generatedAtMs = now,
                ),
            )
            // Persist normalized practice items & questions tables
            courseDao.deletePracticeForLesson(lessonId)
            courseDao.upsertPracticeItems(
                cleanPractice.mapIndexed { idx, item ->
                    AiPracticeItemEntity(item.id, courseId, lessonId, idx, json.encodeToString(item), now)
                },
            )
            courseDao.deleteQuestionsForLesson(lessonId)
            courseDao.upsertQuestions(
                cleanQuestions.mapIndexed { idx, item ->
                    AiQuestionEntity(item.id, courseId, lessonId, idx, json.encodeToString(item), now)
                },
            )
            // Also populate LessonAiCache so sequential stages load instantly offline
            cacheDao.put(
                LessonAiCacheEntity(
                    cacheKey = "$lessonId|${difficulty.label}|LEARN_EXPLANATION",
                    lessonId = lessonId,
                    difficulty = difficulty.label,
                    kind = "LEARN_EXPLANATION",
                    contentJson = json.encodeToString(GeneratedLearnPayload(cleanDto.sections, provider, model)),
                    provider = provider,
                    model = model,
                    createdAtMs = now,
                ),
            )
            if (cleanPractice.isNotEmpty()) {
                cacheDao.put(
                    LessonAiCacheEntity(
                        cacheKey = "$lessonId|${difficulty.label}|PRACTICE_SET",
                        lessonId = lessonId,
                        difficulty = difficulty.label,
                        kind = "PRACTICE_SET",
                        contentJson = json.encodeToString(GeneratedPracticePayload(cleanPractice, provider, model)),
                        provider = provider,
                        model = model,
                        createdAtMs = now,
                    ),
                )
            }
            if (cleanQuestions.isNotEmpty()) {
                cacheDao.put(
                    LessonAiCacheEntity(
                        cacheKey = "$lessonId|${difficulty.label}|QUESTION_SET",
                        lessonId = lessonId,
                        difficulty = difficulty.label,
                        kind = "QUESTION_SET",
                        contentJson = json.encodeToString(GeneratedQuizPayload(cleanQuestions, provider, model)),
                        provider = provider,
                        model = model,
                        createdAtMs = now,
                    ),
                )
            }
            curriculum.reloadFromDatabase()
            Result.success(cleanDto)
        } catch (e: AiCourseException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(AiCourseException(mapThrowableKind(e), friendlyError(e)))
        }
    }

    suspend fun toggleCourseBookmark(courseId: String) {
        val current = courseDao.getCourse(courseId) ?: return
        courseDao.setCourseBookmarked(courseId, !current.isBookmarked)
        curriculum.reloadFromDatabase()
    }

    suspend fun touchCourse(courseId: String) {
        courseDao.touchCourse(courseId, System.currentTimeMillis())
        curriculum.reloadFromDatabase()
    }

    suspend fun deleteCourse(courseId: String) = withContext(Dispatchers.IO) {
        courseDao.deletePracticeForCourse(courseId)
        courseDao.deleteQuestionsForCourse(courseId)
        courseDao.deleteLessonsForCourse(courseId)
        courseDao.deleteChaptersForCourse(courseId)
        courseDao.deleteCourse(courseId)
        db.learningDao().deleteEnrollment(courseId)
        curriculum.reloadFromDatabase()
    }

    suspend fun recordUserAnswer(
        courseId: String,
        lessonId: String,
        itemId: String,
        itemKind: String,
        userAnswer: String,
        isCorrect: Boolean,
        scorePercent: Int,
        feedback: String,
    ) {
        courseDao.insertAnswer(
            UserAnswerEntity(
                courseId = courseId,
                lessonId = lessonId,
                itemId = itemId,
                itemKind = itemKind,
                userAnswer = userAnswer.take(600),
                isCorrect = isCorrect,
                scorePercent = scorePercent.coerceIn(0, 100),
                feedback = feedback.take(600),
                answeredAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun getFinalProject(courseId: String): CourseFinalProjectDto? =
        courseDao.getCourse(courseId)?.let {
            runCatching { json.decodeFromString<CourseFinalProjectDto>(it.finalProjectJson) }
                .getOrNull()?.takeIf { fp -> fp.title.isNotBlank() }
        }

    private fun mapThrowableKind(e: Throwable): GeminiErrorKind = when (e) {
        is GeminiApiException -> e.kind
        is SocketTimeoutException -> GeminiErrorKind.TIMEOUT
        is IOException -> GeminiErrorKind.NETWORK_ERROR
        is HttpException -> when (e.code()) {
            401 -> GeminiErrorKind.INVALID_KEY
            403 -> GeminiErrorKind.PERMISSION_DENIED
            404 -> GeminiErrorKind.MODEL_UNAVAILABLE
            429 -> GeminiErrorKind.QUOTA_EXCEEDED
            else -> GeminiErrorKind.SERVER_ERROR
        }
        else -> GeminiErrorKind.INVALID_RESPONSE
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is GeminiApiException -> e.message
        is SocketTimeoutException -> "Request timed out. Check your internet connection and retry."
        is IOException -> "Network error. Check your internet connection and retry."
        is HttpException -> "Server returned HTTP ${e.code()}."
        else -> e.message?.take(180) ?: "AI request failed."
    }
}
