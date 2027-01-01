package com.nexora.learning

import com.nexora.learning.core.database.CourseEnrollmentEntity
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.database.PracticeAttemptEntity
import com.nexora.learning.core.database.UserProfileEntity
import com.nexora.learning.core.engine.LearningMemoryBuilder
import com.nexora.learning.core.voice.VoiceController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningMemoryAndVoiceTest {

    @Test
    fun buildsCompactWeakTopicMemoryFromRealAttempts() {
        val mem = LearningMemoryBuilder.build(
            profile = UserProfileEntity(name = "Asha", level = "Intermediate", interestsCsv = "AI,TECHNOLOGY"),
            enrollments = listOf(CourseEnrollmentEntity("llms", 100L)),
            lessonProgress = listOf(LessonProgressEntity("py-1-1", "python", true)),
            practiceAttempts = listOf(
                PracticeAttemptEntity(1, "q1", "transformers", "MCQ", "Intermediate", false, 1, "A", 100L),
                PracticeAttemptEntity(2, "q2", "transformers", "MCQ", "Intermediate", false, 0, "B", 200L),
                PracticeAttemptEntity(3, "q3", "python", "MCQ", "Beginner", true, 0, "C", 300L),
            ),
            courseTitles = mapOf("llms" to "LLMs", "transformers" to "Transformers", "python" to "Python"),
            lessonTitles = mapOf("py-1-1" to "Variables & Types"),
        )
        assertEquals("Intermediate", mem.level)
        assertEquals(33, mem.quizAccuracy)
        assertTrue(mem.weakTopics.any { it.contains("Transformers") })
        assertTrue(mem.completedLessons.contains("Variables & Types"))
    }

    @Test
    fun splitsLessonTextIntoCleanSentencesForNarration() {
        val raw = "First sentence is here. Second has **bold** text!\n\n```python\nx=1\n```\n\nFinal point."
        val parts = VoiceController.splitIntoSentences(raw)
        assertTrue(parts.size >= 3)
        assertTrue(parts.none { it.contains("**") })
    }
}
