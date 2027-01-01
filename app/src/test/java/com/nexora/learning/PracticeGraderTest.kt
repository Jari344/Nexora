package com.nexora.learning

import com.nexora.learning.core.engine.PracticeGrader
import com.nexora.learning.data.model.PracticeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeGraderTest {

    @Test
    fun gradesMcqAndTrueFalse() {
        val item = PracticeItem(
            id = "q1", subjectId = "python", subjectTitle = "Python", type = "MCQ",
            difficulty = "Beginner", prompt = "2+2?", options = listOf("3", "4"),
            correctIndex = 1, explanation = "Basic math.",
        )
        assertTrue(PracticeGrader.gradeItem(item, "", 1).correct)
        assertFalse(PracticeGrader.gradeItem(item, "", 0).correct)
    }

    @Test
    fun gradesFillBlankNormalized() {
        val item = PracticeItem(
            id = "q2", subjectId = "rag", subjectTitle = "RAG", type = "FILL_BLANK",
            difficulty = "Intermediate", prompt = "____", acceptedAnswers = listOf("Embedding", "embeddings"),
            explanation = "Vector representation.",
        )
        assertTrue(PracticeGrader.gradeItem(item, "  EMBEDDING! ").correct)
        assertFalse(PracticeGrader.gradeItem(item, "token").correct)
    }

    @Test
    fun gradesNumericMathAndPhysicsWithinTolerance() {
        val phy = PracticeItem(
            id = "q3", subjectId = "physics", subjectTitle = "Physics", type = "PHYSICS",
            difficulty = "Beginner", prompt = "F = m a", numericAnswer = 10.0, tolerance = 0.05,
            unit = "N", explanation = "4 * 2.5 = 10 N.",
        )
        assertTrue(PracticeGrader.gradeItem(phy, "10.02 N").correct)
        assertTrue(PracticeGrader.gradeItem(phy, "10").correct)
        assertFalse(PracticeGrader.gradeItem(phy, "12.5").correct)
        assertEquals(0, PracticeGrader.gradeItem(phy, "not-a-number").scorePercent)
    }

    @Test
    fun gradesShortAnswerByKeywords() {
        val sa = PracticeItem(
            id = "q4", subjectId = "business", subjectTitle = "Business", type = "SHORT_ANSWER",
            difficulty = "Intermediate", prompt = "Explain LTV",
            keywords = listOf("cost", "profit", "margin", "revenue"),
            explanation = "Use gross margin.",
        )
        val pass = PracticeGrader.gradeItem(sa, "Revenue ignores variable cost so use gross profit margin.")
        assertTrue(pass.correct)
        val fail = PracticeGrader.gradeItem(sa, "It sounds better.")
        assertFalse(fail.correct)
    }
}
