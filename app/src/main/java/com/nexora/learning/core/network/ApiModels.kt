package com.nexora.learning.core.network

import kotlinx.serialization.Serializable

@Serializable
data class TeachingModeDto(
    val id: String,
    val label: String,
)

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val version: String = "1.0.0",
    val provider: String = "unconfigured",
    val liveAiEnabled: Boolean = false,
    val streamingEnabled: Boolean = false,
    val voiceEnabled: Boolean = false,
    val codeRunnerEnabled: Boolean = true,
    val modes: List<TeachingModeDto> = emptyList(),
)

@Serializable
data class LearningMemoryDto(
    val level: String = "Beginner",
    val goals: List<String> = emptyList(),
    val enrolledCourses: List<String> = emptyList(),
    val completedLessons: List<String> = emptyList(),
    val weakTopics: List<String> = emptyList(),
    val recentMistakes: List<String> = emptyList(),
    val quizAccuracy: Int? = null,
)

@Serializable
data class TutorHistoryTurn(
    val role: String,
    val content: String,
)

@Serializable
data class TutorChatRequest(
    val message: String,
    val mode: String = "interactive_teacher",
    val eli5: Boolean = false,
    val action: String = "ask",
    val subjectTitle: String? = null,
    val lessonTitle: String? = null,
    val lessonSummary: String? = null,
    val lessonKeyConcepts: List<String> = emptyList(),
    val learningMemory: LearningMemoryDto? = null,
    val providerHint: String = "auto",
    val bypassCache: Boolean = false,
    val history: List<TutorHistoryTurn> = emptyList(),
    val chapterTitle: String? = null,
    val difficulty: String? = null,
    val imageBase64: String? = null,
    val imageMimeType: String? = null,
)

@Serializable
data class GeminiTestResponse(
    val ok: Boolean = false,
    val provider: String = "unconfigured",
    val model: String = "",
    val message: String = "",
)

@Serializable
data class LessonExplainRequest(
    val courseTitle: String,
    val categoryTitle: String = "",
    val chapterTitle: String = "",
    val lessonTitle: String,
    val lessonSummary: String,
    val keyConcepts: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val difficulty: String = "Beginner",
    val referenceBody: String = "",
)

@Serializable
data class LessonExplainResponse(
    val sections: List<com.nexora.learning.core.engine.LearnSection> = emptyList(),
    val provider: String = "backend",
    val model: String = "",
)

@Serializable
data class LessonQuestionsRequest(
    val courseTitle: String,
    val chapterTitle: String = "",
    val lessonTitle: String,
    val lessonSummary: String,
    val keyConcepts: List<String> = emptyList(),
    val difficulty: String = "Beginner",
    val count: Int = 8,
)

@Serializable
data class LessonQuestionsResponse(
    val items: List<com.nexora.learning.core.engine.LessonQuizItem> = emptyList(),
    val provider: String = "backend",
    val model: String = "",
)

@Serializable
data class TutorChatResponse(
    val reply: String,
    val provider: String = "backend",
    val model: String = "",
    val mode: String = "interactive_teacher",
    val eli5: Boolean = false,
    val suggestedNext: List<String> = emptyList(),
    val cached: Boolean = false,
)

@Serializable
data class LessonGenerateRequest(
    val topic: String,
    val subjectTitle: String? = null,
    val difficulty: String = "Intermediate",
)

@Serializable
data class GeneratedLessonWrapper(
    val provider: String = "backend",
    val model: String = "",
    val lesson: com.nexora.learning.data.model.Lesson? = null,
)

@Serializable
data class PracticeGenerateRequest(
    val courseTitle: String,
    val completedLessons: List<String> = emptyList(),
    val weakTopics: List<String> = emptyList(),
    val count: Int = 3,
    val difficulty: String = "Intermediate",
)

@Serializable
data class GeneratedPracticeItemDto(
    val type: String = "MCQ",
    val difficulty: String = "Intermediate",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val acceptedAnswers: List<String> = emptyList(),
    val numericAnswer: Double? = null,
    val unit: String = "",
    val keywords: List<String> = emptyList(),
    val hints: List<String> = emptyList(),
    val solutionSteps: List<String> = emptyList(),
    val explanation: String = "",
)

@Serializable
data class PracticeGenerateResponse(
    val items: List<GeneratedPracticeItemDto> = emptyList(),
    val provider: String = "backend",
    val model: String = "",
)

@Serializable
data class EvaluateAnswerRequest(
    val prompt: String,
    val expectedAnswer: String = "",
    val userAnswer: String,
    val subjectTitle: String = "",
)

@Serializable
data class EvaluateAnswerDetail(
    val correct: Boolean = false,
    val scorePercent: Int = 0,
    val feedback: String = "",
    val misconception: String = "",
    val improvementTip: String = "",
)

@Serializable
data class EvaluateAnswerResponse(
    val evaluation: EvaluateAnswerDetail,
    val provider: String = "backend",
)

@Serializable
data class CodeTestCaseDto(
    val label: String,
    val args: List<String>,
    val expected: String,
)

@Serializable
data class CodeRunRequest(
    val language: String,
    val code: String,
    val functionName: String,
    val testCases: List<CodeTestCaseDto> = emptyList(),
)

@Serializable
data class CodeCaseResultDto(
    val label: String,
    val passed: Boolean,
    val actual: String,
    val expected: String,
    val error: String? = null,
)

@Serializable
data class CodeRunResponse(
    val ok: Boolean,
    val unsupported: Boolean = false,
    val stdout: String = "",
    val error: String? = null,
    val results: List<CodeCaseResultDto> = emptyList(),
    val runtimeMs: Long = 0L,
)

@Serializable
data class DocumentAnalyzeRequest(
    val title: String,
    val text: String,
    val question: String,
    val providerHint: String = "auto",
)

@Serializable
data class DocumentAnalyzeResponse(
    val analysis: String,
    val provider: String = "backend",
    val followUps: List<String> = emptyList(),
)

@Serializable
data class LessonJourneySyncDto(
    val lessonId: String,
    val courseId: String,
    val completed: Boolean = false,
    val currentStage: String = "LEARN",
    val learnCompleted: Boolean = false,
    val practiceCompleted: Boolean = false,
    val practiceAnswered: Int = 0,
    val practiceCorrect: Int = 0,
    val practiceBestScore: Int = 0,
    val questionsCompleted: Boolean = false,
    val questionsCorrect: Int = 0,
    val questionsTotal: Int = 0,
    val questionsBestScore: Int = 0,
    val doubtsCompleted: Boolean = false,
    val doubtsCount: Int = 0,
    val xpAwarded: Int = 0,
    val difficultyLevel: String = "Beginner",
    val updatedAtMs: Long = 0L,
)

@Serializable
data class SyncSnapshotDto(
    val completedLessons: Int = 0,
    val practiceAttempts: Int = 0,
    val notesCount: Int = 0,
    val xp: Int = 0,
    val level: Int = 1,
    val updatedAtMs: Long = 0L,
    val lessonJourneys: List<LessonJourneySyncDto> = emptyList(),
)

@Serializable
data class SyncPushRequest(
    val installationId: String,
    val snapshot: SyncSnapshotDto,
)

@Serializable
data class SyncPushResponse(
    val ok: Boolean = true,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class SyncPullResponse(
    val snapshot: SyncSnapshotDto? = null,
)
