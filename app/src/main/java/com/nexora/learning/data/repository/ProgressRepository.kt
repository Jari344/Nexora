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
import com.nexora.learning.core.engine.LessonJourneyEngine
import com.nexora.learning.core.engine.LessonStage
import com.nexora.learning.core.engine.ProgressAnalytics
import com.nexora.learning.core.engine.Sm2Scheduler
import com.nexora.learning.core.network.LessonJourneySyncDto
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
        val mergedBest = maxOf(existing?.bestCheckScore ?: 0, checkScore ?: 0)
        learningDao.upsertLessonProgress(
            (existing ?: LessonProgressEntity(lessonId = lessonId, courseId = courseId)).copy(
                completed = completed,
                completedAtMs = if (completed) (existing?.completedAtMs ?: now) else existing?.completedAtMs,
                bestCheckScore = mergedBest,
                currentStage = if (completed) LessonStage.COMPLETED.name else (existing?.currentStage ?: LessonStage.LEARN.name),
                learnCompleted = completed || existing?.learnCompleted == true,
                practiceCompleted = completed || existing?.practiceCompleted == true,
                questionsCompleted = completed || existing?.questionsCompleted == true,
                doubtsCompleted = completed || existing?.doubtsCompleted == true,
                questionsBestScore = maxOf(existing?.questionsBestScore ?: 0, mergedBest),
                updatedAtMs = now,
            ),
        )
        if (completed) {
            recordStudySession(courseId, lessonId, 60L)
        }
    }

    suspend fun getOrInitLessonProgress(courseId: String, lessonId: String, defaultDifficulty: String = "Beginner"): LessonProgressEntity =
        learningDao.getLessonProgress(lessonId) ?: LessonProgressEntity(
            lessonId = lessonId,
            courseId = courseId,
            difficultyLevel = defaultDifficulty,
            currentStage = LessonStage.LEARN.name,
            updatedAtMs = System.currentTimeMillis(),
        )

    suspend fun saveLearnProgress(courseId: String, lessonId: String, sectionIndex: Int, difficulty: String) {
        val existing = getOrInitLessonProgress(courseId, lessonId, difficulty)
        learningDao.upsertLessonProgress(
            existing.copy(
                learnSectionIndex = sectionIndex.coerceAtLeast(0),
                difficultyLevel = difficulty,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun completeLearnStage(courseId: String, lessonId: String, difficulty: String) {
        val now = System.currentTimeMillis()
        val existing = getOrInitLessonProgress(courseId, lessonId, difficulty)
        val next = existing.copy(
            learnCompleted = true,
            learnCompletedAtMs = existing.learnCompletedAtMs ?: now,
            difficultyLevel = difficulty,
            currentStage = if (existing.practiceCompleted) existing.currentStage else LessonStage.PRACTICE.name,
            updatedAtMs = now,
        )
        learningDao.upsertLessonProgress(next)
        recordStudySession(courseId, lessonId, 90L)
    }

    suspend fun updatePracticeProgress(
        courseId: String,
        lessonId: String,
        answeredCount: Int,
        correctCount: Int,
        totalCount: Int,
    ) {
        val now = System.currentTimeMillis()
        val existing = getOrInitLessonProgress(courseId, lessonId)
        val pct = if (totalCount > 0) ((correctCount.toFloat() / totalCount) * 100).toInt() else 0
        learningDao.upsertLessonProgress(
            existing.copy(
                practiceAnswered = maxOf(existing.practiceAnswered, answeredCount),
                practiceCorrect = maxOf(existing.practiceCorrect, correctCount),
                practiceBestScore = maxOf(existing.practiceBestScore, pct),
                updatedAtMs = now,
            ),
        )
    }

    suspend fun completePracticeStage(courseId: String, lessonId: String, correctCount: Int, totalCount: Int) {
        val now = System.currentTimeMillis()
        val existing = getOrInitLessonProgress(courseId, lessonId)
        val pct = if (totalCount > 0) ((correctCount.toFloat() / totalCount) * 100).toInt() else 0
        learningDao.upsertLessonProgress(
            existing.copy(
                learnCompleted = true,
                practiceCompleted = true,
                practiceCompletedAtMs = existing.practiceCompletedAtMs ?: now,
                practiceAnswered = maxOf(existing.practiceAnswered, totalCount),
                practiceCorrect = maxOf(existing.practiceCorrect, correctCount),
                practiceBestScore = maxOf(existing.practiceBestScore, pct),
                currentStage = if (existing.questionsCompleted) existing.currentStage else LessonStage.QUESTIONS.name,
                updatedAtMs = now,
            ),
        )
        recordStudySession(courseId, lessonId, 90L)
    }

    suspend fun completeQuestionsStage(courseId: String, lessonId: String, correctCount: Int, totalCount: Int) {
        val now = System.currentTimeMillis()
        val existing = getOrInitLessonProgress(courseId, lessonId)
        val pct = if (totalCount > 0) ((correctCount.toFloat() / totalCount) * 100).toInt() else 0
        val best = maxOf(existing.questionsBestScore, pct)
        learningDao.upsertLessonProgress(
            existing.copy(
                learnCompleted = true,
                practiceCompleted = true,
                questionsCompleted = true,
                questionsCompletedAtMs = existing.questionsCompletedAtMs ?: now,
                questionsCorrect = maxOf(existing.questionsCorrect, correctCount),
                questionsTotal = maxOf(existing.questionsTotal, totalCount),
                questionsBestScore = best,
                bestCheckScore = maxOf(existing.bestCheckScore, best),
                currentStage = if (existing.doubtsCompleted) existing.currentStage else LessonStage.DOUBTS.name,
                updatedAtMs = now,
            ),
        )
        recordAssessment(courseId, "lesson:$lessonId", correctCount, totalCount)
    }

    suspend fun incrementDoubtCount(courseId: String, lessonId: String) {
        val existing = getOrInitLessonProgress(courseId, lessonId)
        learningDao.upsertLessonProgress(
            existing.copy(
                doubtsCount = existing.doubtsCount + 1,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun finishLessonJourney(courseId: String, lessonId: String): LessonProgressEntity {
        val now = System.currentTimeMillis()
        val existing = getOrInitLessonProgress(courseId, lessonId)
        val computedXp = if (existing.xpAwarded > 0) {
            existing.xpAwarded
        } else {
            LessonJourneyEngine.computeLessonXp(
                practiceCorrect = existing.practiceCorrect,
                practiceTotal = existing.practiceAnswered.coerceAtLeast(1),
                questionsCorrect = existing.questionsCorrect,
                questionsTotal = existing.questionsTotal.coerceAtLeast(1),
                doubtsCount = existing.doubtsCount,
            )
        }
        val finalRow = existing.copy(
            completed = true,
            completedAtMs = existing.completedAtMs ?: now,
            learnCompleted = true,
            learnCompletedAtMs = existing.learnCompletedAtMs ?: now,
            practiceCompleted = true,
            practiceCompletedAtMs = existing.practiceCompletedAtMs ?: now,
            questionsCompleted = true,
            questionsCompletedAtMs = existing.questionsCompletedAtMs ?: now,
            doubtsCompleted = true,
            doubtsCompletedAtMs = existing.doubtsCompletedAtMs ?: now,
            currentStage = LessonStage.COMPLETED.name,
            xpAwarded = computedXp,
            updatedAtMs = now,
        )
        learningDao.upsertLessonProgress(finalRow)
        if (!existing.completed) {
            recordStudySession(courseId, lessonId, 120L)
        }
        return finalRow
    }

    suspend fun mergeSyncedJourneys(remoteRows: List<LessonJourneySyncDto>) {
        for (dto in remoteRows) {
            if (dto.lessonId.isBlank() || dto.courseId.isBlank()) continue
            val local = learningDao.getLessonProgress(dto.lessonId)
            val remote = LessonProgressEntity(
                lessonId = dto.lessonId,
                courseId = dto.courseId,
                completed = dto.completed,
                completedAtMs = if (dto.completed) dto.updatedAtMs.takeIf { it > 0 } else null,
                bestCheckScore = dto.questionsBestScore,
                currentStage = dto.currentStage,
                learnCompleted = dto.learnCompleted,
                practiceCompleted = dto.practiceCompleted,
                practiceAnswered = dto.practiceAnswered,
                practiceCorrect = dto.practiceCorrect,
                practiceBestScore = dto.practiceBestScore,
                questionsCompleted = dto.questionsCompleted,
                questionsCorrect = dto.questionsCorrect,
                questionsTotal = dto.questionsTotal,
                questionsBestScore = dto.questionsBestScore,
                doubtsCompleted = dto.doubtsCompleted,
                doubtsCount = dto.doubtsCount,
                xpAwarded = dto.xpAwarded,
                difficultyLevel = dto.difficultyLevel,
                updatedAtMs = dto.updatedAtMs,
            )
            learningDao.upsertLessonProgress(LessonJourneyEngine.mergeProgressMonotonic(local, remote))
        }
    }

    fun toSyncDto(entity: LessonProgressEntity): LessonJourneySyncDto = LessonJourneySyncDto(
        lessonId = entity.lessonId,
        courseId = entity.courseId,
        completed = entity.completed,
        currentStage = entity.currentStage,
        learnCompleted = entity.learnCompleted,
        practiceCompleted = entity.practiceCompleted,
        practiceAnswered = entity.practiceAnswered,
        practiceCorrect = entity.practiceCorrect,
        practiceBestScore = entity.practiceBestScore,
        questionsCompleted = entity.questionsCompleted,
        questionsCorrect = entity.questionsCorrect,
        questionsTotal = entity.questionsTotal,
        questionsBestScore = entity.questionsBestScore,
        doubtsCompleted = entity.doubtsCompleted,
        doubtsCount = entity.doubtsCount,
        xpAwarded = entity.xpAwarded,
        difficultyLevel = entity.difficultyLevel,
        updatedAtMs = entity.updatedAtMs,
    )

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
                (existing ?: LessonProgressEntity(lessonId = lessonId, courseId = courseId)).copy(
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
