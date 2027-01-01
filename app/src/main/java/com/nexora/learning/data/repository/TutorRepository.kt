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
import com.nexora.learning.core.network.EvaluateAnswerDetail
import com.nexora.learning.core.network.EvaluateAnswerRequest
import com.nexora.learning.core.network.GeneratedPracticeItemDto
import com.nexora.learning.core.network.HealthResponse
import com.nexora.learning.core.network.LearningMemoryDto
import com.nexora.learning.core.network.LessonGenerateRequest
import com.nexora.learning.core.network.PracticeGenerateRequest
import com.nexora.learning.core.network.StreamEvent
import com.nexora.learning.core.network.StreamingTutorClient
import com.nexora.learning.core.network.TutorChatRequest
import com.nexora.learning.core.network.TutorHistoryTurn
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

        if (currentPrefs.aiBackendUrl.isNotBlank()) {
            val req = TutorChatRequest(
                message = trimmed,
                mode = mode,
                eli5 = eli5,
                action = action,
                subjectTitle = course?.title,
                lessonTitle = lesson?.title,
                lessonSummary = lesson?.summary,
                lessonKeyConcepts = lesson?.keyConcepts ?: emptyList(),
                learningMemory = memory,
                providerHint = currentPrefs.aiProviderHint,
                bypassCache = bypassCache,
                history = recentHistory.takeLast(8).map {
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

            val fallback = OfflineTutorEngine.respond(trimmed, action, modeLabel(mode), eli5, course, lesson)
            dao.insertMessage(
                ChatMessageEntity(
                    threadId = threadId,
                    lessonId = lesson?.id,
                    role = "assistant",
                    mode = mode,
                    eli5 = eli5,
                    source = "offline",
                    content = fallback,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            return TutorStreamOutcome(notice = failedMsg, provider = "offline")
        }

        // No backend URL configured: honest Local Lesson Coach grounded in real 14-part curriculum
        val offline = OfflineTutorEngine.respond(trimmed, action, modeLabel(mode), eli5, course, lesson)
        dao.insertMessage(
            ChatMessageEntity(
                threadId = threadId,
                lessonId = lesson?.id,
                role = "assistant",
                mode = mode,
                eli5 = eli5,
                source = "offline",
                content = offline,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
        return TutorStreamOutcome(
            notice = "Live AI backend is not configured. Add your server URL in Settings to enable streaming AI answers.",
            provider = "offline",
            followUps = if (lesson != null) {
                listOf("Explain ${lesson.keyConcepts.firstOrNull() ?: lesson.title} simply", "Give me a hint", "Create a revision summary")
            } else emptyList(),
        )
    }

    suspend fun removeLastAssistantIfPresent(threadId: String, lastMessage: ChatMessageEntity?) {
        if (lastMessage != null && lastMessage.role == "assistant") {
            dao.deleteMessage(lastMessage.id)
        }
    }

    suspend fun generateAiPractice(courseTitle: String, difficulty: String, count: Int = 3): Result<List<PracticeItem>> {
        val currentPrefs = prefs.preferences.first()
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl)
            ?: return Result.failure(IllegalStateException("Configure your AI backend URL in Settings to generate custom practice sets."))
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
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl) ?: return null
        return runCatching {
            api.evaluateAnswer(EvaluateAnswerRequest(prompt, expected, userAnswer, subjectTitle)).evaluation
        }.getOrNull()
    }

    suspend fun generateAndSaveLesson(topic: String, subjectTitle: String, difficulty: String): Result<Lesson> {
        val currentPrefs = prefs.preferences.first()
        val api = ApiClientFactory.getApi(currentPrefs.aiBackendUrl)
            ?: return Result.failure(IllegalStateException("Configure your AI backend URL in Settings to generate custom lessons."))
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
