package com.nexora.learning

import com.nexora.learning.core.engine.LessonPracticeItem
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.network.CourseBlueprintChapterDto
import com.nexora.learning.core.network.CourseBlueprintDto
import com.nexora.learning.core.network.CourseBlueprintLessonDto
import com.nexora.learning.core.security.PasswordHasher
import com.nexora.learning.data.repository.AiCourseValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Nexora2CoreTest {

    @Test
    fun passwordHasherCreatesSaltedPbkdf2HashesAndVerifiesCorrectly() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("Nexora#2027", salt)
        assertFalse(hash.contains("Nexora"))
        assertTrue(PasswordHasher.verifyPassword("Nexora#2027", salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPass!", salt, hash))

        assertNotNull(PasswordHasher.validateEmail("bad-email"))
        assertNull(PasswordHasher.validateEmail("student@nexora.dev"))
        assertNotNull(PasswordHasher.validatePassword("123"))
        assertNull(PasswordHasher.validatePassword("strongpass"))
    }

    @Test
    fun aiCourseValidatorRejectsMalformedBlueprintsAndSanitizesContent() {
        assertNotNull(AiCourseValidator.validateBlueprint(CourseBlueprintDto(title = "")))
        assertNotNull(AiCourseValidator.validateBlueprint(CourseBlueprintDto(title = "Python", chapters = emptyList())))
        assertNotNull(
            AiCourseValidator.validateBlueprint(
                CourseBlueprintDto(title = "Python", chapters = listOf(CourseBlueprintChapterDto("Ch 1", "", emptyList()))),
            ),
        )
        assertNull(
            AiCourseValidator.validateBlueprint(
                CourseBlueprintDto(
                    title = "Python Programming",
                    chapters = listOf(
                        CourseBlueprintChapterDto(
                            "Basics",
                            "Foundations",
                            listOf(CourseBlueprintLessonDto("Variables", 15, "Store values")),
                        ),
                    ),
                ),
            ),
        )

        assertEquals("python programming", AiCourseValidator.normalizeTopic("  Python: Programming!  "))
        assertEquals("AI", AiCourseValidator.mapCategoryId("Machine Learning & LLMs").first)
        assertEquals("TECHNOLOGY", AiCourseValidator.mapCategoryId("Web Development").first)

        val practice = AiCourseValidator.sanitizePractice(
            listOf(LessonPracticeItem("x", "Beginner", "MCQ", "Pick 1", listOf("A", "B"), 99)),
            "l1",
        )
        assertEquals(1, practice.size)
        assertEquals("Easy", practice[0].difficulty)
        assertEquals(1, practice[0].correctIndex)
        assertTrue(practice[0].isAiGenerated)

        val questions = AiCourseValidator.sanitizeQuestions(
            listOf(
                LessonQuizItem("q", "TRUE_FALSE", "Sky is blue", listOf("Yes", "No"), listOf(0)),
                LessonQuizItem("q2", "MULTI_SELECT", "Pick two", listOf("A", "B", "C"), listOf(0, 2, 99)),
            ),
            "l1",
        )
        assertEquals(listOf("True", "False"), questions[0].options)
        assertEquals(listOf(0, 2), questions[1].correctIndices)
    }
}
