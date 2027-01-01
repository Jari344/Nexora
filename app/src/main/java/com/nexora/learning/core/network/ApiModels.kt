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
    val version: String = "2.0.0",
    val provider: String = "unconfigured",
    val liveAiEnabled: Boolean = false,
    val streamingEnabled: Boolean = false,
    val authRequired: Boolean = false,
    val voiceEnabled: Boolean = false,
    val codeRunnerEnabled: Boolean = true,
    val modes: List<TeachingModeDto> = emptyList(),
)

@Serializable
data class GeminiDiscoverResponse(
    val ok: Boolean = false,
    val provider: String = "unconfigured",
    val errorKind: String? = null,
    val availableModels: List<DiscoveredGeminiModel> = emptyList(),
    val verifiedModels: List<String> = emptyList(),
    val fastModel: String = "",
    val strongModel: String = "",
    val message: String = "",
)

@Serializable
data class CourseDiscoverRequest(
    val query: String,
    val level: String = "Beginner",
    val goal: String = "",
)

@Serializable
data class CourseSuggestionDto(
    val topic: String = "",
    val title: String = "",
    val category: String = "Other",
    val difficulty: String = "Beginner",
    val estimatedHours: Int = 6,
    val shortDescription: String = "",
    val keyTopics: List<String> = emptyList(),
    val whyLearn: String = "",
)

@Serializable
data class CourseDiscoverResponse(
    val suggestions: List<CourseSuggestionDto> = emptyList(),
    val provider: String = "gemini",
    val model: String = "",
)

@Serializable
data class CourseGenerateRequest(
    val topic: String,
    val level: String = "Beginner",
    val goal: String = "Build strong practical mastery",
)

@Serializable
data class CourseFinalProjectDto(
    val title: String = "",
    val description: String = "",
    val deliverables: List<String> = emptyList(),
)

@Serializable
data class CourseBlueprintLessonDto(
    val title: String = "",
    val durationMin: Int = 15,
    val summary: String = "",
    val objectives: List<String> = emptyList(),
    val keyConcepts: List<String> = emptyList(),
)

@Serializable
data class CourseBlueprintChapterDto(
    val title: String = "",
    val summary: String = "",
    val lessons: List<CourseBlueprintLessonDto> = emptyList(),
)

@Serializable
data class CourseBlueprintDto(
    val title: String = "",
    val category: String = "Other",
    val shortDescription: String = "",
    val introduction: String = "",
    val difficulty: String = "Beginner",
    val estimatedHours: Int = 6,
    val estimatedDuration: String = "",
    val prerequisites: List<String> = emptyList(),
    val objectives: List<String> = emptyList(),
    val skills: List<String> = emptyList(),
    val roadmap: List<String> = emptyList(),
    val finalProject: CourseFinalProjectDto = CourseFinalProjectDto(),
    val chapters: List<CourseBlueprintChapterDto> = emptyList(),
)

@Serializable
data class CourseGenerateResponse(
    val course: CourseBlueprintDto,
    val provider: String = "gemini",
    val model: String = "",
)

@Serializable
data class FullLessonGenerateRequest(
    val courseTitle: String,
    val chapterTitle: String,
    val lessonTitle: String,
    val lessonSummary: String = "",
    val difficulty: String = "Beginner",
    val goal: String = "",
)

@Serializable
data class FullLessonContentDto(
    val sections: List<com.nexora.learning.core.engine.LearnSection> = emptyList(),
    val quickTip: String = "",
    val tryItCode: String = "",
    val summary: String = "",
    val practice: List<com.nexora.learning.core.engine.LessonPracticeItem> = emptyList(),
    val questions: List<com.nexora.learning.core.engine.LessonQuizItem> = emptyList(),
)

@Serializable
data class FullLessonGenerateResponse(
    val lessonContent: FullLessonContentDto,
    val provider: String = "gemini",
    val model: String = "",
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
    val strongModel: String = "",
    val errorKind: String? = null,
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
