package com.nexora.learning.data.repository

import com.nexora.learning.core.database.ChatMessageEntity
import com.nexora.learning.core.database.LearningThreadEntity
import com.nexora.learning.core.database.LessonAiCacheEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.engine.GeneratedLearnPayload
import com.nexora.learning.core.engine.GeneratedPracticePayload
import com.nexora.learning.core.engine.GeneratedQuizPayload
import com.nexora.learning.core.engine.LearnSection
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonContentBuilder
import com.nexora.learning.core.engine.LessonPracticeItem
import com.nexora.learning.core.engine.LessonQuizGrader
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.engine.OfflineTutorEngine
import com.nexora.learning.core.engine.QuizEvalResult
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.EvaluateAnswerRequest
import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiApiException
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.network.GeminiTurn
import com.nexora.learning.core.network.LessonExplainRequest
import com.nexora.learning.core.network.LessonQuestionsRequest
import com.nexora.learning.core.network.PracticeGenerateRequest
import com.nexora.learning.core.network.TutorChatRequest
import com.nexora.learning.core.network.TutorHistoryTurn
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.PracticeItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

enum class AiConnectionMode(val label: String) {
    DIRECT_BYOK("Direct Gemini API"),
    SERVER_GATEWAY("Server Gateway"),
    UNCONFIGURED("Offline Curriculum"),
}

data class AiContentResult<T>(
    val payload: T,
    val notice: String? = null,
    val fromCache: Boolean = false,
)

data class DoubtTurnOutcome(
    val source: String,
    val notice: String? = null,
    val error: Boolean = false,
)

data class AiConnectionTestResult(
    val ok: Boolean,
    val mode: AiConnectionMode,
    val model: String = "",
    val message: String,
)

@Serializable
private data class AiEvalDto(
    val correct: Boolean = false,
    val scorePercent: Int = 0,
    val feedback: String = "",
    val misconception: String = "",
    val improvementTip: String = "",
)

/**
 * Unified AI orchestrator for NEXORA's five-stage sequential learning journey.
 * - Supports BOTH secure Server Gateway mode AND encrypted on-device Direct Gemini BYOK mode.
 * - Strictly caches generated payloads in Room (`lesson_ai_cache`) so revisiting or offline works instantly.
 * - Deduplicates in-flight requests per cache key to prevent duplicate API calls.
 * - Enforces structured tutor pedagogy across every prompt.
 */
