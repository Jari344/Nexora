package com.nexora.learning.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Learner",
    val bio: String = "",
    val level: String = "Beginner",
    val avatarHex: String = "#FF7900",
    val interestsCsv: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "course_enrollments",
    indices = [Index(value = ["lastOpenedMs"])],
)
data class CourseEnrollmentEntity(
    @PrimaryKey val courseId: String,
    val enrolledAtMs: Long,
    val lastLessonId: String? = null,
    val lastOpenedMs: Long = enrolledAtMs,
)

@Entity(
    tableName = "lesson_progress",
    indices = [Index(value = ["courseId"])],
)
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val courseId: String,
    val completed: Boolean = false,
    val completedAtMs: Long? = null,
    val bestCheckScore: Int = 0,
    val timeSpentSec: Long = 0L,
    // Sequential 5-stage learning journey fields (added in DB v4, non-destructive)
    val currentStage: String = "LEARN", // LEARN, PRACTICE, QUESTIONS, DOUBTS, COMPLETED
    val learnCompleted: Boolean = false,
    val learnCompletedAtMs: Long? = null,
    val learnSectionIndex: Int = 0,
    val difficultyLevel: String = "Beginner",
    val practiceCompleted: Boolean = false,
    val practiceCompletedAtMs: Long? = null,
    val practiceAnswered: Int = 0,
    val practiceCorrect: Int = 0,
    val practiceBestScore: Int = 0,
    val questionsCompleted: Boolean = false,
    val questionsCompletedAtMs: Long? = null,
    val questionsCorrect: Int = 0,
    val questionsTotal: Int = 0,
    val questionsBestScore: Int = 0,
    val doubtsCompleted: Boolean = false,
    val doubtsCompletedAtMs: Long? = null,
    val doubtsCount: Int = 0,
    val xpAwarded: Int = 0,
    val updatedAtMs: Long = 0L,
)

@Entity(
    tableName = "study_sessions",
    indices = [Index(value = ["dateKey"]), Index(value = ["courseId"])],
)
data class StudySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateKey: String,
    val courseId: String?,
    val lessonId: String?,
    val durationSec: Long,
    val timestampMs: Long,
)

@Entity(
    tableName = "assessment_attempts",
    indices = [Index(value = ["courseId"])],
)
data class AssessmentAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val courseId: String,
    val chapterId: String?, // null = final assessment
    val score: Int,
    val total: Int,
    val passed: Boolean,
    val timestampMs: Long,
)

@Entity(
    tableName = "practice_attempts",
    indices = [Index(value = ["subjectId"]), Index(value = ["questionId"]), Index(value = ["timestampMs"])],
)
data class PracticeAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val questionId: String,
    val subjectId: String,
    val questionType: String,
    val difficulty: String,
    val correct: Boolean,
    val hintsUsed: Int,
    val userAnswer: String,
    val timestampMs: Long,
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val lessonId: String,
    val courseId: String,
    val title: String,
    val subjectTitle: String,
    val savedAtMs: Long,
)

@Entity(
    tableName = "notes",
    indices = [Index(value = ["lessonId"]), Index(value = ["updatedAtMs"])],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val lessonId: String?,
    val courseId: String?,
    val title: String,
    val content: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "recently_viewed",
    indices = [Index(value = ["viewedAtMs"])],
)
data class RecentlyViewedEntity(
    @PrimaryKey val lessonId: String,
    val courseId: String,
    val title: String,
    val subjectTitle: String,
    val viewedAtMs: Long,
)

@Entity(
    tableName = "flashcard_progress",
    indices = [Index(value = ["dueAtMs"])],
)
data class FlashcardProgressEntity(
    @PrimaryKey val cardId: String,
    val subjectId: String,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Float = 2.5f,
    val dueAtMs: Long = 0L,
    val lastReviewedMs: Long = 0L,
)

@Entity(tableName = "career_enrollments")
data class CareerEnrollmentEntity(
    @PrimaryKey val careerId: String,
    val enrolledAtMs: Long,
)

@Entity(
    tableName = "career_milestones",
    indices = [Index(value = ["careerId"])],
)
data class CareerMilestoneEntity(
    @PrimaryKey val milestoneId: String,
    val careerId: String,
    val completed: Boolean,
    val completedAtMs: Long,
)

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["threadId", "createdAtMs"])],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: String,
    val lessonId: String?,
    val role: String, // "user" or "assistant"
    val mode: String,
    val eli5: Boolean,
    val source: String, // "backend", "gemini", or "offline"
    val content: String,
    val createdAtMs: Long,
    val attachmentLabel: String? = null,
)

@Entity(
    tableName = "lesson_ai_cache",
    indices = [Index(value = ["lessonId"])],
)
data class LessonAiCacheEntity(
    @PrimaryKey val cacheKey: String, // "${lessonId}|${difficulty}|${kind}"
    val lessonId: String,
    val difficulty: String,
    val kind: String, // "LEARN_EXPLANATION", "PRACTICE_SET", "QUESTION_SET"
    val contentJson: String,
    val provider: String,
    val model: String,
    val createdAtMs: Long,
)

@Entity(tableName = "daily_challenges")
data class DailyChallengeEntity(
    @PrimaryKey val dateKey: String,
    val questionId: String,
    val correct: Boolean,
    val answeredAtMs: Long,
)

