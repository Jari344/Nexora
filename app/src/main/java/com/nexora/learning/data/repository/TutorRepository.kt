package com.nexora.learning.data.repository

import com.nexora.learning.core.database.ChatMessageEntity
import com.nexora.learning.core.database.LearningThreadEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.engine.CodeCaseResult
import com.nexora.learning.core.engine.CodeExecutionResult
import com.nexora.learning.core.engine.LearningMemoryBuilder
import com.nexora.learning.core.engine.OfflineTutorEngine
import com.nexora.learning.core.engine.SafeCodeEvaluator
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.CodeRunRequest
import com.nexora.learning.core.network.CodeTestCaseDto
import com.nexora.learning.core.network.DocumentAnalyzeRequest
import com.nexora.learning.core.network.EvaluateAnswerDetail
import com.nexora.learning.core.network.EvaluateAnswerRequest
import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.network.GeminiApiException
import com.nexora.learning.core.network.GeminiErrorKind
import com.nexora.learning.core.network.GeminiTurn
import com.nexora.learning.core.network.GeneratedPracticeItemDto
import com.nexora.learning.core.network.HealthResponse
import com.nexora.learning.core.network.LearningMemoryDto
import com.nexora.learning.core.network.LessonGenerateRequest
import com.nexora.learning.core.network.NetworkMonitor
import com.nexora.learning.core.network.PracticeGenerateRequest
import com.nexora.learning.core.network.StreamEvent
import com.nexora.learning.core.network.StreamingTutorClient
import com.nexora.learning.core.network.TutorChatRequest
import com.nexora.learning.core.network.TutorHistoryTurn
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.model.CodeTestCase
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.PracticeItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID

sealed class ConnectionStatus {
    data object Unconfigured : ConnectionStatus()
    data class Connected(val health: HealthResponse) : ConnectionStatus()
    data class Error(val message: String) : ConnectionStatus()
}

data class TutorStreamOutcome(
    val notice: String? = null,
    val followUps: List<String> = emptyList(),
    val provider: String = "offline",
    val cancelled: Boolean = false,
)

