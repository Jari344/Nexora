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
    ],
    version = 4,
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

        fun getInstance(context: Context): NexoraDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoraDatabase::class.java,
                    "nexora.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
