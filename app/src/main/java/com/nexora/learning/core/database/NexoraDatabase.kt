package com.nexora.learning.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        CourseEnrollmentEntity::class,
        LessonProgressEntity::class,
        StudySessionEntity::class,
        AssessmentAttemptEntity::class,
        PracticeAttemptEntity::class,
        BookmarkEntity::class,
        NoteEntity::class,
        RecentlyViewedEntity::class,
        FlashcardProgressEntity::class,
        CareerEnrollmentEntity::class,
        CareerMilestoneEntity::class,
        ChatMessageEntity::class,
        DailyChallengeEntity::class,
        LearningThreadEntity::class,
        DownloadedCourseEntity::class,
        GeneratedLessonEntity::class,
        CodingProjectEntity::class,
        CodingFileEntity::class,
        DocumentEntity::class,
        CommunityPostEntity::class,
        LessonAiCacheEntity::class,
        UserAccountEntity::class,
        AiCourseEntity::class,
        AiChapterEntity::class,
        AiLessonEntity::class,
        AiPracticeItemEntity::class,
        AiQuestionEntity::class,
        UserAnswerEntity::class,
        AiModelConfigEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class NexoraDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun learningDao(): LearningDao
    abstract fun practiceDao(): PracticeDao
    abstract fun contentMetaDao(): ContentMetaDao
    abstract fun careerDao(): CareerDao
    abstract fun tutorDao(): TutorDao
    abstract fun offlineContentDao(): OfflineContentDao
    abstract fun ecosystemDao(): EcosystemDao
    abstract fun lessonAiCacheDao(): LessonAiCacheDao
    abstract fun authDao(): AuthDao
    abstract fun aiCourseDao(): AiCourseDao
    abstract fun aiModelConfigDao(): AiModelConfigDao

    companion object {
        @Volatile
        private var INSTANCE: NexoraDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS learning_threads (
                        threadId TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        lessonId TEXT,
                        mode TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_threads_updatedAtMs ON learning_threads(updatedAtMs)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS downloaded_courses (
                        courseId TEXT NOT NULL PRIMARY KEY,
                        downloadedAtMs INTEGER NOT NULL,
                        lessonCount INTEGER NOT NULL
                    )""",
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS generated_lessons (
                        id TEXT NOT NULL PRIMARY KEY,
                        subjectTitle TEXT NOT NULL,
                        title TEXT NOT NULL,
                        jsonBody TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_generated_lessons_createdAtMs ON generated_lessons(createdAtMs)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS coding_projects (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        language TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS coding_files (
                        id TEXT NOT NULL PRIMARY KEY,
                        projectId TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        language TEXT NOT NULL,
                        content TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_coding_files_projectId ON coding_files(projectId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS documents (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        extractedText TEXT NOT NULL,
                        sourceUri TEXT NOT NULL,
                        analysisSummary TEXT NOT NULL,
                        note TEXT NOT NULL,
                        uploadedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_documents_uploadedAtMs ON documents(uploadedAtMs)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS community_posts (
                        id TEXT NOT NULL PRIMARY KEY,
                        roomId TEXT NOT NULL,
                        authorName TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        repliesCount INTEGER NOT NULL,
                        reported INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_community_posts_roomId ON community_posts(roomId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_community_posts_createdAtMs ON community_posts(createdAtMs)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN currentStage TEXT NOT NULL DEFAULT 'LEARN'")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN learnCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN learnCompletedAtMs INTEGER")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN learnSectionIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN difficultyLevel TEXT NOT NULL DEFAULT 'Beginner'")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN practiceCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN practiceCompletedAtMs INTEGER")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN practiceAnswered INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN practiceCorrect INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN practiceBestScore INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN questionsCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN questionsCompletedAtMs INTEGER")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN questionsCorrect INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN questionsTotal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN questionsBestScore INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN doubtsCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN doubtsCompletedAtMs INTEGER")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN doubtsCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN xpAwarded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lesson_progress ADD COLUMN updatedAtMs INTEGER NOT NULL DEFAULT 0")
                // Preserve already-completed lessons non-destructively across all stages
                db.execSQL(
                    """UPDATE lesson_progress
                       SET currentStage = 'COMPLETED',
                           learnCompleted = 1,
                           practiceCompleted = 1,
                           questionsCompleted = 1,
                           doubtsCompleted = 1,
                           questionsBestScore = bestCheckScore
                       WHERE completed = 1""",
                )
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN attachmentLabel TEXT")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS lesson_ai_cache (
                        cacheKey TEXT NOT NULL PRIMARY KEY,
                        lessonId TEXT NOT NULL,
                        difficulty TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        contentJson TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        model TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_ai_cache_lessonId ON lesson_ai_cache(lessonId)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS user_accounts (
                        id TEXT NOT NULL PRIMARY KEY,
                        email TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        passwordHash TEXT NOT NULL,
                        passwordSalt TEXT NOT NULL,
                        level TEXT NOT NULL,
                        learningGoal TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        lastLoginMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_user_accounts_email ON user_accounts(email)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_courses (
                        id TEXT NOT NULL PRIMARY KEY,
                        topicNormalized TEXT NOT NULL,
                        title TEXT NOT NULL,
                        categoryId TEXT NOT NULL,
                        categoryTitle TEXT NOT NULL,
                        shortDescription TEXT NOT NULL,
                        introduction TEXT NOT NULL,
                        difficulty TEXT NOT NULL,
                        learningGoal TEXT NOT NULL,
                        estimatedDuration TEXT NOT NULL,
                        estimatedHours INTEGER NOT NULL,
                        prerequisitesJson TEXT NOT NULL,
                        objectivesJson TEXT NOT NULL,
                        skillsJson TEXT NOT NULL,
                        roadmapJson TEXT NOT NULL,
                        finalProjectJson TEXT NOT NULL,
                        finalAssessmentJson TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        model TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL,
                        lastAccessedMs INTEGER NOT NULL,
                        isFeatured INTEGER NOT NULL,
                        isBookmarked INTEGER NOT NULL,
                        isSavedOffline INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_courses_topicNormalized ON ai_courses(topicNormalized)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_courses_lastAccessedMs ON ai_courses(lastAccessedMs)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_chapters (
                        id TEXT NOT NULL PRIMARY KEY,
                        courseId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        chapterTestJson TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chapters_courseId_orderIndex ON ai_chapters(courseId, orderIndex)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_lessons (
                        id TEXT NOT NULL PRIMARY KEY,
                        courseId TEXT NOT NULL,
                        chapterId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        durationMin INTEGER NOT NULL,
                        summary TEXT NOT NULL,
                        objectivesJson TEXT NOT NULL,
                        keyConceptsJson TEXT NOT NULL,
                        contentJson TEXT NOT NULL,
                        quickTip TEXT NOT NULL,
                        tryItCode TEXT NOT NULL,
                        hasFullContent INTEGER NOT NULL,
                        provider TEXT NOT NULL,
                        model TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_lessons_courseId_orderIndex ON ai_lessons(courseId, orderIndex)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_lessons_chapterId_orderIndex ON ai_lessons(chapterId, orderIndex)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_practice_items (
                        id TEXT NOT NULL PRIMARY KEY,
                        courseId TEXT NOT NULL,
                        lessonId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_practice_items_lessonId_orderIndex ON ai_practice_items(lessonId, orderIndex)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_practice_items_courseId ON ai_practice_items(courseId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_questions (
                        id TEXT NOT NULL PRIMARY KEY,
                        courseId TEXT NOT NULL,
                        lessonId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_questions_lessonId_orderIndex ON ai_questions(lessonId, orderIndex)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_questions_courseId ON ai_questions(courseId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS user_answers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        courseId TEXT NOT NULL,
                        lessonId TEXT NOT NULL,
                        itemId TEXT NOT NULL,
                        itemKind TEXT NOT NULL,
                        userAnswer TEXT NOT NULL,
                        isCorrect INTEGER NOT NULL,
                        scorePercent INTEGER NOT NULL,
                        feedback TEXT NOT NULL,
                        answeredAtMs INTEGER NOT NULL
                    )""",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_answers_lessonId ON user_answers(lessonId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_answers_courseId ON user_answers(courseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_answers_answeredAtMs ON user_answers(answeredAtMs)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS ai_model_configs (
                        id INTEGER NOT NULL PRIMARY KEY,
                        mode TEXT NOT NULL,
                        fastModel TEXT NOT NULL,
                        strongModel TEXT NOT NULL,
                        availableModelsJson TEXT NOT NULL,
                        verifiedModelsJson TEXT NOT NULL,
                        lastVerifiedMs INTEGER NOT NULL,
                        lastStatus TEXT NOT NULL,
                        lastError TEXT NOT NULL
                    )""",
                )
            }
        }

        fun getInstance(context: Context): NexoraDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoraDatabase::class.java,
                    "nexora.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