class TutorRepository(
    private val db: NexoraDatabase,
    private val prefs: PreferencesManager,
    private val curriculum: CurriculumRepository,
    private val credentials: SecureCredentialStore? = null,
    private val networkMonitor: NetworkMonitor? = null,
    private val aiCourses: AiCourseService? = null,
) {
    private val dao = db.tutorDao()
    private val offlineDao = db.offlineContentDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeThread(threadId: String): Flow<List<ChatMessageEntity>> = dao.observeThread(threadId)
    fun observeThreads(): Flow<List<LearningThreadEntity>> = dao.observeThreads()
    fun observeUserPromptCount(): Flow<Int> = dao.observeUserMessageCount()

    suspend fun clearThread(threadId: String) {
        dao.clearThread(threadId)
        dao.deleteThread(threadId)
    }

    suspend fun clearAllConversations() {
        dao.clearAllMessages()
        dao.clearAllThreads()
    }

    fun cancelGeneration() {
        StreamingTutorClient.cancelActive()
        GeminiApiClient.cancelActiveStream()
    }

    suspend fun resolveLiveAiMode(): AiConnectionMode {
        val p = prefs.preferences.first()
        val hasKey = credentials?.hasGeminiApiKey() == true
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

    suspend fun buildCurrentLearningMemory(): LearningMemoryDto? {
        val currentPrefs = prefs.preferences.first()
        if (!currentPrefs.learningMemoryEnabled) return null
        return LearningMemoryBuilder.build(
            profile = db.userProfileDao().getProfile(),
            enrollments = db.learningDao().observeEnrollments().first(),
            lessonProgress = db.learningDao().observeAllLessonProgress().first(),
            practiceAttempts = db.practiceDao().observeAttempts().first(),
            courseTitles = curriculum.courseTitlesMap(),
            lessonTitles = curriculum.lessonTitlesMap(),
        )
    }

    suspend fun checkBackend(urlOverride: String? = null): ConnectionStatus {
        val rawUrl = (urlOverride ?: prefs.preferences.first().aiBackendUrl).trim()
        if (rawUrl.isEmpty()) return ConnectionStatus.Unconfigured
        val api = ApiClientFactory.getApi(rawUrl)
            ?: return ConnectionStatus.Error("Invalid URL. Use https:// for remote hosts (http:// allowed only for localhost, 127.0.0.1, or 10.0.2.2).")
        return try {
            ConnectionStatus.Connected(api.health())
        } catch (e: SocketTimeoutException) {
            ConnectionStatus.Error("Connection timed out.")
        } catch (e: HttpException) {
            ConnectionStatus.Error("Server returned HTTP ${e.code()}.")
        } catch (e: IOException) {
            ConnectionStatus.Error("Unable to reach server (${e.message ?: "network error"}).")
        } catch (e: Exception) {
            ConnectionStatus.Error(e.message ?: "Unexpected connection error.")
        }
    }

    /**
     * Streams AI teacher tokens live over SSE when a backend is configured.
     * Supports instant cancellation via cancelGeneration() and regeneration bypassing cache.
     * Never impersonates a live AI when unconfigured — clearly labels Local Lesson Coach.
     */
    suspend fun streamMessage(
        threadId: String,
        threadTitle: String,
        userText: String,
        action: String,
        mode: String,
        eli5: Boolean,
        course: Course?,
        lesson: Lesson?,
        recentHistory: List<ChatMessageEntity>,
        bypassCache: Boolean = false,
        saveUserMessage: Boolean = true,
        onPartialText: (String) -> Unit,
    ): TutorStreamOutcome {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return TutorStreamOutcome(notice = "Enter a question first.")
        val now = System.currentTimeMillis()
        dao.upsertThread(LearningThreadEntity(threadId, threadTitle.take(60), lesson?.id, mode, now))

        if (saveUserMessage) {
            dao.insertMessage(
                ChatMessageEntity(
                    threadId = threadId,
                    lessonId = lesson?.id,
                    role = "user",
                    mode = mode,
                    eli5 = eli5,
                    source = "user",
                    content = trimmed,
                    createdAtMs = now,
                ),
            )
        }

        val currentPrefs = prefs.preferences.first()
        val memory = if (currentPrefs.learningMemoryEnabled) buildCurrentLearningMemory() else null
        val liveMode = resolveLiveAiMode()

        if (networkMonitor != null && !networkMonitor.isOnline()) {
            return TutorStreamOutcome(
                notice = "No internet connection. Connect to Wi-Fi or mobile data to chat with Gemini AI.",
                provider = "error",
            )
        }

        // Direct Google Gemini BYOK SSE streaming (header-only auth, encrypted key on device)
        if (liveMode == AiConnectionMode.DIRECT_BYOK) {
            val apiKey = credentials?.loadGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                val activeModel = aiCourses?.ensureDirectModel(preferStrong = true)?.getOrNull()
                    ?: currentPrefs.geminiStrongModel.ifBlank { currentPrefs.geminiModel }
                if (activeModel.isBlank()) {
                    return TutorStreamOutcome(
                        notice = "No verified Gemini model configured yet. Open AI Configuration and tap Discover & Verify Models.",
                        provider = "error",
                    )
                }
                val chapterTitle = lesson?.let { curriculum.lessonRef(it.id)?.chapterTitle }
                val progressRow = lesson?.let { db.learningDao().getLessonProgress(it.id) }
                val sysPrompt = buildDirectTutorSystemPrompt(
                    mode = mode,
                    eli5 = eli5,
                    action = action,
                    course = course,
                    chapterTitle = chapterTitle,
                    lesson = lesson,
                    stageName = progressRow?.currentStage,
                    difficulty = progressRow?.difficultyLevel ?: currentPrefs.preferredDifficulty,
                    memory = memory,
                )
                val turns = buildList {
                    recentHistory.takeLast(6).forEach {
                        add(GeminiTurn(role = if (it.role == "assistant") "model" else "user", text = it.content.take(1200)))
                    }
                    add(GeminiTurn(role = "user", text = trimmed))
                }
                val sb = StringBuilder()
                val res = GeminiApiClient.streamGenerateContent(
                    apiKey = apiKey,
                    model = activeModel,
                    systemInstruction = sysPrompt,
                    turns = turns,
                    temperature = if (eli5 || action == "eli5") 0.55 else 0.35,
                    maxOutputTokens = 2400,
                    onDelta = { delta ->
                        sb.append(delta)
                        onPartialText(stripFollowUpsTrailer(sb.toString()))
                    },
                )
                if (res.isSuccess) {
                    val rawText = res.getOrThrow().text.ifBlank { sb.toString() }
                    val (clean, fups) = extractFollowUpsTrailer(rawText)
                    if (clean.isNotBlank()) {
                        dao.insertMessage(
                            ChatMessageEntity(
                                threadId = threadId,
                                lessonId = lesson?.id,
                                role = "assistant",
                                mode = mode,
                                eli5 = eli5,
                                source = "gemini",
                                content = clean,
                                createdAtMs = System.currentTimeMillis(),
                            ),
                        )
                        return TutorStreamOutcome(followUps = fups, provider = "gemini")
                    }
                }
                val err = res.exceptionOrNull()
                if (err == null && sb.isNotBlank()) {
                    val partial = stripFollowUpsTrailer(sb.toString()) + "\n\n_(Generation stopped)_"
                    dao.insertMessage(
                        ChatMessageEntity(
                            threadId = threadId,
                            lessonId = lesson?.id,
                            role = "assistant",
                            mode = mode,
                            eli5 = eli5,
                            source = "gemini",
                            content = partial,
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    return TutorStreamOutcome(cancelled = true, provider = "gemini")
                }
                return TutorStreamOutcome(
                    notice = err?.message ?: "Gemini request failed. Verify your key & model in AI Configuration.",
                    provider = "error",
                )
            }
        }

        if (liveMode == AiConnectionMode.SERVER_GATEWAY && currentPrefs.aiBackendUrl.isNotBlank()) {
            val chapterTitle = lesson?.let { curriculum.lessonRef(it.id)?.chapterTitle }
            val progressRow = lesson?.let { db.learningDao().getLessonProgress(it.id) }
            val req = TutorChatRequest(
                message = trimmed,
                mode = mode,
                eli5 = eli5,
                action = action,
                subjectTitle = course?.title,
                chapterTitle = chapterTitle,
                lessonTitle = lesson?.title,
                lessonSummary = lesson?.summary,
                lessonKeyConcepts = lesson?.keyConcepts ?: emptyList(),
                difficulty = progressRow?.difficultyLevel ?: currentPrefs.preferredDifficulty,
                learningMemory = memory,
                providerHint = currentPrefs.aiProviderHint,
                bypassCache = bypassCache,
                history = recentHistory.takeLast(6).map {
                    TutorHistoryTurn(role = it.role, content = it.content.take(1200))
                },
            )
            val sb = StringBuilder()
            var finalFollowUps: List<String> = emptyList()
            var finalProvider = "backend"
            var failedMsg: String? = null
            var gotDone = false

            StreamingTutorClient.stream(currentPrefs.aiBackendUrl, req) { ev ->
                when (ev) {
                    is StreamEvent.Delta -> {
                        sb.append(ev.text)
                        onPartialText(stripFollowUpsTrailer(sb.toString()))
                    }
                    is StreamEvent.Done -> {
                        gotDone = true
                        val clean = ev.response.reply.ifBlank { stripFollowUpsTrailer(sb.toString()) }
                        sb.clear(); sb.append(clean)
                        finalFollowUps = ev.response.suggestedNext
                        finalProvider = ev.response.provider
                        onPartialText(clean)
                    }
                    is StreamEvent.Failure -> {
                        failedMsg = if (ev.statusCode == 503 || ev.code == "AI_UNCONFIGURED") {
                            "Backend is running without AI_API_KEY configured. Using Local Lesson Coach until you export AI_API_KEY on the server."
                        } else if (ev.statusCode == 429) {
                            "Rate limit reached (HTTP 429). Please pause before retrying — showing Local Lesson Coach."
                        } else {
                            "Live AI unavailable (${ev.message}). Showing Local Lesson Coach."
                        }
                    }
                }
            }

            if (gotDone && sb.isNotBlank()) {
                dao.insertMessage(
                    ChatMessageEntity(
                        threadId = threadId,
                        lessonId = lesson?.id,
                        role = "assistant",
                        mode = mode,
                        eli5 = eli5,
                        source = finalProvider,
                        content = sb.toString(),
                        createdAtMs = System.currentTimeMillis(),
                    ),
                )
                return TutorStreamOutcome(followUps = finalFollowUps, provider = finalProvider)
            }

            if (failedMsg == null && sb.isNotBlank()) {
                // Cancelled mid-stream by user: preserve partial text honestly
                val partial = stripFollowUpsTrailer(sb.toString()) + "\n\n_(Generation stopped)_"
                dao.insertMessage(
                    ChatMessageEntity(
                        threadId = threadId,
                        lessonId = lesson?.id,
                        role = "assistant",
                        mode = mode,
                        eli5 = eli5,
                        source = "backend",
                        content = partial,
                        createdAtMs = System.currentTimeMillis(),
                    ),
                )
                return TutorStreamOutcome(cancelled = true, provider = "backend")
            }

            return TutorStreamOutcome(notice = failedMsg ?: "AI backend unavailable.", provider = "error")
        }

        // Honest unconfigured state — never return fake static coach text pretending to be AI
        return TutorStreamOutcome(
            notice = "No Gemini API key or backend proxy configured. Open Profile → AI Configuration to connect.",
            provider = "error",
        )
    }

    suspend fun removeLastAssistantIfPresent(threadId: String, lastMessage: ChatMessageEntity?) {
        if (lastMessage != null && lastMessage.role == "assistant") {
            dao.deleteMessage(lastMessage.id)
        }
    }

    suspend fun generateAiPractice(courseTitle: String, difficulty: String, count: Int = 3): Result<List<PracticeItem>> {
        val currentPrefs = prefs.preferences.first()
        val liveMode = resolveLiveAiMode()
        if (liveMode == AiConnectionMode.DIRECT_BYOK) {
            val apiKey = credentials?.loadGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                return runCatching {
                    val memory = buildCurrentLearningMemory()
                    val prompt = """
                        Generate $count practice questions for "$courseTitle" at $difficulty difficulty.
                        Completed: ${memory?.completedLessons?.take(8)?.joinToString(", ").orEmpty().ifBlank { "General" }}
                        Weak topics: ${memory?.weakTopics?.take(5)?.joinToString(", ").orEmpty().ifBlank { "None yet" }}
                        Return STRICT JSON ARRAY ONLY with keys:
                        type (MCQ|TRUE_FALSE|FILL_BLANK|SHORT_ANSWER), difficulty, prompt, options, correctIndex, acceptedAnswers, keywords, hints, solutionSteps, explanation.
                    """.trimIndent()
                    val model = aiCourses?.ensureDirectModel(preferStrong = false)?.getOrNull() ?: currentPrefs.geminiModel
                    val resp = GeminiApiClient.generateContent(
                        apiKey = apiKey,
                        model = model,
                        systemInstruction = "You are NEXORA's assessment author. Output strict JSON array only.",
                        turns = listOf(GeminiTurn("user", prompt)),
                        temperature = 0.4,
                        maxOutputTokens = 2400,
                        expectJson = true,
                    ).getOrThrow()
                    val items = json.decodeFromString<List<GeneratedPracticeItemDto>>(GeminiApiClient.stripJsonFences(resp.text))
                    items.mapIndexed { idx, dto ->
                        PracticeItem(
                            id = "ai_${System.currentTimeMillis()}_$idx",
                            subjectId = courseTitle.lowercase().replace(" ", "-"),
                            subjectTitle = courseTitle,
                            type = dto.type,
                            difficulty = dto.difficulty,
                            prompt = dto.prompt,
                            options = dto.options,
                            correctIndex = dto.correctIndex,
                            acceptedAnswers = dto.acceptedAnswers,
                            numericAnswer = dto.numericAnswer,
                            unit = dto.unit,
                            keywords = dto.keywords,
                            hints = dto.hints,
                            solutionSteps = dto.solutionSteps,
                            explanation = dto.explanation,
                        )
                    }
                }
            }
        }
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl)
            ?: return Result.failure(IllegalStateException("Configure your Google Gemini API key or server gateway in Settings → Google Gemini API."))
        return runCatching {
            val memory = buildCurrentLearningMemory()
            val resp = api.generatePractice(
                PracticeGenerateRequest(
                    courseTitle = courseTitle,
                    completedLessons = memory?.completedLessons.orEmpty(),
                    weakTopics = memory?.weakTopics.orEmpty(),
                    count = count,
                    difficulty = difficulty,
                ),
            )
            resp.items.mapIndexed { idx, dto: GeneratedPracticeItemDto ->
                PracticeItem(
                    id = "ai_${System.currentTimeMillis()}_$idx",
                    subjectId = courseTitle.lowercase().replace(" ", "-"),
                    subjectTitle = courseTitle,
                    type = dto.type,
                    difficulty = dto.difficulty,
                    prompt = dto.prompt,
                    options = dto.options,
                    correctIndex = dto.correctIndex,
                    acceptedAnswers = dto.acceptedAnswers,
                    numericAnswer = dto.numericAnswer,
                    unit = dto.unit,
                    keywords = dto.keywords,
                    hints = dto.hints,
                    solutionSteps = dto.solutionSteps,
                    explanation = dto.explanation,
                )
            }
        }
    }

    suspend fun evaluateOpenAnswer(prompt: String, expected: String, userAnswer: String, subjectTitle: String): EvaluateAnswerDetail? {
        val currentPrefs = prefs.preferences.first()
        val liveMode = resolveLiveAiMode()
        if (liveMode == AiConnectionMode.DIRECT_BYOK) {
            val apiKey = credentials?.loadGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                return runCatching {
                    val evalPrompt = """
                        Evaluate the student's answer for $subjectTitle.
                        Question: $prompt
                        Reference: $expected
                        Student answer: $userAnswer
                        Return STRICT JSON ONLY: {"correct": boolean, "scorePercent": 0-100, "feedback": "...", "misconception": "...", "improvementTip": "..."}
                    """.trimIndent()
                    val model = aiCourses?.ensureDirectModel(preferStrong = false)?.getOrNull() ?: currentPrefs.geminiModel
                    val resp = GeminiApiClient.generateContent(
                        apiKey = apiKey,
                        model = model,
                        systemInstruction = "You are a fair, constructive academic grader. Output strict JSON only.",
                        turns = listOf(GeminiTurn("user", evalPrompt)),
                        temperature = 0.15,
                        maxOutputTokens = 650,
                        expectJson = true,
                    ).getOrThrow()
                    json.decodeFromString<EvaluateAnswerDetail>(GeminiApiClient.stripJsonFences(resp.text))
                }.getOrNull()
            }
        }
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl) ?: return null
        return runCatching {
            api.evaluateAnswer(EvaluateAnswerRequest(prompt, expected, userAnswer, subjectTitle)).evaluation
        }.getOrNull()
    }

    suspend fun generateAndSaveLesson(topic: String, subjectTitle: String, difficulty: String): Result<Lesson> {
        val currentPrefs = prefs.preferences.first()
        val liveMode = resolveLiveAiMode()
        if (liveMode == AiConnectionMode.DIRECT_BYOK) {
            val apiKey = credentials?.loadGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                return runCatching {
                    val prompt = """
                        Generate a clear structured lesson on "$topic" inside $subjectTitle for $difficulty learners.
                        Return STRICT JSON ONLY matching keys:
                        id, title, durationMin, summary, introduction, whyItMatters, prerequisites, explanation, eli5, exampleTitle, exampleBody, exampleWalkthrough, keyConcepts, realWorldApps, misconceptions, revisionNotes, knowledgeChecks.
                    """.trimIndent()
                    val model = aiCourses?.ensureDirectModel(preferStrong = false)?.getOrNull() ?: currentPrefs.geminiModel
                    val resp = GeminiApiClient.generateContent(
                        apiKey = apiKey,
                        model = model,
                        systemInstruction = "You are NEXORA's curriculum designer. Output strict valid JSON only.",
                        turns = listOf(GeminiTurn("user", prompt)),
                        temperature = 0.3,
                        maxOutputTokens = 3200,
                        expectJson = true,
                    ).getOrThrow()
                    val lesson = json.decodeFromString<Lesson>(GeminiApiClient.stripJsonFences(resp.text))
                        .copy(id = "gen_${UUID.randomUUID().toString().take(8)}")
                    offlineDao.saveGeneratedLesson(
                        com.nexora.learning.core.database.GeneratedLessonEntity(
                            id = lesson.id,
                            subjectTitle = subjectTitle,
                            title = lesson.title,
                            jsonBody = json.encodeToString(lesson),
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                    lesson
                }
            }
        }
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl)
            ?: return Result.failure(IllegalStateException("Configure your Google Gemini API key or server gateway in Settings → Google Gemini API."))
        return runCatching {
            val resp = api.generateLesson(LessonGenerateRequest(topic, subjectTitle, difficulty))
            val lesson = resp.lesson?.copy(id = "gen_${UUID.randomUUID().toString().take(8)}")
                ?: throw IllegalStateException("Backend returned an invalid lesson payload.")
            offlineDao.saveGeneratedLesson(
                com.nexora.learning.core.database.GeneratedLessonEntity(
                    id = lesson.id,
                    subjectTitle = subjectTitle,
                    title = lesson.title,
                    jsonBody = json.encodeToString(lesson),
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            lesson
        }
    }

    suspend fun analyzeDocument(title: String, extractedText: String, question: String): String {
        val currentPrefs = prefs.preferences.first()
        val liveMode = resolveLiveAiMode()
        if (liveMode == AiConnectionMode.DIRECT_BYOK) {
            val apiKey = credentials?.loadGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                val model = aiCourses?.ensureDirectModel(preferStrong = false)?.getOrNull() ?: currentPrefs.geminiModel
                return GeminiApiClient.generateContent(
                    apiKey = apiKey,
                    model = model,
                    systemInstruction = "Answer strictly grounded in the provided document excerpt. Explicitly label points as **[From Document]** (quoting facts from the source) or **[AI Explanation]** (additional clarity). Never invent unread text.",
                    turns = listOf(
                        GeminiTurn(
                            role = "user",
                            text = "Document: \"$title\"\n--- EXCERPT ---\n${extractedText.take(8000)}\n--- END ---\n\nQuestion: $question",
                        ),
                    ),
                    temperature = 0.25,
                    maxOutputTokens = 1600,
                ).fold(
                    onSuccess = { it.text },
                    onFailure = { err ->
                        "**[Gemini Error]** ${err.message ?: "Unable to reach Gemini."}\n\n**[From Document]** First excerpt:\n${extractedText.take(400)}"
                    },
                )
            }
        }
        val api = if (currentPrefs.aiBackendUrl.isNotBlank()) ApiClientFactory.getApi(currentPrefs.aiBackendUrl) else null
        if (api != null) {
            return runCatching {
                api.analyzeDocument(DocumentAnalyzeRequest(title, extractedText, question)).analysis
            }.getOrElse { err ->
                "**[Backend Error]** ${err.message ?: "Unable to reach AI backend."}\n\n**[From Document]** First excerpt:\n${extractedText.take(400)}"
            }
        }
        return "**[From Document]** Local keyword match (no AI configured):\n" +
            extractedText.split(Regex("(?<=[.!?])\\s+")).filter { s ->
                question.lowercase().split(" ").any { w -> w.length > 3 && s.lowercase().contains(w) }
            }.take(3).joinToString("\n• ", prefix = "• ").ifBlank { extractedText.take(350) } +
            "\n\n**[AI Explanation]** Configure your Google Gemini API key or server gateway in Settings → Google Gemini API for full source-grounded summaries and Q&A."
    }

    suspend fun executeCode(
        language: String,
        code: String,
        functionName: String,
        testCases: List<CodeTestCase>,
    ): Pair<CodeExecutionResult, String> {
        val url = prefs.preferences.first().aiBackendUrl
        val api = if (url.isNotBlank()) ApiClientFactory.getApi(url) else null
        if (api != null) {
            val remote = runCatching {
                api.runCode(
                    CodeRunRequest(
                        language = language,
                        code = code,
                        functionName = functionName,
                        testCases = testCases.map { CodeTestCaseDto(it.label, it.args, it.expected) },
                    ),
                )
            }
            if (remote.isSuccess) {
                val r = remote.getOrThrow()
                return CodeExecutionResult(
                    ok = r.ok,
                    stdout = r.stdout,
                    error = r.error,
                    results = r.results.map { CodeCaseResult(it.label, it.passed, it.actual, it.expected, it.error) },
                    runtimeMs = r.runtimeMs,
                ) to "Backend Sandbox"
            }
        }
        return if (language.lowercase() == "python") {
            SafeCodeEvaluator.runPythonTests(code, functionName, testCases) to "Offline Python Sandbox"
        } else {
            CodeExecutionResult(
                ok = false,
                error = "Configure the NEXORA backend in Profile → Settings to run $language challenges remotely.",
            ) to "Backend Required"
        }
    }

    private fun stripFollowUpsTrailer(text: String): String =
        text.replace(Regex("FOLLOWUPS:\\s*\\[.*$", setOf(RegexOption.DOT_MATCHES_ALL)), "").trimEnd()

    private fun extractFollowUpsTrailer(text: String): Pair<String, List<String>> {
        val match = Regex("FOLLOWUPS:\\s*(\\[[\\s\\S]*?\\])\\s*$").find(text.trim())
            ?: return text.trim() to emptyList()
        val clean = text.trim().substring(0, match.range.first).trim()
        val list = runCatching {
            json.decodeFromString<List<String>>(match.groupValues[1]).map { it.trim() }.filter { it.isNotEmpty() }.take(3)
        }.getOrDefault(emptyList())
        return clean to list
    }

    private fun buildDirectTutorSystemPrompt(
        mode: String,
        eli5: Boolean,
        action: String,
        course: Course?,
        chapterTitle: String?,
        lesson: Lesson?,
        stageName: String?,
        difficulty: String,
        memory: LearningMemoryDto?,
    ): String = buildString {
        appendLine("You are NEXORA, a calm, rigorous personal AI tutor inside the NEXORA Android app.")
        appendLine("Mode: ${modeLabel(mode)}. Task action: $action. Difficulty: $difficulty.")
        if (eli5 || action == "eli5") {
            appendLine("Explain in very simple language with one clear analogy and zero unexplained jargon.")
        } else {
            appendLine("Explain step by step from first principles using clear Markdown (headings, bullets, fenced code, \$math\$).")
        }
        appendLine("Never pretend to have executed code or read files you were not given.")
        if (course != null || chapterTitle != null || lesson != null) {
            appendLine("Current Context: ${listOfNotNull(course?.categoryTitle, course?.title, chapterTitle, lesson?.title).joinToString(" → ")}")
        }
        if (!stageName.isNullOrBlank()) {
            appendLine("Current Sequential Learning Stage: $stageName. Do not skip prerequisites or spoil future quiz answers prematurely.")
        }
        if (lesson != null) {
            appendLine("Lesson summary: ${lesson.summary}")
            if (lesson.keyConcepts.isNotEmpty()) appendLine("Key concepts: ${lesson.keyConcepts.take(8).joinToString(", ")}")
        }
        if (memory != null) {
            appendLine("Learner Progress: level=${memory.level}, completed=${memory.completedLessons.size} lesson(s), weakTopics=${memory.weakTopics.joinToString(", ").ifBlank { "none" }}")
        }
        appendLine("End with one line: FOLLOWUPS: [\"short follow-up 1\", \"short follow-up 2\"]")
    }

    companion object {
        val TEACHING_MODES = listOf(
            "general" to "General AI",
            "learning_tutor" to "Learning Tutor",
            "programming" to "Programming",
            "mathematics" to "Mathematics",
            "research" to "Research",
            "document" to "Document AI",
            "writing" to "Writing",
            "science" to "Science",
            "career" to "Career",
            "beginner_teacher" to "Beginner Teacher",
            "interactive_teacher" to "Interactive Teacher",
            "university_professor" to "University Professor",
        )

        fun modeLabel(id: String): String =
            TEACHING_MODES.firstOrNull { it.first == id }?.second ?: id.replace("_", " ").replaceFirstChar { it.uppercase() }
    }
}
