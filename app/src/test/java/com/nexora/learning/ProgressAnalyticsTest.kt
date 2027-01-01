package com.nexora.learning

import com.nexora.learning.core.engine.ProgressAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgressAnalyticsTest {

    @Test
    fun computesCurrentAndLongestStreaks() {
        val today = LocalDate.of(2026, 12, 31)
        val dates = setOf("2026-12-31", "2026-12-30", "2026-12-29", "2026-12-20", "2026-12-19")
        assertEquals(3, ProgressAnalytics.computeStreak(dates, today))
        assertEquals(3, ProgressAnalytics.computeLongestStreak(dates))

        // Keeps streak alive when today not yet studied
        val yesterdayOnly = setOf("2026-12-30", "2026-12-29")
        assertEquals(2, ProgressAnalytics.computeStreak(yesterdayOnly, today))

        // Broken streak returns 0
        assertEquals(0, ProgressAnalytics.computeStreak(setOf("2026-12-25"), today))
    }

    @Test
    fun computesBadgesFromRealCountsOnly() {
        val zero = ProgressAnalytics.computeBadges(0, 0, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(zero.none { it.unlocked })

        val progressed = ProgressAnalytics.computeBadges(1, 0, 3, 6, 5, 3, 1, 65, 3)
        assertTrue(progressed.first { it.id == "first_lesson" }.unlocked)
        assertTrue(progressed.first { it.id == "streak_3" }.unlocked)
        assertTrue(progressed.first { it.id == "quiz_ace" }.unlocked)
        assertFalse(progressed.first { it.id == "course_finisher" }.unlocked)
    }

    @Test
    fun formatsDurationsAndAccuracy() {
        assertEquals("0m", ProgressAnalytics.formatDuration(0))
        assertEquals("45m", ProgressAnalytics.formatDuration(2700))
        assertEquals("2h", ProgressAnalytics.formatDuration(7200))
        assertEquals("1h 30m", ProgressAnalytics.formatDuration(5400))
        assertEquals(80, ProgressAnalytics.accuracyPercent(4, 5))
        assertEquals(0, ProgressAnalytics.accuracyPercent(0, 0))
    }

    @Test
    fun computesXpAndLevelsFromRealActivity() {
        val xp = ProgressAnalytics.computeXp(completedLessons = 2, correctPractice = 4, assessmentsPassed = 1, flashcardsReviewed = 2, codingProjects = 1)
        assertEquals(410, xp)
        assertEquals(2, ProgressAnalytics.computeLevel(xp))
        assertEquals(0, ProgressAnalytics.computeXp(0, 0, 0, 0, 0))
    }
}
