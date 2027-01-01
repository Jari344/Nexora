package com.nexora.learning.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}

@Dao
interface LearningDao {
    @Query("SELECT * FROM course_enrollments ORDER BY lastOpenedMs DESC")
    fun observeEnrollments(): Flow<List<CourseEnrollmentEntity>>

    @Query("SELECT * FROM course_enrollments WHERE courseId = :courseId")
    suspend fun getEnrollment(courseId: String): CourseEnrollmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEnrollment(entity: CourseEnrollmentEntity)

    @Query("DELETE FROM course_enrollments WHERE courseId = :courseId")
    suspend fun deleteEnrollment(courseId: String)

    @Query("SELECT * FROM lesson_progress")
    fun observeAllLessonProgress(): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress WHERE courseId = :courseId")
    fun observeCourseLessonProgress(courseId: String): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId")
    suspend fun getLessonProgress(lessonId: String): LessonProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLessonProgress(entity: LessonProgressEntity)

    @Query("SELECT * FROM study_sessions ORDER BY timestampMs DESC")
    fun observeStudySessions(): Flow<List<StudySessionEntity>>

    @Insert
    suspend fun insertStudySession(session: StudySessionEntity)

    @Query("SELECT COALESCE(SUM(durationSec), 0) FROM study_sessions WHERE dateKey = :dateKey")
    fun observeSecondsForDate(dateKey: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationSec), 0) FROM study_sessions")
    fun observeTotalSeconds(): Flow<Long>

    @Query("SELECT * FROM assessment_attempts ORDER BY timestampMs DESC")
    fun observeAssessments(): Flow<List<AssessmentAttemptEntity>>

    @Insert
    suspend fun insertAssessmentAttempt(attempt: AssessmentAttemptEntity)

    @Query("SELECT * FROM recently_viewed ORDER BY viewedAtMs DESC LIMIT 12")
    fun observeRecentlyViewed(): Flow<List<RecentlyViewedEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentlyViewed(item: RecentlyViewedEntity)

    @Query("DELETE FROM recently_viewed")
    suspend fun clearRecentlyViewed()
}

@Dao
interface PracticeDao {
    @Query("SELECT * FROM practice_attempts ORDER BY timestampMs DESC")
    fun observeAttempts(): Flow<List<PracticeAttemptEntity>>

    @Insert
    suspend fun insertAttempt(attempt: PracticeAttemptEntity)

    @Query("SELECT * FROM daily_challenges WHERE dateKey = :dateKey")
    fun observeDailyChallenge(dateKey: String): Flow<DailyChallengeEntity?>

    @Query("SELECT * FROM daily_challenges ORDER BY answeredAtMs DESC")
    fun observeAllDailyChallenges(): Flow<List<DailyChallengeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyChallenge(record: DailyChallengeEntity)

    @Query("SELECT * FROM flashcard_progress")
    fun observeFlashcardProgress(): Flow<List<FlashcardProgressEntity>>

    @Query("SELECT * FROM flashcard_progress WHERE cardId = :cardId")
    suspend fun getFlashcardProgress(cardId: String): FlashcardProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcardProgress(progress: FlashcardProgressEntity)
}

@Dao
interface ContentMetaDao {
    @Query("SELECT * FROM bookmarks ORDER BY savedAtMs DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE lessonId = :lessonId)")
    fun observeIsBookmarked(lessonId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE lessonId = :lessonId")
    suspend fun deleteBookmark(lessonId: String)

    @Query("SELECT * FROM notes ORDER BY updatedAtMs DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE lessonId = :lessonId ORDER BY updatedAtMs DESC")
    fun observeNotesForLesson(lessonId: String): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)
}

@Dao
interface CareerDao {
    @Query("SELECT * FROM career_enrollments ORDER BY enrolledAtMs DESC")
    fun observeEnrollments(): Flow<List<CareerEnrollmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enroll(entity: CareerEnrollmentEntity)

    @Query("DELETE FROM career_enrollments WHERE careerId = :careerId")
    suspend fun unenroll(careerId: String)

    @Query("SELECT * FROM career_milestones")
    fun observeMilestones(): Flow<List<CareerMilestoneEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMilestone(entity: CareerMilestoneEntity)
}

@Dao
interface TutorDao {
    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAtMs ASC")
    fun observeThread(threadId: String): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insertMessage(msg: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId")
    suspend fun clearThread(threadId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    @Query("SELECT COUNT(*) FROM chat_messages WHERE role = 'user'")
    fun observeUserMessageCount(): Flow<Int>

    @Query("SELECT * FROM learning_threads ORDER BY updatedAtMs DESC LIMIT 30")
    fun observeThreads(): Flow<List<LearningThreadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: LearningThreadEntity)

    @Query("DELETE FROM learning_threads WHERE threadId = :threadId")
    suspend fun deleteThread(threadId: String)

    @Query("DELETE FROM learning_threads")
    suspend fun clearAllThreads()
}

@Dao
interface OfflineContentDao {
    @Query("SELECT * FROM downloaded_courses")
    fun observeDownloads(): Flow<List<DownloadedCourseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markDownloaded(entity: DownloadedCourseEntity)

    @Query("DELETE FROM downloaded_courses WHERE courseId = :courseId")
    suspend fun removeDownload(courseId: String)

    @Query("SELECT * FROM generated_lessons ORDER BY createdAtMs DESC")
    fun observeGeneratedLessons(): Flow<List<GeneratedLessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGeneratedLesson(entity: GeneratedLessonEntity)

    @Query("DELETE FROM generated_lessons WHERE id = :id")
    suspend fun deleteGeneratedLesson(id: String)
}

@Dao
interface LessonAiCacheDao {
    @Query("SELECT * FROM lesson_ai_cache WHERE cacheKey = :cacheKey")
    suspend fun get(cacheKey: String): LessonAiCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: LessonAiCacheEntity)

    @Query("DELETE FROM lesson_ai_cache WHERE lessonId = :lessonId")
    suspend fun clearForLesson(lessonId: String)

    @Query("DELETE FROM lesson_ai_cache")
    suspend fun clearAll()
}

@Dao
interface EcosystemDao {
    // Coding Studio
    @Query("SELECT * FROM coding_projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<CodingProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: CodingProjectEntity)

    @Query("DELETE FROM coding_projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    @Query("SELECT * FROM coding_files WHERE projectId = :projectId ORDER BY fileName ASC")
    fun observeFiles(projectId: String): Flow<List<CodingFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: CodingFileEntity)

    @Query("DELETE FROM coding_files WHERE id = :id")
    suspend fun deleteFile(id: String)

    @Query("DELETE FROM coding_files WHERE projectId = :projectId")
    suspend fun deleteFilesForProject(projectId: String)

    // Document Intelligence
    @Query("SELECT * FROM documents ORDER BY uploadedAtMs DESC")
    fun observeDocuments(): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: String)

    // Community
    @Query("SELECT * FROM community_posts WHERE (:roomId = 'all' OR roomId = :roomId) AND reported = 0 ORDER BY createdAtMs DESC")
    fun observePosts(roomId: String): Flow<List<CommunityPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPost(post: CommunityPostEntity)

    @Query("UPDATE community_posts SET reported = 1 WHERE id = :postId")
    suspend fun markPostReported(postId: String)
}
