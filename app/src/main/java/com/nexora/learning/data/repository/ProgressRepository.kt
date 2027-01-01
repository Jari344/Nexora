package com.nexora.learning.data.repository

import com.nexora.learning.core.database.AssessmentAttemptEntity
import com.nexora.learning.core.database.BookmarkEntity
import com.nexora.learning.core.database.CourseEnrollmentEntity
import com.nexora.learning.core.database.DailyChallengeEntity
import com.nexora.learning.core.database.FlashcardProgressEntity
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.database.NoteEntity
import com.nexora.learning.core.database.PracticeAttemptEntity
import com.nexora.learning.core.database.RecentlyViewedEntity
import com.nexora.learning.core.database.StudySessionEntity
import com.nexora.learning.core.database.UserProfileEntity
import com.nexora.learning.core.engine.ProgressAnalytics
import com.nexora.learning.core.engine.Sm2Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class ProgressRepository(private val db: NexoraDatabase) {

    private val profileDao = db.userProfileDao()
    private val learningDao = db.learningDao()
    private val practiceDao = db.practiceDao()
    private val metaDao = db.contentMetaDao()

    val profile: Flow<UserProfileEntity?> = profileDao.observeProfile()
    val enrollments: Flow<List<CourseEnrollmentEntity>> = learningDao.observeEnrollments()
    val lessonProgress: Flow<List<LessonProgressEntity>> = learningDao.observeAllLessonProgress()
    val studySessions: Flow<List<StudySessionEntity>> = learningDao.observeStudySessions()
    val totalSeconds: Flow<Long> = learningDao.observeTotalSeconds()
    val assessments: Flow<List<AssessmentAttemptEntity>> = learningDao.observeAssessments()
    val recentlyViewed: Flow<List<RecentlyViewedEntity>> = learningDao.observeRecentlyViewed()
    val practiceAttempts: Flow<List<PracticeAttemptEntity>> = practiceDao.observeAttempts()
    val dailyChallenges: Flow<List<DailyChallengeEntity>> = practiceDao.observeAllDailyChallenges()
    val flashcardProgress: Flow<List<FlashcardProgressEntity>> = practiceDao.observeFlashcardProgress()
    val bookmarks: Flow<List<BookmarkEntity>> = metaDao.observeBookmarks()
    val notes: Flow<List<NoteEntity>> = metaDao.observeNotes()

    fun todaySeconds(): Flow<Long> = learningDao.observeSecondsForDate(ProgressAnalytics.todayKey())
    fun todayChallenge(): Flow<DailyChallengeEntity?> = practiceDao.observeDailyChallenge(ProgressAnalytics.todayKey())
    fun isBookmarked(lessonId: String): Flow<Boolean> = metaDao.observeIsBookmarked(lessonId)
    fun notesForLesson(lessonId: String): Flow<List<NoteEntity>> = metaDao.observeNotesForLesson(lessonId)
    fun courseProgress(courseId: String): Flow<List<LessonProgressEntity>> = learningDao.observeCourseLessonProgress(courseId)

    suspend fun saveProfile(name: String, bio: String, level: String, avatarHex: String, interests: List<String>) {
        val existing = profileDao.getProfile()
        profileDao.upsert(
            UserProfileEntity(
                id = 1,
                name = name.trim().ifBlank { "Learner" },
                bio = bio.trim(),
                level = level,
                avatarHex = avatarHex,
                interestsCsv = interests.joinToString(","),
                createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis(),
            ),
        )
    }

    suspend fun enrollInCourse(courseId: String, firstLessonId: String? = null) {
        val now = System.currentTimeMillis()
        val existing = learningDao.getEnrollment(courseId)
        if (existing == null) {
            learningDao.upsertEnrollment(
                CourseEnrollmentEntity(
                    courseId = courseId,
                    enrolledAtMs = now,
                    lastLessonId = firstLessonId,
                    lastOpenedMs = now,
                ),
            )
        } else {
            learningDao.upsertEnrollment(
                existing.copy(lastOpenedMs = now, lastLessonId = existing.lastLessonId ?: firstLessonId),
            )
        }
    }

    suspend fun unenrollCourse(courseId: String) {
        learningDao.deleteEnrollment(courseId)
    }

    suspend fun markLessonOpened(courseId: String, lessonId: String, lessonTitle: String, subjectTitle: String) {
        val now = System.currentTimeMillis()
        val existing = learningDao.getEnrollment(courseId)
        learningDao.upsertEnrollment(
            CourseEnrollmentEntity(
                courseId = courseId,
                enrolledAtMs = existing?.enrolledAtMs ?: now,
                lastLessonId = lessonId,
                lastOpenedMs = now,
            ),
        )
        learningDao.upsertRecentlyViewed(
            RecentlyViewedEntity(
                lessonId = lessonId,
                courseId = courseId,
                title = lessonTitle,
                subjectTitle = subjectTitle,
                viewedAtMs = now,
            ),
        )
    }

    suspend fun setLessonCompleted(courseId: String, lessonId: String, completed: Boolean, checkScore: Int? = null) {
        val now = System.currentTimeMillis()
        val existing = learningDao.getLessonProgress(lessonId)
        learningDao.upsertLessonProgress(
            LessonProgressEntity(
                lessonId = lessonId,
                courseId = courseId,
                completed = completed,
                completedAtMs = if (completed) now else existing?.completedAtMs,
                bestCheckScore = maxOf(existing?.bestCheckScore ?: 0, checkScore ?: 0),
                timeSpentSec = existing?.timeSpentSec ?: 0L,
            ),
        )
        if (completed) {
            recordStudySession(courseId, lessonId, 60L)
        }
    }

    suspend fun recordStudySession(courseId: String?, lessonId: String?, durationSec: Long) {
        val clamped = durationSec.coerceIn(5L, 7_200L)
        val now = System.currentTimeMillis()
        learningDao.insertStudySession(
            StudySessionEntity(
                dateKey = ProgressAnalytics.todayKey(),
                courseId = courseId,
                lessonId = lessonId,
                durationSec = clamped,
                timestampMs = now,
            ),
        )
        if (lessonId != null && courseId != null) {
            val existing = learningDao.getLessonProgress(lessonId)
            learningDao.upsertLessonProgress(
                LessonProgressEntity(
                    lessonId = lessonId,
                    courseId = courseId,
                    completed = existing?.completed ?: false,
                    completedAtMs = existing?.completedAtMs,
                    bestCheckScore = existing?.bestCheckScore ?: 0,
                    timeSpentSec = (existing?.timeSpentSec ?: 0L) + clamped,
                ),
            )
        }
    }

    suspend fun recordAssessment(courseId: String, chapterId: String?, score: Int, total: Int) {
        val passed = total > 0 && (score.toFloat() / total) >= 0.7f
        learningDao.insertAssessmentAttempt(
            AssessmentAttemptEntity(
                courseId = courseId,
                chapterId = chapterId,
                score = score,
                total = total,
                passed = passed,
                timestampMs = System.currentTimeMillis(),
            ),
        )
        recordStudySession(courseId, null, 180L)
    }

    suspend fun recordPracticeAttempt(
        questionId: String,
        subjectId: String,
        questionType: String,
        difficulty: String,
        correct: Boolean,
        hintsUsed: Int,
        userAnswer: String,
    ) {
        practiceDao.insertAttempt(
            PracticeAttemptEntity(
                questionId = questionId,
                subjectId = subjectId,
                questionType = questionType,
                difficulty = difficulty,
                correct = correct,
                hintsUsed = hintsUsed,
                userAnswer = userAnswer.take(400),
                timestampMs = System.currentTimeMillis(),
            ),
        )
        recordStudySession(subjectId, null, 45L)
    }

    suspend fun recordDailyChallenge(questionId: String, correct: Boolean) {
        practiceDao.upsertDailyChallenge(
            DailyChallengeEntity(
                dateKey = ProgressAnalytics.todayKey(),
                questionId = questionId,
                correct = correct,
                answeredAtMs = System.currentTimeMillis(),
            ),
        )
        recordStudySession(null, null, 60L)
    }

    suspend fun reviewFlashcard(cardId: String, subjectId: String, quality: Int) {
        val now = System.currentTimeMillis()
        val prev = practiceDao.getFlashcardProgress(cardId)
        val next = Sm2Scheduler.schedule(
            previousReps = prev?.repetitions ?: 0,
            previousIntervalDays = prev?.intervalDays ?: 0,
            previousEase = prev?.easeFactor ?: 2.5f,
            quality = quality,
            nowMs = now,
        )
        practiceDao.upsertFlashcardProgress(
            FlashcardProgressEntity(
                cardId = cardId,
                subjectId = subjectId,
                repetitions = next.repetitions,
                intervalDays = next.intervalDays,
                easeFactor = next.easeFactor,
                dueAtMs = next.dueAtMs,
                lastReviewedMs = now,
            ),
        )
        recordStudySession(subjectId, null, 20L)
    }

    suspend fun toggleBookmark(lessonId: String, courseId: String, title: String, subjectTitle: String, currentlySaved: Boolean) {
        if (currentlySaved) {
            metaDao.deleteBookmark(lessonId)
        } else {
            metaDao.upsertBookmark(
                BookmarkEntity(
                    lessonId = lessonId,
                    courseId = courseId,
                    title = title,
                    subjectTitle = subjectTitle,
                    savedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun saveNote(existingId: Long? = null, lessonId: String?, courseId: String?, title: String, content: String): Long {
        val now = System.currentTimeMillis()
        val entity = NoteEntity(
            id = existingId ?: 0L,
            lessonId = lessonId,
            courseId = courseId,
            title = title.trim().ifBlank { "Untitled Note" },
            content = content.trim(),
            updatedAtMs = now,
        )
        return if (existingId != null && existingId > 0L) {
            metaDao.updateNote(entity)
            existingId
        } else {
            metaDao.insertNote(entity)
        }
    }

    suspend fun deleteNote(id: Long) = metaDao.deleteNote(id)

    fun observeDownloadedCourses() = db.offlineContentDao().observeDownloads()

    suspend fun toggleCourseDownloaded(courseId: String, lessonCount: Int, currentlyDownloaded: Boolean) {
        if (currentlyDownloaded) {
            db.offlineContentDao().removeDownload(courseId)
        } else {
            db.offlineContentDao().markDownloaded(
                com.nexora.learning.core.database.DownloadedCourseEntity(
                    courseId = courseId,
                    downloadedAtMs = System.currentTimeMillis(),
                    lessonCount = lessonCount,
                ),
            )
        }
    }

    suspend fun resetAllUserData() {
        withContext(Dispatchers.IO) {
            db.clearAllTables()
        }
    }
}
