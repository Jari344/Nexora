package com.nexora.learning.core.engine

import com.nexora.learning.core.database.CourseEnrollmentEntity
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.database.PracticeAttemptEntity
import com.nexora.learning.core.database.UserProfileEntity
import com.nexora.learning.core.network.LearningMemoryDto

/**
 * Constructs a compact, privacy-scoped learner profile summary sent to the AI backend
 * strictly when the user has Learning Memory enabled in Settings.
 */
object LearningMemoryBuilder {

    fun build(
        profile: UserProfileEntity?,
        enrollments: List<CourseEnrollmentEntity>,
        lessonProgress: List<LessonProgressEntity>,
        practiceAttempts: List<PracticeAttemptEntity>,
        courseTitles: Map<String, String>,
        lessonTitles: Map<String, String>,
    ): LearningMemoryDto {
        val goals = profile?.interestsCsv?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val enrolled = enrollments.mapNotNull { courseTitles[it.courseId] ?: it.courseId }.take(6)
        val completed = lessonProgress.filter { it.completed }.map { lessonTitles[it.lessonId] ?: it.lessonId }.take(10)

        val bySubject = practiceAttempts.groupBy { it.subjectId }
        val weak = bySubject.entries
            .map { (sid, list) ->
                val acc = ProgressAnalytics.accuracyPercent(list.count { it.correct }, list.size)
                Triple(courseTitles[sid] ?: sid, acc, list.size)
            }
            .filter { (_, acc, count) -> count >= 1 && acc < 70 }
            .sortedBy { it.second }
            .map { "${it.first} (${it.second}%)" }
            .take(5)

        val recentMistakes = practiceAttempts
            .filter { !it.correct }
            .take(4)
            .map { "${courseTitles[it.subjectId] ?: it.subjectId}: ${it.questionType}" }

        val accuracy = if (practiceAttempts.isEmpty()) null else {
            ProgressAnalytics.accuracyPercent(practiceAttempts.count { it.correct }, practiceAttempts.size)
        }

        return LearningMemoryDto(
            level = profile?.level ?: "Beginner",
            goals = goals,
            enrolledCourses = enrolled,
            completedLessons = completed,
            weakTopics = weak,
            recentMistakes = recentMistakes,
            quizAccuracy = accuracy,
        )
    }
}
