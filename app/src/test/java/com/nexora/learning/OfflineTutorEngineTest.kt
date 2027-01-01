package com.nexora.learning

import com.nexora.learning.core.engine.OfflineTutorEngine
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.QuizQuestion
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTutorEngineTest {

    private val lesson = Lesson(
        id = "l1",
        title = "Self-Attention",
        durationMin = 15,
        summary = "Weigh token relevance with Q, K, and V.",
        explanation = "Self-attention maps queries against keys to blend values.",
        eli5 = "Like looking up library books by spine labels.",
        exampleTitle = "Scaled Dot Product",
        exampleBody = "softmax(Q @ K^T / sqrt(d_k)) @ V",
        keyConcepts = listOf("Query", "Key", "Value"),
        realWorldApps = listOf("LLMs"),
        revisionNotes = listOf("Add positional encoding."),
        knowledgeChecks = listOf(
            QuizQuestion("q1", "Why scale?", listOf("A", "B"), 1, "Prevents saturation.", "Think variance."),
        ),
    )

    @Test
    fun honorsEli5AndHintWithoutSpoilers() {
        val eli5Reply = OfflineTutorEngine.respond("explain", "eli5", "Beginner", true, null, lesson)
        assertTrue(eli5Reply.contains("Offline Coach"))
        assertTrue(eli5Reply.contains("library books"))

        val hintReply = OfflineTutorEngine.respond("stuck", "hint", "Beginner", false, null, lesson)
        assertTrue(hintReply.contains("Think variance."))
        assertTrue(!hintReply.contains("Prevents saturation."))
    }

    @Test
    fun generatesRevisionSummaryAndQuiz() {
        val summary = OfflineTutorEngine.respond("recap", "summary", "Intermediate", false, null, lesson)
        assertTrue(summary.contains("Add positional encoding."))

        val quiz = OfflineTutorEngine.respond("quiz", "quiz", "Beginner", false, null, lesson)
        assertTrue(quiz.contains("Why scale?"))
    }
}
