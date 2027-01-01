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
    ],
    version = 3,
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

        fun getInstance(context: Context): NexoraDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoraDatabase::class.java,
                    "nexora.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
