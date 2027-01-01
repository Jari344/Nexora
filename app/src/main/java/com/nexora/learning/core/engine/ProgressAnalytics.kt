package com.nexora.learning.core.engine

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Immutable
data class BadgeStatus(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val progressLabel: String,
)

@Immutable
data class DailyActivityPoint(
    val dateKey: String,
    val label: String,
    val minutes: Int,
)

object ProgressAnalytics {
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun todayKey(date: LocalDate = LocalDate.now()): String = date.format(dateFmt)

    /**
     * Computes current consecutive learning streak from date keys (YYYY-MM-DD).
     * Today is optional so a user who studied yesterday keeps their streak alive today.
     */
    fun computeStreak(activeDateKeys: Set<String>, today: LocalDate = LocalDate.now()): Int {
        if (activeDateKeys.isEmpty()) return 0
        var cursor = if (today.format(dateFmt) in activeDateKeys) today else today.minusDays(1)
        if (cursor.format(dateFmt) !in activeDateKeys) return 0
        var streak = 0
        while (cursor.format(dateFmt) in activeDateKeys) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun computeLongestStreak(activeDateKeys: Set<String>): Int {
        if (activeDateKeys.isEmpty()) return 0
        val sorted = activeDateKeys.mapNotNull {
            runCatching { LocalDate.parse(it, dateFmt) }.getOrNull()
        }.sorted()
        if (sorted.isEmpty()) return 0
        var best = 1
        var current = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                current += 1
                if (current > best) best = current
            } else if (sorted[i] != sorted[i - 1]) {
                current = 1
            }
        }
        return best
    }

    fun lastNDaysActivity(
        secondsByDate: Map<String, Long>,
        days: Int = 7,
        today: LocalDate = LocalDate.now(),
    ): List<DailyActivityPoint> {
        val shortDay = arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return (days - 1 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val key = d.format(dateFmt)
            val mins = ((secondsByDate[key] ?: 0L) / 60L).toInt()
            val lbl = if (days <= 7) shortDay[d.dayOfWeek.value - 1] else d.dayOfMonth.toString()
            DailyActivityPoint(dateKey = key, label = lbl, minutes = mins)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val mins = totalSeconds / 60L
        return when {
            mins < 60L -> "${mins}m"
            mins % 60L == 0L -> "${mins / 60L}h"
            else -> "${mins / 60L}h ${mins % 60L}m"
        }
    }

    fun computeXp(
        completedLessons: Int,
        correctPractice: Int,
        assessmentsPassed: Int,
        flashcardsReviewed: Int,
        codingProjects: Int,
    ): Int = (completedLessons * 100) +
        (correctPractice * 25) +
        (assessmentsPassed * 50) +
        (flashcardsReviewed * 10) +
        (codingProjects * 40)

    fun computeLevel(xp: Int): Int = 1 + (xp.coerceAtLeast(0) / 250)

    fun xpProgressInLevel(xp: Int): Float = ((xp.coerceAtLeast(0) % 250) / 250f).coerceIn(0f, 1f)

    fun accuracyPercent(correct: Int, total: Int): Int =
        if (total <= 0) 0 else ((correct.toFloat() / total) * 100f).toInt().coerceIn(0, 100)

    fun deterministicDailyIndex(totalQuestions: Int, date: LocalDate = LocalDate.now()): Int {
        if (totalQuestions <= 0) return 0
        val seed = date.year * 400 + date.dayOfYear
        return Math.floorMod(seed, totalQuestions)
    }

    fun computeBadges(
        completedLessons: Int,
        completedCourses: Int,
        streakDays: Int,
        practiceTotal: Int,
        practiceCorrect: Int,
        notesCount: Int,
        careersEnrolled: Int,
        totalMinutes: Int,
        tutorQuestions: Int,
    ): List<BadgeStatus> {
        val acc = accuracyPercent(practiceCorrect, practiceTotal)
        return listOf(
            BadgeStatus(
                id = "first_lesson",
                title = "First Step",
                description = "Complete your first structured lesson.",
                unlocked = completedLessons >= 1,
                progressLabel = "${completedLessons.coerceAtMost(1)}/1 lesson",
            ),
            BadgeStatus(
                id = "deep_learner",
                title = "Momentum",
                description = "Complete 10 lessons across any subjects.",
                unlocked = completedLessons >= 10,
                progressLabel = "${completedLessons.coerceAtMost(10)}/10 lessons",
            ),
            BadgeStatus(
                id = "course_finisher",
                title = "Course Finisher",
                description = "Finish all lessons in a course.",
                unlocked = completedCourses >= 1,
                progressLabel = "${completedCourses.coerceAtMost(1)}/1 course",
            ),
            BadgeStatus(
                id = "streak_3",
                title = "3-Day Rhythm",
                description = "Study on 3 consecutive days.",
                unlocked = streakDays >= 3,
                progressLabel = "${streakDays.coerceAtMost(3)}/3 days",
            ),
            BadgeStatus(
                id = "streak_7",
                title = "Weekly Discipline",
                description = "Maintain a 7-day learning streak.",
                unlocked = streakDays >= 7,
                progressLabel = "${streakDays.coerceAtMost(7)}/7 days",
            ),
            BadgeStatus(
                id = "lab_explorer",
                title = "Lab Explorer",
                description = "Complete 10 practice questions.",
                unlocked = practiceTotal >= 10,
                progressLabel = "${practiceTotal.coerceAtMost(10)}/10 items",
            ),
            BadgeStatus(
                id = "quiz_ace",
                title = "Sharp Accuracy",
                description = "Reach 80%+ accuracy across 5+ attempts.",
                unlocked = practiceTotal >= 5 && acc >= 80,
                progressLabel = if (practiceTotal < 5) "$practiceTotal/5 attempts" else "$acc% accuracy",
            ),
            BadgeStatus(
                id = "note_taker",
                title = "Active Recall",
                description = "Write 3 personal study notes.",
                unlocked = notesCount >= 3,
                progressLabel = "${notesCount.coerceAtMost(3)}/3 notes",
            ),
            BadgeStatus(
                id = "career_builder",
                title = "Pathfinder",
                description = "Follow at least one career roadmap.",
                unlocked = careersEnrolled >= 1,
                progressLabel = "${careersEnrolled.coerceAtMost(1)}/1 roadmap",
            ),
            BadgeStatus(
                id = "curious_mind",
                title = "Curious Mind",
                description = "Ask the AI Personal Teacher 3 questions.",
                unlocked = tutorQuestions >= 3,
                progressLabel = "${tutorQuestions.coerceAtMost(3)}/3 prompts",
            ),
            BadgeStatus(
                id = "hour_club",
                title = "Deep Focus",
                description = "Log 60 minutes of focused study.",
                unlocked = totalMinutes >= 60,
                progressLabel = "${totalMinutes.coerceAtMost(60)}/60 min",
            ),
        )
    }
}