@Entity(
    tableName = "learning_threads",
    indices = [Index(value = ["updatedAtMs"])],
)
data class LearningThreadEntity(
    @PrimaryKey val threadId: String,
    val title: String,
    val lessonId: String?,
    val mode: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "downloaded_courses")
data class DownloadedCourseEntity(
    @PrimaryKey val courseId: String,
    val downloadedAtMs: Long,
    val lessonCount: Int,
)

@Entity(
    tableName = "generated_lessons",
    indices = [Index(value = ["createdAtMs"])],
)
data class GeneratedLessonEntity(
    @PrimaryKey val id: String,
    val subjectTitle: String,
    val title: String,
    val jsonBody: String,
    val createdAtMs: Long,
)

@Entity(tableName = "coding_projects")
data class CodingProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val language: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "coding_files",
    indices = [Index(value = ["projectId"])],
)
data class CodingFileEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val fileName: String,
    val language: String,
    val content: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "documents",
    indices = [Index(value = ["uploadedAtMs"])],
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mimeType: String,
    val extractedText: String,
    val sourceUri: String,
    val analysisSummary: String = "",
    val note: String = "",
    val uploadedAtMs: Long,
)

@Entity(
    tableName = "community_posts",
    indices = [Index(value = ["roomId"]), Index(value = ["createdAtMs"])],
)
data class CommunityPostEntity(
    @PrimaryKey val id: String,
    val roomId: String,
    val authorName: String,
    val title: String,
    val content: String,
    val repliesCount: Int = 0,
    val reported: Boolean = false,
    val createdAtMs: Long,
)

// --- NEXORA 2.0: Auth, AI-Generated Courses, Practice, Questions, Answers, Model Config (DB v5) ---

@Entity(
    tableName = "user_accounts",
    indices = [Index(value = ["email"], unique = true)],
)
data class UserAccountEntity(
    @PrimaryKey val id: String,
    val email: String,
    val displayName: String,
    val passwordHash: String,
    val passwordSalt: String,
    val level: String = "Beginner",
    val learningGoal: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastLoginMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "ai_courses",
    indices = [Index(value = ["topicNormalized"]), Index(value = ["lastAccessedMs"])],
)
data class AiCourseEntity(
    @PrimaryKey val id: String,
    val topicNormalized: String,
    val title: String,
    val categoryId: String,
    val categoryTitle: String,
    val shortDescription: String,
    val introduction: String,
    val difficulty: String,
    val learningGoal: String,
    val estimatedDuration: String,
    val estimatedHours: Int,
    val prerequisitesJson: String,
    val objectivesJson: String,
    val skillsJson: String,
    val roadmapJson: String,
    val finalProjectJson: String,
    val finalAssessmentJson: String = "[]",
    val provider: String = "gemini",
    val model: String = "",
    val generatedAtMs: Long,
    val lastAccessedMs: Long,
    val isFeatured: Boolean = false,
    val isBookmarked: Boolean = false,
    val isSavedOffline: Boolean = true,
)

@Entity(
    tableName = "ai_chapters",
    indices = [Index(value = ["courseId", "orderIndex"])],
)
data class AiChapterEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val orderIndex: Int,
    val title: String,
    val summary: String,
    val chapterTestJson: String = "[]",
    val generatedAtMs: Long,
)

@Entity(
    tableName = "ai_lessons",
    indices = [Index(value = ["courseId", "orderIndex"]), Index(value = ["chapterId", "orderIndex"])],
)
data class AiLessonEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val chapterId: String,
    val orderIndex: Int,
    val title: String,
    val durationMin: Int,
    val summary: String,
    val objectivesJson: String = "[]",
    val keyConceptsJson: String = "[]",
    val contentJson: String = "",
    val quickTip: String = "",
    val tryItCode: String = "",
    val hasFullContent: Boolean = false,
    val provider: String = "gemini",
    val model: String = "",
    val generatedAtMs: Long,
)

@Entity(
    tableName = "ai_practice_items",
    indices = [Index(value = ["lessonId", "orderIndex"]), Index(value = ["courseId"])],
)
data class AiPracticeItemEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val lessonId: String,
    val orderIndex: Int,
    val payloadJson: String,
    val generatedAtMs: Long,
)

@Entity(
    tableName = "ai_questions",
    indices = [Index(value = ["lessonId", "orderIndex"]), Index(value = ["courseId"])],
)
data class AiQuestionEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val lessonId: String,
    val orderIndex: Int,
    val payloadJson: String,
    val generatedAtMs: Long,
)

@Entity(
    tableName = "user_answers",
    indices = [Index(value = ["lessonId"]), Index(value = ["courseId"]), Index(value = ["answeredAtMs"])],
)
data class UserAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val courseId: String,
    val lessonId: String,
    val itemId: String,
    val itemKind: String, // "PRACTICE", "QUESTION", "ASSESSMENT"
    val userAnswer: String,
    val isCorrect: Boolean,
    val scorePercent: Int,
    val feedback: String,
    val answeredAtMs: Long,
)

@Entity(tableName = "ai_model_configs")
data class AiModelConfigEntity(
    @PrimaryKey val id: Int = 1,
    val mode: String = "auto",
    val fastModel: String = "",
    val strongModel: String = "",
    val availableModelsJson: String = "[]",
    val verifiedModelsJson: String = "[]",
    val lastVerifiedMs: Long = 0L,
    val lastStatus: String = "UNCONFIGURED",
    val lastError: String = "",
)