class LessonAiService(
    private val db: NexoraDatabase,
    private val prefs: PreferencesManager,
    private val credentials: SecureCredentialStore,
) {
    private val cacheDao = db.lessonAiCacheDao()
    private val tutorDao = db.tutorDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val inFlightMutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<String>>()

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

    suspend fun testDirectGemini(apiKeyOverride: String? = null, modelOverride: String? = null): AiConnectionTestResult {
        val p = prefs.preferences.first()
        val key = apiKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: credentials.loadGeminiApiKey().orEmpty()
        val model = GeminiApiClient.normalizeModel(modelOverride ?: p.geminiModel)
        if (key.isEmpty()) {
            return AiConnectionTestResult(false, AiConnectionMode.UNCONFIGURED, model, "No Gemini API key saved.")
        }
        return GeminiApiClient.testConnection(key, model).fold(
            onSuccess = { usedModel ->
                AiConnectionTestResult(
                    ok = true,
                    mode = AiConnectionMode.DIRECT_BYOK,
                    model = usedModel,
                    message = "Connected to Google Gemini ($usedModel).",
                )
            },
            onFailure = { err ->
                AiConnectionTestResult(
                    ok = false,
                    mode = AiConnectionMode.DIRECT_BYOK,
                    model = model,
                    message = err.message ?: "Unable to connect to Google Gemini.",
                )
            },
        )
    }

    suspend fun testServerGateway(urlOverride: String? = null): AiConnectionTestResult {
        val p = prefs.preferences.first()
        val raw = (urlOverride ?: p.aiBackendUrl).trim()
        if (raw.isEmpty()) {
            return AiConnectionTestResult(false, AiConnectionMode.UNCONFIGURED, "", "Enter your server gateway URL.")
        }
        val api = ApiClientFactory.getApi(raw)
            ?: return AiConnectionTestResult(
                false,
                AiConnectionMode.SERVER_GATEWAY,
                "",
                "Invalid URL. Use https:// for remote hosts (http:// allowed only for localhost, 127.0.0.1, or 10.0.2.2).",
            )
        return try {
            val health = api.health()
            if (!health.liveAiEnabled) {
                AiConnectionTestResult(
                    ok = false,
                    mode = AiConnectionMode.SERVER_GATEWAY,
                    message = "Server reached (v${health.version}), but GEMINI_API_KEY / AI_API_KEY is not configured on the server.",
                )
            } else {
                val probe = runCatching { api.testGemini() }.getOrNull()
                if (probe != null) {
                    AiConnectionTestResult(
                        ok = probe.ok,
                        mode = AiConnectionMode.SERVER_GATEWAY,
                        model = probe.model,
                        message = probe.message.ifBlank { if (probe.ok) "Connected via ${probe.provider}." else "Server AI check failed." },
                    )
                } else {
                    AiConnectionTestResult(
                        ok = true,
                        mode = AiConnectionMode.SERVER_GATEWAY,
                        message = "Connected · v${health.version} · provider=${health.provider}",
                    )
                }
            }
        } catch (e: SocketTimeoutException) {
            AiConnectionTestResult(false, AiConnectionMode.SERVER_GATEWAY, message = "Connection timed out.")
        } catch (e: HttpException) {
            AiConnectionTestResult(false, AiConnectionMode.SERVER_GATEWAY, message = "Server returned HTTP ${e.code()}.")
        } catch (e: IOException) {
            AiConnectionTestResult(false, AiConnectionMode.SERVER_GATEWAY, message = "Network error reaching server: ${e.message ?: "offline"}.")
        } catch (e: Exception) {
            AiConnectionTestResult(false, AiConnectionMode.SERVER_GATEWAY, message = e.message ?: "Connection failed.")
        }
    }

    /**
     * Stage 1 — LEARN: Returns cached AI explanation or builds clean curriculum sections.
     */
    suspend fun getOrGenerateLearnContent(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        forceRefresh: Boolean = false,
    ): AiContentResult<GeneratedLearnPayload> {
        val cacheKey = "${lesson.id}|${difficulty.label}|LEARN_EXPLANATION"
        if (!forceRefresh) {
            cacheDao.get(cacheKey)?.let { cached ->
                val decoded = runCatching { json.decodeFromString<GeneratedLearnPayload>(cached.contentJson) }.getOrNull()
                if (decoded != null && decoded.sections.isNotEmpty()) {
                    return AiContentResult(decoded, fromCache = true)
                }
            }
        }

        val fallback = LessonContentBuilder.buildLearnSections(lesson, difficulty)
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return AiContentResult(fallback)
        }

        return try {
            val rawPayloadJson = deduplicatedCall(cacheKey) {
                val p = prefs.preferences.first()
                when (mode) {
                    AiConnectionMode.DIRECT_BYOK -> {
                        val key = credentials.loadGeminiApiKey()
                            ?: throw GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "Gemini API key missing.")
                        val resp = GeminiApiClient.generateContent(
                            apiKey = key,
                            model = p.geminiModel,
                            systemInstruction = tutorSystemPrompt(course, chapterTitle, lesson, difficulty),
                            turns = listOf(
                                GeminiTurn(
                                    role = "user",
                                    text = buildLearnPrompt(course, chapterTitle, lesson, difficulty),
                                ),
                            ),
                            temperature = 0.3,
                            maxOutputTokens = 2200,
                            expectJson = true,
                        ).getOrThrow()
                        val sections = json.decodeFromString<List<LearnSection>>(GeminiApiClient.stripJsonFences(resp.text))
                        if (sections.isEmpty()) throw IllegalStateException("AI returned empty lesson sections.")
                        json.encodeToString(
                            GeneratedLearnPayload(
                                sections = sections,
                                source = "gemini",
                                model = resp.model,
                            ),
                        )
                    }
                    AiConnectionMode.SERVER_GATEWAY -> {
                        val api = ApiClientFactory.getApi(p.aiBackendUrl)
                            ?: throw IllegalStateException("Invalid server gateway URL.")
                        val resp = api.explainLesson(
                            LessonExplainRequest(
                                courseTitle = course.title,
                                categoryTitle = course.categoryTitle,
                                chapterTitle = chapterTitle,
                                lessonTitle = lesson.title,
                                lessonSummary = lesson.summary,
                                keyConcepts = lesson.keyConcepts,
                                prerequisites = lesson.prerequisites,
                                difficulty = difficulty.label,
                                referenceBody = lesson.explanation.take(1800),
                            ),
                        )
                        if (resp.sections.isEmpty()) throw IllegalStateException("Server returned empty lesson sections.")
                        json.encodeToString(
                            GeneratedLearnPayload(
                                sections = resp.sections,
                                source = resp.provider.ifBlank { "backend" },
                                model = resp.model,
                            ),
                        )
                    }
                    AiConnectionMode.UNCONFIGURED -> throw IllegalStateException("Unconfigured")
                }
            }
            val parsed = json.decodeFromString<GeneratedLearnPayload>(rawPayloadJson)
            cacheDao.put(
                LessonAiCacheEntity(
                    cacheKey = cacheKey,
                    lessonId = lesson.id,
                    difficulty = difficulty.label,
                    kind = "LEARN_EXPLANATION",
                    contentJson = rawPayloadJson,
                    provider = parsed.source,
                    model = parsed.model,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            AiContentResult(parsed)
        } catch (e: Exception) {
            AiContentResult(fallback, notice = "Showing built-in lesson content (${friendlyError(e)}).")
        }
    }

    /**
     * Stage 2 — PRACTICE: Returns cached AI practice exercises (Easy -> Medium -> Hard)
     * tailored to the lesson just completed, or falls back to curriculum-grounded items.
     */
    suspend fun getOrGeneratePracticeSet(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        practiceBank: List<PracticeItem>,
        forceRefresh: Boolean = false,
    ): AiContentResult<GeneratedPracticePayload> {
        val cacheKey = "${lesson.id}|${difficulty.label}|PRACTICE_SET"
        if (!forceRefresh) {
            cacheDao.get(cacheKey)?.let { cached ->
                val decoded = runCatching { json.decodeFromString<GeneratedPracticePayload>(cached.contentJson) }.getOrNull()
                if (decoded != null && decoded.items.isNotEmpty()) {
                    return AiContentResult(decoded, fromCache = true)
                }
            }
        }

        val fallback = LessonContentBuilder.buildPracticeSet(course, lesson, practiceBank)
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return AiContentResult(fallback)
        }

        return try {
            val rawPayloadJson = deduplicatedCall(cacheKey) {
                val p = prefs.preferences.first()
                when (mode) {
                    AiConnectionMode.DIRECT_BYOK -> {
                        val key = credentials.loadGeminiApiKey()
                            ?: throw GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "Gemini API key missing.")
                        val resp = GeminiApiClient.generateContent(
                            apiKey = key,
                            model = p.geminiModel,
                            systemInstruction = tutorSystemPrompt(course, chapterTitle, lesson, difficulty),
                            turns = listOf(
                                GeminiTurn(role = "user", text = buildPracticePrompt(course, chapterTitle, lesson, difficulty)),
                            ),
                            temperature = 0.4,
                            maxOutputTokens = 2000,
                            expectJson = true,
                        ).getOrThrow()
                        val rawItems = json.decodeFromString<List<LessonPracticeItem>>(GeminiApiClient.stripJsonFences(resp.text))
                        val valid = sanitizePracticeItems(rawItems, lesson.id)
                        if (valid.isEmpty()) throw IllegalStateException("AI returned invalid practice exercises.")
                        json.encodeToString(GeneratedPracticePayload(valid, source = "gemini", model = resp.model))
                    }
                    AiConnectionMode.SERVER_GATEWAY -> {
                        val api = ApiClientFactory.getApi(p.aiBackendUrl)
                            ?: throw IllegalStateException("Invalid server gateway URL.")
                        val resp = api.generatePractice(
                            PracticeGenerateRequest(
                                courseTitle = "${course.title} — ${lesson.title}",
                                completedLessons = listOf(lesson.title),
                                weakTopics = lesson.keyConcepts.take(4),
                                count = 4,
                                difficulty = difficulty.label,
                            ),
                        )
                        val mapped = resp.items.mapIndexed { idx, dto ->
                            LessonPracticeItem(
                                id = "${lesson.id}-ai-p-$idx",
                                difficulty = when (idx) { 0 -> "Easy"; 1, 2 -> "Medium"; else -> "Hard" },
                                type = when (dto.type.uppercase()) {
                                    "FILL_BLANK" -> "FILL_BLANK"
                                    "SHORT_ANSWER", "PROBLEM_SOLVING" -> "SHORT_ANSWER"
                                    else -> "MCQ"
                                },
                                prompt = dto.prompt,
                                options = dto.options,
                                correctIndex = dto.correctIndex.coerceIn(0, (dto.options.size - 1).coerceAtLeast(0)),
                                acceptedAnswers = dto.acceptedAnswers,
                                keywords = dto.keywords,
                                hint = dto.hints.firstOrNull().orEmpty(),
                                explanation = dto.explanation,
                                solutionSteps = dto.solutionSteps,
                                isAiGenerated = true,
                            )
                        }.filter { it.prompt.isNotBlank() }
                        if (mapped.isEmpty()) throw IllegalStateException("Server returned no practice items.")
                        json.encodeToString(GeneratedPracticePayload(mapped, source = resp.provider.ifBlank { "backend" }, model = resp.model))
                    }
                    AiConnectionMode.UNCONFIGURED -> throw IllegalStateException("Unconfigured")
                }
            }
            val parsed = json.decodeFromString<GeneratedPracticePayload>(rawPayloadJson)
            cacheDao.put(
                LessonAiCacheEntity(
                    cacheKey = cacheKey,
                    lessonId = lesson.id,
                    difficulty = difficulty.label,
                    kind = "PRACTICE_SET",
                    contentJson = rawPayloadJson,
                    provider = parsed.source,
                    model = parsed.model,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            AiContentResult(parsed)
        } catch (e: Exception) {
            AiContentResult(fallback, notice = "Using built-in lesson practice (${friendlyError(e)}).")
        }
    }

    /**
     * Stage 3 — QUESTIONS: Returns cached 6–8 lesson-specific questions spanning
     * MCQ, MULTI_SELECT, TRUE_FALSE, and SHORT_ANSWER.
     */
    suspend fun getOrGenerateQuestionSet(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        practiceBank: List<PracticeItem>,
        forceRefresh: Boolean = false,
    ): AiContentResult<GeneratedQuizPayload> {
        val cacheKey = "${lesson.id}|${difficulty.label}|QUESTION_SET"
        if (!forceRefresh) {
            cacheDao.get(cacheKey)?.let { cached ->
                val decoded = runCatching { json.decodeFromString<GeneratedQuizPayload>(cached.contentJson) }.getOrNull()
                if (decoded != null && decoded.items.isNotEmpty()) {
                    return AiContentResult(decoded, fromCache = true)
                }
            }
        }

        val fallback = LessonContentBuilder.buildQuestionSet(course, lesson, practiceBank)
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return AiContentResult(fallback)
        }

        return try {
            val rawPayloadJson = deduplicatedCall(cacheKey) {
                val p = prefs.preferences.first()
                when (mode) {
                    AiConnectionMode.DIRECT_BYOK -> {
                        val key = credentials.loadGeminiApiKey()
                            ?: throw GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "Gemini API key missing.")
                        val resp = GeminiApiClient.generateContent(
                            apiKey = key,
                            model = p.geminiModel,
                            systemInstruction = tutorSystemPrompt(course, chapterTitle, lesson, difficulty),
                            turns = listOf(
                                GeminiTurn(role = "user", text = buildQuestionsPrompt(course, chapterTitle, lesson, difficulty)),
                            ),
                            temperature = 0.35,
                            maxOutputTokens = 2600,
                            expectJson = true,
                        ).getOrThrow()
                        val rawItems = json.decodeFromString<List<LessonQuizItem>>(GeminiApiClient.stripJsonFences(resp.text))
                        val valid = sanitizeQuizItems(rawItems, lesson.id)
                        if (valid.size < 4) throw IllegalStateException("AI returned too few valid questions.")
                        json.encodeToString(GeneratedQuizPayload(valid, source = "gemini", model = resp.model))
                    }
                    AiConnectionMode.SERVER_GATEWAY -> {
                        val api = ApiClientFactory.getApi(p.aiBackendUrl)
                            ?: throw IllegalStateException("Invalid server gateway URL.")
                        val resp = api.generateLessonQuestions(
                            LessonQuestionsRequest(
                                courseTitle = course.title,
                                chapterTitle = chapterTitle,
                                lessonTitle = lesson.title,
                                lessonSummary = lesson.summary,
                                keyConcepts = lesson.keyConcepts,
                                difficulty = difficulty.label,
                                count = 8,
                            ),
                        )
                        val valid = sanitizeQuizItems(resp.items, lesson.id)
                        if (valid.isEmpty()) throw IllegalStateException("Server returned empty question set.")
                        json.encodeToString(GeneratedQuizPayload(valid, source = resp.provider.ifBlank { "backend" }, model = resp.model))
                    }
                    AiConnectionMode.UNCONFIGURED -> throw IllegalStateException("Unconfigured")
                }
            }
            val parsed = json.decodeFromString<GeneratedQuizPayload>(rawPayloadJson)
            cacheDao.put(
                LessonAiCacheEntity(
                    cacheKey = cacheKey,
                    lessonId = lesson.id,
                    difficulty = difficulty.label,
                    kind = "QUESTION_SET",
                    contentJson = rawPayloadJson,
                    provider = parsed.source,
                    model = parsed.model,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            AiContentResult(parsed)
        } catch (e: Exception) {
            AiContentResult(fallback, notice = "Using built-in lesson quiz (${friendlyError(e)}).")
        }
    }

    /**
     * Evaluates a short-answer response via Gemini / Server Gateway when available,
     * falling back cleanly to LessonQuizGrader rubric if offline or unconfigured.
     */
    suspend fun evaluateShortAnswer(
        course: Course,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        prompt: String,
        expectedExplanation: String,
        keywords: List<String>,
        acceptedAnswers: List<String>,
        userAnswer: String,
    ): QuizEvalResult {
        val localResult = LessonQuizGrader.gradeQuizItem(
            item = LessonQuizItem(
                id = "eval",
                type = "SHORT_ANSWER",
                prompt = prompt,
                acceptedAnswers = acceptedAnswers,
                keywords = keywords,
                explanation = expectedExplanation,
            ),
            selectedIndices = emptySet(),
            textInput = userAnswer,
        )
        if (userAnswer.trim().length < 2) return localResult
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) return localResult

        return runCatching {
            val p = prefs.preferences.first()
            when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val key = credentials.loadGeminiApiKey() ?: return localResult
                    val evalPrompt = """
                        Evaluate the student's short answer for "${lesson.title}" (${course.title}, ${difficulty.label} level).
                        Question: $prompt
                        Expected concepts / reference: $expectedExplanation
                        Student answer: $userAnswer
                        Return STRICT JSON only:
                        {"correct": boolean, "scorePercent": 0-100, "feedback": "constructive 2-sentence explanation of why right or wrong", "misconception": "optional", "improvementTip": "optional"}
                    """.trimIndent()
                    val resp = GeminiApiClient.generateContent(
                        apiKey = key,
                        model = p.geminiModel,
                        systemInstruction = "You are a constructive, accurate academic tutor. Output strict valid JSON only.",
                        turns = listOf(GeminiTurn("user", evalPrompt)),
                        temperature = 0.15,
                        maxOutputTokens = 450,
                        expectJson = true,
                    ).getOrThrow()
                    val dto = json.decodeFromString<AiEvalDto>(GeminiApiClient.stripJsonFences(resp.text))
                    val feedbackText = buildString {
                        append(dto.feedback.trim().ifBlank { expectedExplanation })
                        if (!dto.correct && dto.improvementTip.isNotBlank()) {
                            append(" Tip: ${dto.improvementTip.trim()}")
                        }
                    }
                    QuizEvalResult(
                        correct = dto.correct,
                        scorePercent = dto.scorePercent.coerceIn(0, 100),
                        feedback = feedbackText,
                        gradedByAi = true,
                    )
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val api = ApiClientFactory.getApi(p.aiBackendUrl) ?: return localResult
                    val dto = api.evaluateAnswer(
                        EvaluateAnswerRequest(
                            prompt = prompt,
                            expectedAnswer = expectedExplanation,
                            userAnswer = userAnswer,
                            subjectTitle = "${course.title} — ${lesson.title}",
                        ),
                    ).evaluation
                    val feedbackText = buildString {
                        append(dto.feedback.trim().ifBlank { expectedExplanation })
                        if (!dto.correct && dto.improvementTip.isNotBlank()) {
                            append(" Tip: ${dto.improvementTip.trim()}")
                        }
                    }
                    QuizEvalResult(dto.correct, dto.scorePercent.coerceIn(0, 100), feedbackText, gradedByAi = true)
                }
                AiConnectionMode.UNCONFIGURED -> localResult
            }
        }.getOrDefault(localResult)
    }

    /**
     * Stage 4 — DOUBT SOLVING: Full contextual AI tutor conversation supporting optional image upload
     * (textbook photo / question screenshot) and persistent Room history (`threadId = "lesson:${lesson.id}"`).
     */
    suspend fun sendDoubtMessage(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        practiceSummary: String,
        quizMistakes: List<String>,
        recentHistory: List<ChatMessageEntity>,
        userText: String,
        action: String = "ask",
        imageBase64: String? = null,
        imageMimeType: String? = null,
        attachmentLabel: String? = null,
    ): DoubtTurnOutcome {
        val threadId = "lesson:${lesson.id}"
        val trimmed = userText.trim().ifBlank {
            if (!imageBase64.isNullOrBlank()) "Please read this attached image and explain it step by step in the context of this lesson." else ""
        }
        if (trimmed.isEmpty()) return DoubtTurnOutcome(source = "none", notice = "Type a doubt or attach an image first.")

        val now = System.currentTimeMillis()
        tutorDao.upsertThread(
            LearningThreadEntity(
                threadId = threadId,
                title = lesson.title.take(60),
                lessonId = lesson.id,
                mode = "learning_tutor",
                updatedAtMs = now,
            ),
        )
        tutorDao.insertMessage(
            ChatMessageEntity(
                threadId = threadId,
                lessonId = lesson.id,
                role = "user",
                mode = "learning_tutor",
                eli5 = action == "eli5",
                source = "user",
                content = trimmed,
                createdAtMs = now,
                attachmentLabel = attachmentLabel,
            ),
        )

        val mode = resolveActiveMode()
        val systemPrompt = buildDoubtSystemPrompt(course, chapterTitle, lesson, difficulty, practiceSummary, quizMistakes)
        val historyTurns = recentHistory.takeLast(10)

        if (mode == AiConnectionMode.DIRECT_BYOK) {
            val key = credentials.loadGeminiApiKey()
            val p = prefs.preferences.first()
            if (key != null) {
                val turns = buildList {
                    historyTurns.forEach { h ->
                        add(GeminiTurn(role = if (h.role == "assistant") "model" else "user", text = h.content.take(1800)))
                    }
                    add(
                        GeminiTurn(
                            role = "user",
                            text = trimmed,
                            imageBase64 = imageBase64,
                            imageMimeType = imageMimeType,
                        ),
                    )
                }
                val resp = GeminiApiClient.generateContent(
                    apiKey = key,
                    model = p.geminiModel,
                    systemInstruction = systemPrompt,
                    turns = turns,
                    temperature = if (action == "eli5") 0.5 else 0.35,
                    maxOutputTokens = 1600,
                )
                if (resp.isSuccess) {
                    val out = resp.getOrThrow()
                    tutorDao.insertMessage(
                        ChatMessageEntity(
                            threadId = threadId,
                            lessonId = lesson.id,
                            role = "assistant",
                            mode = "learning_tutor",
                            eli5 = action == "eli5",
                            source = "gemini",
                            content = out.text,
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    return DoubtTurnOutcome(source = "gemini")
                } else {
                    val err = resp.exceptionOrNull()
                    val fallbackMsg = if (!imageBase64.isNullOrBlank()) {
                        "I couldn't analyze the attached image right now (${friendlyError(err)}). You can retry or describe the problem in text."
                    } else {
                        OfflineTutorEngine.respond(trimmed, action, difficulty.label, action == "eli5", course, lesson)
                    }
                    tutorDao.insertMessage(
                        ChatMessageEntity(
                            threadId = threadId,
                            lessonId = lesson.id,
                            role = "assistant",
                            mode = "learning_tutor",
                            eli5 = action == "eli5",
                            source = "offline",
                            content = fallbackMsg,
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    return DoubtTurnOutcome(source = "offline", notice = friendlyError(err), error = true)
                }
            }
        }

        if (mode == AiConnectionMode.SERVER_GATEWAY) {
            val p = prefs.preferences.first()
            val api = ApiClientFactory.getApi(p.aiBackendUrl)
            if (api != null) {
                val resp = runCatching {
                    api.tutorChat(
                        TutorChatRequest(
                            message = trimmed,
                            mode = "learning_tutor",
                            eli5 = action == "eli5",
                            action = action,
                            subjectTitle = course.title,
                            chapterTitle = chapterTitle,
                            lessonTitle = lesson.title,
                            lessonSummary = lesson.summary,
                            lessonKeyConcepts = lesson.keyConcepts,
                            difficulty = difficulty.label,
                            history = historyTurns.map { TutorHistoryTurn(it.role, it.content.take(1200)) },
                            imageBase64 = imageBase64,
                            imageMimeType = imageMimeType,
                        ),
                    )
                }
                if (resp.isSuccess) {
                    val out = resp.getOrThrow()
                    tutorDao.insertMessage(
                        ChatMessageEntity(
                            threadId = threadId,
                            lessonId = lesson.id,
                            role = "assistant",
                            mode = out.mode,
                            eli5 = action == "eli5",
                            source = out.provider.ifBlank { "backend" },
                            content = out.reply,
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    return DoubtTurnOutcome(source = out.provider.ifBlank { "backend" })
                } else {
                    val errMsg = friendlyError(resp.exceptionOrNull())
                    val fallbackMsg = if (!imageBase64.isNullOrBlank()) {
                        "I couldn't analyze the attached image via the server ($errMsg). Retry or type out the question."
                    } else {
                        OfflineTutorEngine.respond(trimmed, action, difficulty.label, action == "eli5", course, lesson)
                    }
                    tutorDao.insertMessage(
                        ChatMessageEntity(
                            threadId = threadId,
                            lessonId = lesson.id,
                            role = "assistant",
                            mode = "learning_tutor",
                            eli5 = action == "eli5",
                            source = "offline",
                            content = fallbackMsg,
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    return DoubtTurnOutcome(source = "offline", notice = errMsg, error = true)
                }
            }
        }

        // Honest offline fallback (never fakes image reading)
        val offlineText = if (!imageBase64.isNullOrBlank()) {
            "Image analysis requires a live Google Gemini API key (Direct mode or Server Gateway). Configure your key in Settings → Google Gemini API to inspect photos of questions or textbook pages. Meanwhile, type the text of the question and I'll help using the built-in lesson guide."
        } else {
            OfflineTutorEngine.respond(trimmed, action, difficulty.label, action == "eli5", course, lesson)
        }
        tutorDao.insertMessage(
            ChatMessageEntity(
                threadId = threadId,
                lessonId = lesson.id,
                role = "assistant",
                mode = "learning_tutor",
                eli5 = action == "eli5",
                source = "offline",
                content = offlineText,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
        return DoubtTurnOutcome(
            source = "offline",
            notice = "Configure Google Gemini in Settings for live contextual tutoring & image solving.",
        )
    }

    private suspend fun deduplicatedCall(key: String, block: suspend () -> String): String {
        val (deferred, isOwner) = inFlightMutex.withLock {
            val existing = inFlight[key]
            if (existing != null) existing to false
            else {
                val created = CompletableDeferred<String>()
                inFlight[key] = created
                created to true
            }
        }
        if (!isOwner) return deferred.await()
        return try {
            val value = block()
            deferred.complete(value)
            value
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            inFlightMutex.withLock {
                if (inFlight[key] === deferred) inFlight.remove(key)
            }
        }
    }

    private fun sanitizePracticeItems(raw: List<LessonPracticeItem>, lessonId: String): List<LessonPracticeItem> =
        raw.mapIndexedNotNull { idx, item ->
            val prompt = item.prompt.trim()
            if (prompt.isEmpty()) return@mapIndexedNotNull null
            val normType = when (item.type.uppercase()) {
                "FILL_BLANK" -> "FILL_BLANK"
                "SHORT_ANSWER" -> "SHORT_ANSWER"
                else -> if (item.options.size >= 2) "MCQ" else "SHORT_ANSWER"
            }
            item.copy(
                id = "${lessonId}-ai-p-$idx",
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

    private fun sanitizeQuizItems(raw: List<LessonQuizItem>, lessonId: String): List<LessonQuizItem> =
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
                id = "${lessonId}-ai-q-$idx",
                type = normType,
                options = options,
                correctIndices = validIndices,
                isAiGenerated = true,
            )
        }.take(10)

    private fun tutorSystemPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
    ): String = """
        You are NEXORA, a calm, structured personal AI tutor.
        Strict Teaching Behaviour:
        - Teach before testing; never skip prerequisite concepts.
        - Adapt language and depth strictly for ${difficulty.label} learners.
        - Keep sections concise and scannable so students are never overwhelmed.
        - Explain mistakes constructively and focus on WHY.
        - Stay strictly aligned with this lesson — never generate unrelated topics.
        Current Context:
        - Subject: ${course.categoryTitle} / ${course.title}
        - Chapter: $chapterTitle
        - Lesson: ${lesson.title}
        - Summary: ${lesson.summary}
        - Key Concepts: ${lesson.keyConcepts.joinToString(", ")}
        - Prerequisites: ${lesson.prerequisites.joinToString(", ")}
    """.trimIndent()

    private fun buildLearnPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
    ): String = """
        Break down the lesson "${lesson.title}" into 4–5 small, digestible sequential sections for a ${difficulty.label} student.
        Reference syllabus content:
        ${lesson.explanation.take(1800)}
        Worked example: ${lesson.exampleTitle} — ${lesson.exampleBody.take(600)}
        Misconceptions: ${lesson.misconceptions.joinToString(" | ")}
        Revision notes: ${lesson.revisionNotes.joinToString(" | ")}
        Return STRICT JSON ARRAY ONLY (no markdown fences) with objects:
        [{"id":"overview","title":"...","body":"Markdown explanation","kind":"OVERVIEW|CONCEPT|EXAMPLE|TAKEAWAYS","bullets":["..."],"codeSnippet":"","walkthroughSteps":["..."],"includeVisuals":false}]
        Rules:
        - Section 1 (OVERVIEW): brief goal, why it matters, and prerequisites.
        - Section 2 (CONCEPT): step-by-step simple explanation adapted for ${difficulty.label}.
        - Section 3 (EXAMPLE): concrete worked example with walkthroughSteps.
        - Section 4 (TAKEAWAYS): concise revision bullets + common pitfall to avoid.
    """.trimIndent()

    private fun buildPracticePrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
    ): String = """
        Generate 4 progressive practice exercises strictly grounded in "${lesson.title}" (${course.title} / $chapterTitle) for ${difficulty.label} learners.
        Order them Easy -> Medium -> Medium -> Hard.
        Mix MCQ, FILL_BLANK, and SHORT_ANSWER.
        Key concepts: ${lesson.keyConcepts.joinToString(", ")}
        Worked example: ${lesson.exampleTitle}
        Return STRICT JSON ARRAY ONLY:
        [{"id":"p1","difficulty":"Easy|Medium|Hard","type":"MCQ|FILL_BLANK|SHORT_ANSWER","prompt":"...","options":["A","B","C","D"],"correctIndex":0,"acceptedAnswers":["..."],"keywords":["..."],"hint":"...","explanation":"why correct/incorrect","solutionSteps":["step 1","step 2"]}]
    """.trimIndent()

    private fun buildQuestionsPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
    ): String = """
        Generate 8 assessment questions strictly testing "${lesson.title}" (${course.title} / $chapterTitle) at ${difficulty.label} difficulty.
        Must include ALL 4 types:
        - 3 MCQ (4 options, 1 correctIndex in correctIndices)
        - 2 MULTI_SELECT (4 options, 2-3 correct indices in correctIndices)
        - 2 TRUE_FALSE (options ["True","False"], 1 index in correctIndices)
        - 1 SHORT_ANSWER (options [], correctIndices [], provide keywords & explanation)
        Key concepts: ${lesson.keyConcepts.joinToString(", ")}
        Return STRICT JSON ARRAY ONLY:
        [{"id":"q1","type":"MCQ|MULTI_SELECT|TRUE_FALSE|SHORT_ANSWER","prompt":"...","options":["..."],"correctIndices":[0],"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"clear explanation"}]
    """.trimIndent()

    private fun buildDoubtSystemPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        practiceSummary: String,
        quizMistakes: List<String>,
    ): String = buildString {
        appendLine(tutorSystemPrompt(course, chapterTitle, lesson, difficulty))
        appendLine("You are currently in Stage 4 (DOUBT SOLVING). Answer the student's follow-up doubts clearly, patiently, and concisely using Markdown.")
        appendLine("If an image is attached, read the question or textbook page shown carefully and explain it step-by-step connected to this lesson.")
        if (practiceSummary.isNotBlank()) appendLine("Student's Stage 2 Practice performance: $practiceSummary")
        if (quizMistakes.isNotEmpty()) appendLine("Student's Stage 3 Quiz mistakes to watch for:\n- ${quizMistakes.take(4).joinToString("\n- ")}")
        appendLine("Worked example reference: ${lesson.exampleTitle}\n${lesson.exampleBody.take(450)}")
    }

    private fun friendlyError(err: Throwable?): String = when (err) {
        is GeminiApiException -> err.message
        is HttpException -> when (err.code()) {
            401, 403 -> "Invalid API key or permission denied."
            404 -> "Selected model or endpoint unavailable."
            429 -> "Rate limit or quota reached. Try again shortly."
            503 -> "AI provider is not configured on the server."
            else -> "Server returned HTTP ${err.code()}."
        }
        is SocketTimeoutException -> "Request timed out. Check your connection."
        is IOException -> "Network unavailable."
        else -> err?.message?.take(120) ?: "AI unavailable."
    }
}
