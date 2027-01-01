package com.nexora.learning.data.repository

import com.nexora.learning.core.database.ChatMessageEntity
import com.nexora.learning.core.database.LearningThreadEntity
import com.nexora.learning.core.database.LessonAiCacheEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.engine.GeneratedLearnPayload
import com.nexora.learning.core.engine.GeneratedPracticePayload
import com.nexora.learning.core.engine.GeneratedQuizPayload
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonPracticeItem
import com.nexora.learning.core.engine.LessonQuizGrader
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.engine.LessonStage
import com.nexora.learning.core.engine.QuizEvalResult
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.EvaluateAnswerRequest
import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiApiException
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.network.GeminiTurn
import com.nexora.learning.core.network.NetworkMonitor
import com.nexora.learning.core.network.TutorChatRequest
import com.nexora.learning.core.network.TutorHistoryTurn
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.PracticeItem
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

enum class AiConnectionMode(val label: String) {
    DIRECT_BYOK("Direct Gemini API"),
    SERVER_GATEWAY("Private Backend Proxy"),
    UNCONFIGURED("Not Configured"),
}

data class AiContentResult<T>(
    val payload: T,
    val notice: String? = null,
    val fromCache: Boolean = false,
    val isUnavailable: Boolean = false,
    val errorKind: GeminiErrorKind? = null,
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
    val strongModel: String = "",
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
 * NEXORA 2.0 Lesson AI Orchestrator.
 * Non-negotiable honesty guarantees:
 * - Zero fake AI responses or hardcoded demo lesson fallbacks.
 * - Previously generated content saved in Room remains available offline ("Saved offline").
 * - Ungenerated content requires internet + verified Gemini model (or backend proxy).
 * - Uses verified fast model for lessons/practice/quizzes and strong model for complex doubts.
 */
class LessonAiService(
    private val db: NexoraDatabase,
    private val prefs: PreferencesManager,
    private val credentials: SecureCredentialStore,
    private val aiCourses: AiCourseService,
    private val networkMonitor: NetworkMonitor,
) {
    private val cacheDao = db.lessonAiCacheDao()
    private val tutorDao = db.tutorDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun resolveActiveMode(): AiConnectionMode = aiCourses.resolveActiveMode()

    suspend fun testDirectGemini(apiKeyOverride: String? = null, modelOverride: String? = null): AiConnectionTestResult {
        val disc = aiCourses.discoverAndVerifyDirect(apiKeyOverride, modelOverride)
        return AiConnectionTestResult(
            ok = disc.ok,
            mode = if (disc.errorKind == GeminiErrorKind.UNCONFIGURED) AiConnectionMode.UNCONFIGURED else AiConnectionMode.DIRECT_BYOK,
            model = disc.fastModel,
            strongModel = disc.strongModel,
            message = disc.message,
        )
    }

    suspend fun testServerGateway(urlOverride: String? = null): AiConnectionTestResult {
        val disc = aiCourses.discoverAndVerifyGateway(urlOverride)
        return AiConnectionTestResult(
            ok = disc.ok,
            mode = AiConnectionMode.SERVER_GATEWAY,
            model = disc.fastModel,
            strongModel = disc.strongModel,
            message = disc.message,
        )
    }

    /**
     * Stage 1 — LEARN: Returns saved offline lesson sections OR generates complete lesson content
     * via Gemini using verified model discovery. Never fabricates static demo content.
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
            // Check canonical ai_lessons table (persisted full lesson payload)
            db.aiCourseDao().getLesson(lesson.id)?.takeIf { it.hasFullContent && it.contentJson.isNotBlank() }?.let { row ->
                val full = runCatching {
                    json.decodeFromString<com.nexora.learning.core.network.FullLessonContentDto>(row.contentJson)
                }.getOrNull()
                if (full != null && full.sections.isNotEmpty()) {
                    return AiContentResult(GeneratedLearnPayload(full.sections, row.provider, row.model), fromCache = true)
                }
            }
        }

        val generated = aiCourses.ensureFullLessonContent(course.id, lesson.id, difficulty, forceRefresh)
        return generated.fold(
            onSuccess = { full ->
                val lessonRow = db.aiCourseDao().getLesson(lesson.id)
                AiContentResult(
                    payload = GeneratedLearnPayload(
                        sections = full.sections,
                        source = lessonRow?.provider ?: "gemini",
                        model = lessonRow?.model.orEmpty(),
                    ),
                    fromCache = false,
                )
            },
            onFailure = { err ->
                val kind = (err as? AiCourseException)?.errorKind ?: GeminiErrorKind.NETWORK_ERROR
                AiContentResult(
                    payload = GeneratedLearnPayload(emptyList(), source = "unavailable"),
                    notice = err.message ?: "Unable to generate lesson content.",
                    isUnavailable = true,
                    errorKind = kind,
                )
            },
        )
    }

    /**
     * Stage 2 — PRACTICE: Returns saved Room practice exercises or generates them live via Gemini.
     */
    suspend fun getOrGeneratePracticeSet(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        @Suppress("UNUSED_PARAMETER") practiceBank: List<PracticeItem>,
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
            val savedRows = db.aiCourseDao().getPracticeForLesson(lesson.id)
            if (savedRows.isNotEmpty()) {
                val items = savedRows.mapNotNull { r ->
                    runCatching { json.decodeFromString<LessonPracticeItem>(r.payloadJson) }.getOrNull()
                }
                if (items.isNotEmpty()) {
                    return AiContentResult(GeneratedPracticePayload(items, "saved", ""), fromCache = true)
                }
            }
        }

        val generated = aiCourses.ensureFullLessonContent(course.id, lesson.id, difficulty, forceRefresh)
        return generated.fold(
            onSuccess = { full ->
                val row = db.aiCourseDao().getLesson(lesson.id)
                if (full.practice.isEmpty()) {
                    AiContentResult(
                        payload = GeneratedPracticePayload(emptyList(), "unavailable"),
                        notice = "Gemini returned no practice exercises for this lesson. Tap Retry.",
                        isUnavailable = true,
                        errorKind = GeminiErrorKind.INVALID_RESPONSE,
                    )
                } else {
                    AiContentResult(GeneratedPracticePayload(full.practice, row?.provider ?: "gemini", row?.model.orEmpty()))
                }
            },
            onFailure = { err ->
                AiContentResult(
                    payload = GeneratedPracticePayload(emptyList(), "unavailable"),
                    notice = err.message ?: "Unable to generate practice exercises.",
                    isUnavailable = true,
                    errorKind = (err as? AiCourseException)?.errorKind ?: GeminiErrorKind.NETWORK_ERROR,
                )
            },
        )
    }

    /**
     * Stage 3 — QUESTIONS: Returns saved 4-type assessment questions or generates them live via Gemini.
     */
    suspend fun getOrGenerateQuestionSet(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        @Suppress("UNUSED_PARAMETER") practiceBank: List<PracticeItem>,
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
            val savedRows = db.aiCourseDao().getQuestionsForLesson(lesson.id)
            if (savedRows.isNotEmpty()) {
                val items = savedRows.mapNotNull { r ->
                    runCatching { json.decodeFromString<LessonQuizItem>(r.payloadJson) }.getOrNull()
                }
                if (items.isNotEmpty()) {
                    return AiContentResult(GeneratedQuizPayload(items, "saved", ""), fromCache = true)
                }
            }
        }

        val generated = aiCourses.ensureFullLessonContent(course.id, lesson.id, difficulty, forceRefresh)
        return generated.fold(
            onSuccess = { full ->
                val row = db.aiCourseDao().getLesson(lesson.id)
                if (full.questions.isEmpty()) {
                    AiContentResult(
                        payload = GeneratedQuizPayload(emptyList(), "unavailable"),
                        notice = "Gemini returned no assessment questions. Tap Retry.",
                        isUnavailable = true,
                        errorKind = GeminiErrorKind.INVALID_RESPONSE,
                    )
                } else {
                    AiContentResult(GeneratedQuizPayload(full.questions, row?.provider ?: "gemini", row?.model.orEmpty()))
                }
            },
            onFailure = { err ->
                AiContentResult(
                    payload = GeneratedQuizPayload(emptyList(), "unavailable"),
                    notice = err.message ?: "Unable to generate questions.",
                    isUnavailable = true,
                    errorKind = (err as? AiCourseException)?.errorKind ?: GeminiErrorKind.NETWORK_ERROR,
                )
            },
        )
    }

    /**
     * Grades short answers via Gemini / Backend Proxy when online & configured;
     * uses transparent local keyword rubric when offline (never labeled "AI Graded").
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
        if (userAnswer.trim().length < 2 || !networkMonitor.isOnline()) return localResult
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) return localResult

        return runCatching {
            val p = prefs.preferences.first()
            when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val key = credentials.loadGeminiApiKey() ?: return localResult
                    val model = aiCourses.ensureDirectModel(preferStrong = false).getOrNull() ?: return localResult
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
                        model = model,
                        systemInstruction = "You are a constructive, accurate academic tutor. Output strict valid JSON only.",
                        turns = listOf(GeminiTurn("user", evalPrompt)),
                        temperature = 0.15,
                        maxOutputTokens = 700,
                        expectJson = true,
                    ).getOrThrow()
                    val dto = json.decodeFromString<AiEvalDto>(GeminiApiClient.stripJsonFences(resp.text))
                    val feedbackText = buildString {
                        append(dto.feedback.trim().ifBlank { expectedExplanation })
                        if (!dto.correct && dto.improvementTip.isNotBlank()) {
                            append(" Tip: ${dto.improvementTip.trim()}")
                        }
                    }
                    QuizEvalResult(dto.correct, dto.scorePercent.coerceIn(0, 100), feedbackText, gradedByAi = true)
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val api = ApiClientFactory.getApi(p.aiBackendUrl) ?: return localResult
                    val dto = api.evaluateAnswer(
                        EvaluateAnswerRequest(prompt, expectedExplanation, userAnswer, "${course.title} — ${lesson.title}"),
                    ).evaluation
                    val feedbackText = buildString {
                        append(dto.feedback.trim().ifBlank { expectedExplanation })
                        if (!dto.correct && dto.improvementTip.isNotBlank()) append(" Tip: ${dto.improvementTip.trim()}")
                    }
                    QuizEvalResult(dto.correct, dto.scorePercent.coerceIn(0, 100), feedbackText, gradedByAi = true)
                }
                AiConnectionMode.UNCONFIGURED -> localResult
            }
        }.getOrDefault(localResult)
    }

    /**
     * Stage 4 — DOUBT SOLVING: Context-aware live tutoring (supports text + images + follow-ups).
     * Never returns fake placeholder answers pretending to be AI.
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
            LearningThreadEntity(threadId, lesson.title.take(60), lesson.id, "learning_tutor", now),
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

        if (!networkMonitor.isOnline()) {
            return DoubtTurnOutcome(
                source = "error",
                notice = "No internet connection. Connect to Wi-Fi or mobile data to ask your AI teacher.",
                error = true,
            )
        }

        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return DoubtTurnOutcome(
                source = "error",
                notice = "Configure your Google Gemini API key or backend proxy in AI Configuration to solve doubts.",
                error = true,
            )
        }

        val systemPrompt = buildDoubtSystemPrompt(course, chapterTitle, lesson, difficulty, practiceSummary, quizMistakes)
        val historyTurns = recentHistory.takeLast(6)

        if (mode == AiConnectionMode.DIRECT_BYOK) {
            val key = credentials.loadGeminiApiKey()
                ?: return DoubtTurnOutcome(source = "error", notice = "Gemini API key missing.", error = true)
            val modelRes = aiCourses.ensureDirectModel(preferStrong = true)
            if (modelRes.isFailure) {
                return DoubtTurnOutcome(source = "error", notice = modelRes.exceptionOrNull()?.message ?: "No verified Gemini model.", error = true)
            }
            var activeModel = modelRes.getOrThrow()
            val turns = buildList {
                historyTurns.forEach { h ->
                    add(GeminiTurn(role = if (h.role == "assistant") "model" else "user", text = h.content.take(1200)))
                }
                add(GeminiTurn("user", trimmed, imageBase64, imageMimeType))
            }
            var resp = GeminiApiClient.generateContent(
                apiKey = key,
                model = activeModel,
                systemInstruction = systemPrompt,
                turns = turns,
                temperature = if (action == "eli5") 0.5 else 0.35,
                maxOutputTokens = 2000,
            )
            // Retry once with auto-rediscovered model if saved model became unavailable
            if ((resp.exceptionOrNull() as? GeminiApiException)?.kind == GeminiErrorKind.MODEL_UNAVAILABLE) {
                val redisc = aiCourses.discoverAndVerifyDirect(key)
                if (redisc.ok && redisc.strongModel.isNotBlank()) {
                    activeModel = redisc.strongModel
                    resp = GeminiApiClient.generateContent(key, activeModel, systemPrompt, turns, if (action == "eli5") 0.5 else 0.35, 2000)
                }
            }
            return resp.fold(
                onSuccess = { out ->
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
                    DoubtTurnOutcome(source = "gemini")
                },
                onFailure = { err ->
                    DoubtTurnOutcome(source = "error", notice = friendlyError(err), error = true)
                },
            )
        }

        val p = prefs.preferences.first()
        val api = ApiClientFactory.getApi(p.aiBackendUrl)
            ?: return DoubtTurnOutcome(source = "error", notice = "Invalid backend proxy URL.", error = true)
        return runCatching {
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
        }.fold(
            onSuccess = { out ->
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
                DoubtTurnOutcome(source = out.provider.ifBlank { "backend" })
            },
            onFailure = { err ->
                DoubtTurnOutcome(source = "error", notice = friendlyError(err), error = true)
            },
        )
    }

    suspend fun generateExtraStudyAid(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        kind: String,
        forceRefresh: Boolean = false,
    ): AiContentResult<String> {
        val normKind = if (kind.equals("SUMMARY", ignoreCase = true)) "SUMMARY" else "EXAMPLES"
        val cacheKey = "${lesson.id}|${difficulty.label}|AID_$normKind"
        if (!forceRefresh) {
            cacheDao.get(cacheKey)?.let { cached ->
                if (cached.contentJson.isNotBlank()) return AiContentResult(cached.contentJson, fromCache = true)
            }
        }
        if (!networkMonitor.isOnline()) {
            return AiContentResult("", notice = "Internet required to generate extra ${normKind.lowercase()}.", isUnavailable = true, errorKind = GeminiErrorKind.NETWORK_ERROR)
        }
        val mode = resolveActiveMode()
        if (mode == AiConnectionMode.UNCONFIGURED) {
            return AiContentResult("", notice = "Configure Gemini API key in AI Configuration.", isUnavailable = true, errorKind = GeminiErrorKind.UNCONFIGURED)
        }

        val userPrompt = if (normKind == "SUMMARY") {
            "Create a concise Markdown revision summary of \"${lesson.title}\" (${course.title} / $chapterTitle) for a ${difficulty.label} student: core takeaway, 3-5 bullet rules, and 1 common trap to avoid."
        } else {
            "Provide 2 distinct worked examples of \"${lesson.title}\" (${course.title} / $chapterTitle) adapted for ${difficulty.label} learners. Explain WHY each step works."
        }

        return try {
            val (text, modelUsed) = when (mode) {
                AiConnectionMode.DIRECT_BYOK -> {
                    val key = credentials.loadGeminiApiKey() ?: throw GeminiApiException(GeminiErrorKind.UNCONFIGURED, 0, "Gemini key missing.")
                    val model = aiCourses.ensureDirectModel(preferStrong = false).getOrThrow()
                    val r = GeminiApiClient.generateContent(key, model, tutorSystemPrompt(course, chapterTitle, lesson, difficulty, LessonStage.LEARN), listOf(GeminiTurn("user", userPrompt)), 0.35, 1600).getOrThrow()
                    r.text to r.model
                }
                AiConnectionMode.SERVER_GATEWAY -> {
                    val api = ApiClientFactory.getApi(prefs.preferences.first().aiBackendUrl) ?: throw IllegalStateException("Invalid server URL.")
                    val r = api.tutorChat(
                        TutorChatRequest(
                            message = userPrompt,
                            mode = "learning_tutor",
                            action = if (normKind == "SUMMARY") "summary" else "example",
                            subjectTitle = course.title,
                            chapterTitle = chapterTitle,
                            lessonTitle = lesson.title,
                            lessonSummary = lesson.summary,
                            lessonKeyConcepts = lesson.keyConcepts,
                            difficulty = difficulty.label,
                        ),
                    )
                    r.reply to r.model
                }
                AiConnectionMode.UNCONFIGURED -> throw IllegalStateException("Unconfigured")
            }
            cacheDao.put(
                LessonAiCacheEntity(
                    cacheKey = cacheKey,
                    lessonId = lesson.id,
                    difficulty = difficulty.label,
                    kind = "AID_$normKind",
                    contentJson = text,
                    provider = if (mode == AiConnectionMode.DIRECT_BYOK) "gemini" else "backend",
                    model = modelUsed,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            AiContentResult(text)
        } catch (e: Exception) {
            AiContentResult("", notice = friendlyError(e), isUnavailable = true, errorKind = GeminiErrorKind.SERVER_ERROR)
        }
    }

    private fun tutorSystemPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        stage: LessonStage,
    ): String = """
        You are NEXORA, a calm, rigorous personal AI teacher.
        Current Stage: ${stage.stepNumber}/5 — ${stage.label.uppercase()}.
        Adapt depth strictly to ${difficulty.label} learners. Stay strictly focused on "${lesson.title}".
        Never fabricate sources or claim verification that did not happen.
        Course: ${course.title} (${course.categoryTitle}) → Chapter: $chapterTitle → Lesson: ${lesson.title}
        Summary: ${lesson.summary}
    """.trimIndent()

    private fun buildDoubtSystemPrompt(
        course: Course,
        chapterTitle: String,
        lesson: Lesson,
        difficulty: LearningDifficulty,
        practiceSummary: String,
        quizMistakes: List<String>,
    ): String = buildString {
        appendLine(tutorSystemPrompt(course, chapterTitle, lesson, difficulty, LessonStage.DOUBTS))
        appendLine("You are solving student doubts clearly and patiently in Markdown.")
        appendLine("If an image is attached, analyze the exact question or diagram shown and relate it to this lesson.")
        if (practiceSummary.isNotBlank()) appendLine("Practice performance: $practiceSummary")
        if (quizMistakes.isNotEmpty()) appendLine("Quiz mistakes to address:\n- ${quizMistakes.take(4).joinToString("\n- ")}")
    }

    private fun friendlyError(err: Throwable?): String = when (err) {
        is GeminiApiException -> err.message
        is AiCourseException -> err.message
        is HttpException -> when (err.code()) {
            401 -> "Authentication failed (HTTP 401)."
            403 -> "Permission denied (HTTP 403)."
            404 -> "Selected model or endpoint unavailable (HTTP 404)."
            429 -> "Rate limit or quota reached (HTTP 429)."
            503 -> "AI provider is not configured on the server."
            else -> "Server returned HTTP ${err.code()}."
        }
        is SocketTimeoutException -> "Request timed out. Check your internet connection."
        is IOException -> "Network unavailable."
        else -> err?.message?.take(180) ?: "AI unavailable."
    }
}
