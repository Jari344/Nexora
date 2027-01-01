package com.nexora.learning

import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonContentBuilder
import com.nexora.learning.core.engine.LessonJourneyEngine
import com.nexora.learning.core.engine.LessonQuizGrader
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.engine.LessonStage
import com.nexora.learning.data.model.Chapter
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.QuizQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonJourneyEngineTest {

    private fun sampleLesson(id: String = "l1") = Lesson(
        id = id,
        title = "Gradient Descent",
        durationMin = 15,
        summary = "Iteratively minimize error by stepping opposite the slope.",
        introduction = "Intro text.",
        whyItMatters = "Powers training across ML.",
        prerequisites = listOf("Basic derivatives"),
        explanation = "Compute slope and update weight w = w - lr * grad.\n\nLearning rate sets step size.",
        eli5 = "Walk downhill in the fog one measured step at a time.",
        exampleTitle = "One Gradient Step",
        exampleBody = "w = 3.0 - 0.1 * 4.0 = 2.6",
        exampleWalkthrough = listOf("Measure slope", "Multiply by lr", "Subtract from w"),
        keyConcepts = listOf("Loss function", "Gradient", "Learning rate"),
        realWorldApps = listOf("Training neural networks"),
        misconceptions = listOf("A higher learning rate always trains faster and better."),
        revisionNotes = listOf("Monitor validation loss alongside training loss."),
        knowledgeChecks = listOf(
            QuizQuestion(
                id = "kc1",
                prompt = "What happens when learning rate is far too high?",
                options = listOf("Instant optimum", "Overshoots and diverges", "Zero gradient", "Smaller dataset"),
                correctIndex = 1,
                explanation = "Steps leap past the minimum.",
                hint = "Think giant leaps across a canyon.",
            ),
        ),
    )

    private fun sampleCourse(lesson: Lesson = sampleLesson()) = Course(
        id = "ml",
        categoryId = "AI",
        categoryTitle = "Artificial Intelligence",
        title = "Machine Learning",
        shortDescription = "Core ML.",
        introduction = "Intro.",
        difficulty = "Intermediate",
        estimatedHours = 12,
        prerequisites = listOf("Algebra"),
        objectives = listOf("Optimize models"),
        skills = listOf("Gradient Descent"),
        chapters = listOf(Chapter("ch1", "Optimization", "Loss surfaces", listOf(lesson))),
    )

    @Test
    fun enforcesStrictSequentialStageLocking() {
        // Fresh lesson: only LEARN accessible
        assertEquals(LessonStage.LEARN, LessonJourneyEngine.highestUnlockedStage(null))
        assertTrue(LessonJourneyEngine.canAccessStage(LessonStage.LEARN, null))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.PRACTICE, null))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.QUESTIONS, null))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.DOUBTS, null))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.COMPLETED, null))
        assertNotNull(LessonJourneyEngine.lockReason(LessonStage.PRACTICE, null))

        // After LEARN: PRACTICE unlocks, QUESTIONS stays locked
        val afterLearn = LessonProgressEntity("l1", "ml", learnCompleted = true, currentStage = "PRACTICE")
        assertEquals(LessonStage.PRACTICE, LessonJourneyEngine.highestUnlockedStage(afterLearn))
        assertTrue(LessonJourneyEngine.canAccessStage(LessonStage.LEARN, afterLearn))
        assertTrue(LessonJourneyEngine.canAccessStage(LessonStage.PRACTICE, afterLearn))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.QUESTIONS, afterLearn))

        // After PRACTICE: QUESTIONS unlocks
        val afterPractice = afterLearn.copy(practiceCompleted = true, currentStage = "QUESTIONS")
        assertEquals(LessonStage.QUESTIONS, LessonJourneyEngine.highestUnlockedStage(afterPractice))
        assertTrue(LessonJourneyEngine.canAccessStage(LessonStage.QUESTIONS, afterPractice))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.DOUBTS, afterPractice))

        // After QUESTIONS: DOUBTS unlocks
        val afterQuestions = afterPractice.copy(questionsCompleted = true, currentStage = "DOUBTS")
        assertEquals(LessonStage.DOUBTS, LessonJourneyEngine.highestUnlockedStage(afterQuestions))
        assertTrue(LessonJourneyEngine.canAccessStage(LessonStage.DOUBTS, afterQuestions))
        assertFalse(LessonJourneyEngine.canAccessStage(LessonStage.COMPLETED, afterQuestions))

        // Completed: all stages accessible & revisiting never loses completion
        val done = afterQuestions.copy(doubtsCompleted = true, completed = true, currentStage = "COMPLETED")
        assertEquals(LessonStage.COMPLETED, LessonJourneyEngine.highestUnlockedStage(done))
        LessonStage.entries.forEach { stage ->
            assertTrue(LessonJourneyEngine.canAccessStage(stage, done))
            assertTrue(LessonJourneyEngine.isStageCompleted(stage, done))
            assertNull(LessonJourneyEngine.lockReason(stage, done))
        }
    }

    @Test
    fun monotonicMergeNeverResetsCompletedStages() {
        val local = LessonProgressEntity(
            lessonId = "l1",
            courseId = "ml",
            learnCompleted = true,
            practiceCompleted = true,
            practiceBestScore = 100,
            questionsCompleted = true,
            questionsBestScore = 88,
            currentStage = "DOUBTS",
            updatedAtMs = 100L,
        )
        val staleRemote = LessonProgressEntity(
            lessonId = "l1",
            courseId = "ml",
            learnCompleted = true,
            practiceCompleted = false,
            practiceBestScore = 30,
            questionsCompleted = false,
            questionsBestScore = 40,
            currentStage = "LEARN",
            updatedAtMs = 200L,
        )
        val merged = LessonJourneyEngine.mergeProgressMonotonic(local, staleRemote)
        assertTrue(merged.learnCompleted)
        assertTrue(merged.practiceCompleted)
        assertTrue(merged.questionsCompleted)
        assertEquals(100, merged.practiceBestScore)
        assertEquals(88, merged.questionsBestScore)
        assertEquals("DOUBTS", merged.currentStage)
    }

    @Test
    fun sequentialLessonUnlockingInsideCourse() {
        val ordered = listOf("l1", "l2", "l3")
        val emptyMap = emptyMap<String, LessonProgressEntity>()
        assertTrue(LessonJourneyEngine.isLessonUnlockedInCourse(0, ordered, emptyMap))
        assertFalse(LessonJourneyEngine.isLessonUnlockedInCourse(1, ordered, emptyMap))
        assertFalse(LessonJourneyEngine.isLessonUnlockedInCourse(2, ordered, emptyMap))

        val afterL1 = mapOf("l1" to LessonProgressEntity("l1", "ml", completed = true))
        assertTrue(LessonJourneyEngine.isLessonUnlockedInCourse(1, ordered, afterL1))
        assertFalse(LessonJourneyEngine.isLessonUnlockedInCourse(2, ordered, afterL1))

        // Existing in-progress lesson stays unlocked non-destructively
        val partialL3 = afterL1 + ("l3" to LessonProgressEntity("l3", "ml", learnCompleted = true))
        assertTrue(LessonJourneyEngine.isLessonUnlockedInCourse(2, ordered, partialL3))
    }

    @Test
    fun buildsDifficultyAdaptedLearnAndProgressivePracticeAndAll4QuestionTypes() {
        val lesson = sampleLesson()
        val course = sampleCourse(lesson)

        val beginner = LessonContentBuilder.buildLearnSections(lesson, LearningDifficulty.BEGINNER)
        assertTrue(beginner.sections.size >= 4)
        assertTrue(beginner.sections.any { it.body.contains("downhill in the fog") })

        val practice = LessonContentBuilder.buildPracticeSet(course, lesson, emptyList())
        assertEquals(3, practice.items.size)
        assertEquals("Easy", practice.items[0].difficulty)
        assertEquals("Medium", practice.items[1].difficulty)
        assertEquals("Hard", practice.items[2].difficulty)

        val quiz = LessonContentBuilder.buildQuestionSet(course, lesson, emptyList())
        val types = quiz.items.map { it.type }.toSet()
        assertTrue("MCQ missing", "MCQ" in types)
        assertTrue("MULTI_SELECT missing", "MULTI_SELECT" in types)
        assertTrue("TRUE_FALSE missing", "TRUE_FALSE" in types)
        assertTrue("SHORT_ANSWER missing", "SHORT_ANSWER" in types)
    }

    @Test
    fun gradesMultiSelectTrueFalseAndShortAnswerProperly() {
        val ms = LessonQuizItem(
            id = "ms1",
            type = "MULTI_SELECT",
            prompt = "Pick both",
            options = listOf("A", "B", "C"),
            correctIndices = listOf(0, 2),
            explanation = "A and C.",
        )
        assertTrue(LessonQuizGrader.gradeQuizItem(ms, setOf(0, 2), "").correct)
        assertFalse(LessonQuizGrader.gradeQuizItem(ms, setOf(0), "").correct)
        assertEquals(50, LessonQuizGrader.gradeQuizItem(ms, setOf(0), "").scorePercent)

        val tf = LessonQuizItem(
            id = "tf1",
            type = "TRUE_FALSE",
            prompt = "Is it true?",
            options = listOf("True", "False"),
            correctIndices = listOf(1),
            explanation = "It is false.",
        )
        assertTrue(LessonQuizGrader.gradeQuizItem(tf, setOf(1), "").correct)
        assertFalse(LessonQuizGrader.gradeQuizItem(tf, setOf(0), "").correct)

        val sa = LessonQuizItem(
            id = "sa1",
            type = "SHORT_ANSWER",
            prompt = "Explain gradient descent",
            keywords = listOf("loss", "slope", "learning"),
            explanation = "Steps opposite slope.",
        )
        assertTrue(LessonQuizGrader.gradeQuizItem(sa, emptySet(), "We lower the loss using slope and learning rate.").correct)
        assertFalse(LessonQuizGrader.gradeQuizItem(sa, emptySet(), "idk").correct)
    }

    @Test
    fun computesLessonXpDeterministically() {
        assertEquals(170, LessonJourneyEngine.computeLessonXp(3, 3, 8, 8, 1))
        assertEquals(160, LessonJourneyEngine.computeLessonXp(3, 3, 8, 8, 0))
    }
}
