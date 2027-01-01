package com.nexora.learning.core.engine

import androidx.compose.runtime.Immutable
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.DiagramSpec
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.PracticeItem
import com.nexora.learning.data.model.QuizQuestion
import com.nexora.learning.data.model.SimulationSpec
import kotlinx.serialization.Serializable

/**
 * Exact five-stage sequential learning flow enforced on every lesson.
 */
enum class LessonStage(val stepNumber: Int, val label: String, val shortLabel: String) {
    LEARN(1, "Learn", "Learn"),
    PRACTICE(2, "Practice", "Practice"),
    QUESTIONS(3, "Questions", "Questions"),
    DOUBTS(4, "Doubt Solving", "Doubts"),
    COMPLETED(5, "Completed", "Done");

    companion object {
        fun fromName(raw: String?): LessonStage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEARN
    }
}

enum class LearningDifficulty(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced");

    companion object {
        fun fromLabel(raw: String?): LearningDifficulty =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: BEGINNER
    }
}

@Immutable
@Serializable
data class LearnSection(
    val id: String,
    val title: String,
    val body: String,
    val kind: String = "CONCEPT", // OVERVIEW, CONCEPT, EXAMPLE, VISUAL, TAKEAWAYS
    val bullets: List<String> = emptyList(),
    val codeSnippet: String = "",
    val walkthroughSteps: List<String> = emptyList(),
    val includeVisuals: Boolean = false,
)

@Immutable
@Serializable
data class GeneratedLearnPayload(
    val sections: List<LearnSection> = emptyList(),
    val source: String = "curriculum", // "gemini", "backend", "curriculum"
    val model: String = "",
)

@Immutable
@Serializable
data class LessonPracticeItem(
    val id: String,
    val difficulty: String = "Easy", // Easy, Medium, Hard
    val type: String = "MCQ", // MCQ, FILL_BLANK, SHORT_ANSWER
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val acceptedAnswers: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val hint: String = "",
    val explanation: String = "",
    val solutionSteps: List<String> = emptyList(),
    val isAiGenerated: Boolean = false,
)

@Immutable
@Serializable
data class GeneratedPracticePayload(
    val items: List<LessonPracticeItem> = emptyList(),
    val source: String = "curriculum",
    val model: String = "",
)

@Immutable
@Serializable
data class LessonQuizItem(
    val id: String,
    val type: String = "MCQ", // MCQ, MULTI_SELECT, TRUE_FALSE, SHORT_ANSWER
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndices: List<Int> = emptyList(), // single index for MCQ / TRUE_FALSE, multiple for MULTI_SELECT
    val acceptedAnswers: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val hint: String = "",
    val explanation: String = "",
    val isAiGenerated: Boolean = false,
)

@Immutable
@Serializable
data class GeneratedQuizPayload(
    val items: List<LessonQuizItem> = emptyList(),
    val source: String = "curriculum",
    val model: String = "",
)

@Immutable
data class QuizEvalResult(
    val correct: Boolean,
    val scorePercent: Int,
    val feedback: String,
    val gradedByAi: Boolean = false,
)

/**
 * Pure state machine enforcing strict sequential stage unlocking and non-destructive persistence.
 */
object LessonJourneyEngine {

    fun highestUnlockedStage(progress: LessonProgressEntity?): LessonStage {
        if (progress == null) return LessonStage.LEARN
        if (progress.completed || (progress.learnCompleted && progress.practiceCompleted && progress.questionsCompleted && progress.doubtsCompleted)) {
            return LessonStage.COMPLETED
        }
        if (progress.learnCompleted && progress.practiceCompleted && progress.questionsCompleted) {
            return LessonStage.DOUBTS
        }
        if (progress.learnCompleted && progress.practiceCompleted) {
            return LessonStage.QUESTIONS
        }
        if (progress.learnCompleted) {
            return LessonStage.PRACTICE
        }
        return LessonStage.LEARN
    }

    fun isStageCompleted(stage: LessonStage, progress: LessonProgressEntity?): Boolean {
        if (progress == null) return false
        return when (stage) {
            LessonStage.LEARN -> progress.learnCompleted || progress.completed
            LessonStage.PRACTICE -> progress.practiceCompleted || progress.completed
            LessonStage.QUESTIONS -> progress.questionsCompleted || progress.completed
            LessonStage.DOUBTS -> progress.doubtsCompleted || progress.completed
            LessonStage.COMPLETED -> progress.completed
        }
    }

    fun canAccessStage(stage: LessonStage, progress: LessonProgressEntity?): Boolean =
        stage.ordinal <= highestUnlockedStage(progress).ordinal

    fun lockReason(stage: LessonStage, progress: LessonProgressEntity?): String? {
        if (canAccessStage(stage, progress)) return null
        return when (stage) {
            LessonStage.LEARN -> null
            LessonStage.PRACTICE -> "Complete Learning first to unlock Practice."
            LessonStage.QUESTIONS ->
                if (progress?.learnCompleted != true) "Complete Learning and Practice first to unlock Questions."
                else "Complete Practice first to unlock Questions."
            LessonStage.DOUBTS -> "Complete Questions first to unlock Doubt Solving."
            LessonStage.COMPLETED -> "Finish Doubt Solving to complete this lesson."
        }
    }

    fun resolveInitialStage(progress: LessonProgressEntity?): LessonStage {
        if (progress == null) return LessonStage.LEARN
        if (progress.completed) return LessonStage.COMPLETED
        val saved = LessonStage.fromName(progress.currentStage)
        return if (canAccessStage(saved, progress)) saved else highestUnlockedStage(progress)
    }

    /**
     * Checks whether a lesson inside a course is unlocked sequentially.
     * Lesson 1 is always unlocked. Any subsequent lesson unlocks once the previous lesson
     * is completed OR if the learner already has saved progress on it (non-destructive).
     */
    fun isLessonUnlockedInCourse(
        lessonIndex: Int,
        orderedLessonIds: List<String>,
        progressByLessonId: Map<String, LessonProgressEntity>,
    ): Boolean {
        if (lessonIndex <= 0) return true
        val currentId = orderedLessonIds.getOrNull(lessonIndex) ?: return false
        val current = progressByLessonId[currentId]
        if (current != null && (current.completed || current.learnCompleted || current.practiceCompleted || current.questionsCompleted || current.doubtsCompleted)) {
            return true
        }
        val prevId = orderedLessonIds.getOrNull(lessonIndex - 1) ?: return true
        val prev = progressByLessonId[prevId]
        return prev?.completed == true
    }

    /**
     * Computes deterministic XP earned from completing a lesson's five-stage journey.
     */
    fun computeLessonXp(
        practiceCorrect: Int,
        practiceTotal: Int,
        questionsCorrect: Int,
        questionsTotal: Int,
        doubtsCount: Int,
    ): Int {
        val base = 100
        val practiceBonus = if (practiceTotal > 0) ((practiceCorrect.toFloat() / practiceTotal) * 20).toInt() else 10
        val quizBonus = if (questionsTotal > 0) ((questionsCorrect.toFloat() / questionsTotal) * 40).toInt() else 20
        val doubtBonus = if (doubtsCount > 0) 10 else 0
        return base + practiceBonus + quizBonus + doubtBonus
    }

    /**
     * Monotonic merge ensuring completed stages and high scores are NEVER downgraded by sync.
     */
    fun mergeProgressMonotonic(
        local: LessonProgressEntity?,
        remote: LessonProgressEntity,
    ): LessonProgressEntity {
        if (local == null) return remote
        val learnDone = local.learnCompleted || remote.learnCompleted || local.completed || remote.completed
        val practiceDone = local.practiceCompleted || remote.practiceCompleted || local.completed || remote.completed
        val questionsDone = local.questionsCompleted || remote.questionsCompleted || local.completed || remote.completed
        val doubtsDone = local.doubtsCompleted || remote.doubtsCompleted || local.completed || remote.completed
        val allDone = local.completed || remote.completed || (learnDone && practiceDone && questionsDone && doubtsDone)
        val merged = local.copy(
            completed = allDone,
            completedAtMs = listOfNotNull(local.completedAtMs, remote.completedAtMs).minOrNull(),
            bestCheckScore = maxOf(local.bestCheckScore, remote.bestCheckScore, local.questionsBestScore, remote.questionsBestScore),
            timeSpentSec = maxOf(local.timeSpentSec, remote.timeSpentSec),
            learnCompleted = learnDone,
            learnCompletedAtMs = listOfNotNull(local.learnCompletedAtMs, remote.learnCompletedAtMs).minOrNull(),
            learnSectionIndex = maxOf(local.learnSectionIndex, remote.learnSectionIndex),
            difficultyLevel = if (local.updatedAtMs >= remote.updatedAtMs) local.difficultyLevel else remote.difficultyLevel,
            practiceCompleted = practiceDone,
            practiceCompletedAtMs = listOfNotNull(local.practiceCompletedAtMs, remote.practiceCompletedAtMs).minOrNull(),
            practiceAnswered = maxOf(local.practiceAnswered, remote.practiceAnswered),
            practiceCorrect = maxOf(local.practiceCorrect, remote.practiceCorrect),
            practiceBestScore = maxOf(local.practiceBestScore, remote.practiceBestScore),
            questionsCompleted = questionsDone,
            questionsCompletedAtMs = listOfNotNull(local.questionsCompletedAtMs, remote.questionsCompletedAtMs).minOrNull(),
            questionsCorrect = maxOf(local.questionsCorrect, remote.questionsCorrect),
            questionsTotal = maxOf(local.questionsTotal, remote.questionsTotal),
            questionsBestScore = maxOf(local.questionsBestScore, remote.questionsBestScore),
            doubtsCompleted = doubtsDone,
            doubtsCompletedAtMs = listOfNotNull(local.doubtsCompletedAtMs, remote.doubtsCompletedAtMs).minOrNull(),
            doubtsCount = maxOf(local.doubtsCount, remote.doubtsCount),
            xpAwarded = maxOf(local.xpAwarded, remote.xpAwarded),
            updatedAtMs = maxOf(local.updatedAtMs, remote.updatedAtMs),
        )
        val targetStage = highestUnlockedStage(merged)
        return merged.copy(currentStage = targetStage.name)
    }

    fun stageProgressRatio(progress: LessonProgressEntity?): Float {
        if (progress == null) return 0f
        if (progress.completed) return 1f
        var count = 0
        if (progress.learnCompleted) count++
        if (progress.practiceCompleted) count++
        if (progress.questionsCompleted) count++
        if (progress.doubtsCompleted) count++
        return count / 4f
    }
}

/**
 * Deterministic grading helper for Stage 2 & Stage 3 items (MCQ, MULTI_SELECT, TRUE_FALSE, SHORT_ANSWER, FILL_BLANK).
 */
object LessonQuizGrader {

    fun gradePracticeItem(
        item: LessonPracticeItem,
        selectedOption: Int,
        textInput: String,
    ): QuizEvalResult {
        return when (item.type.uppercase()) {
            "MCQ" -> {
                val ok = selectedOption == item.correctIndex
                QuizEvalResult(
                    correct = ok,
                    scorePercent = if (ok) 100 else 0,
                    feedback = if (ok) {
                        "Correct! ${item.explanation}"
                    } else {
                        val right = item.options.getOrNull(item.correctIndex) ?: ""
                        "Not quite. The best answer is \"$right\". ${item.explanation}".trim()
                    },
                )
            }
            "FILL_BLANK" -> {
                val norm = PracticeGrader.normalizeText(textInput)
                val ok = norm.isNotBlank() && item.acceptedAnswers.any { PracticeGrader.normalizeText(it) == norm }
                QuizEvalResult(
                    correct = ok,
                    scorePercent = if (ok) 100 else 0,
                    feedback = if (ok) {
                        "Exact match! ${item.explanation}"
                    } else {
                        "Expected \"${item.acceptedAnswers.firstOrNull().orEmpty()}\". ${item.explanation}"
                    },
                )
            }
            else -> gradeShortAnswer(textInput, item.acceptedAnswers, item.keywords, item.explanation)
        }
    }

    fun gradeQuizItem(
        item: LessonQuizItem,
        selectedIndices: Set<Int>,
        textInput: String,
    ): QuizEvalResult {
        return when (item.type.uppercase()) {
            "MCQ", "TRUE_FALSE" -> {
                val expected = item.correctIndices.firstOrNull() ?: 0
                val chosen = selectedIndices.firstOrNull() ?: -1
                val ok = chosen == expected
                val rightLabel = item.options.getOrNull(expected).orEmpty()
                QuizEvalResult(
                    correct = ok,
                    scorePercent = if (ok) 100 else 0,
                    feedback = if (ok) "Correct! ${item.explanation}" else "Incorrect — correct answer: \"$rightLabel\". ${item.explanation}".trim(),
                )
            }
            "MULTI_SELECT" -> {
                val expected = item.correctIndices.toSet()
                if (expected.isEmpty()) {
                    return QuizEvalResult(false, 0, item.explanation)
                }
                val exact = selectedIndices == expected
                val truePos = selectedIndices.intersect(expected).size
                val falsePos = selectedIndices.subtract(expected).size
                val partial = (((truePos - falsePos).coerceAtLeast(0).toFloat() / expected.size) * 100).toInt()
                val rightLabels = expected.sorted().mapNotNull { item.options.getOrNull(it) }.joinToString("; ")
                QuizEvalResult(
                    correct = exact,
                    scorePercent = if (exact) 100 else partial,
                    feedback = when {
                        exact -> "All correct selections matched! ${item.explanation}"
                        partial >= 50 -> "Partially right ($truePos/${expected.size} right, $falsePos extra). Full answer: $rightLabels. ${item.explanation}"
                        else -> "Not quite. Correct options: $rightLabels. ${item.explanation}"
                    },
                )
            }
            else -> gradeShortAnswer(textInput, item.acceptedAnswers, item.keywords, item.explanation)
        }
    }

    private fun gradeShortAnswer(
        textInput: String,
        acceptedAnswers: List<String>,
        keywords: List<String>,
        explanation: String,
    ): QuizEvalResult {
        val norm = PracticeGrader.normalizeText(textInput)
        if (norm.isBlank()) {
            return QuizEvalResult(false, 0, "Write a brief answer before submitting.")
        }
        if (acceptedAnswers.any { PracticeGrader.normalizeText(it) == norm }) {
            return QuizEvalResult(true, 100, "Strong answer! $explanation")
        }
        if (keywords.isEmpty()) {
            val ok = norm.split(" ").size >= 4
            return QuizEvalResult(
                correct = ok,
                scorePercent = if (ok) 80 else 40,
                feedback = if (ok) "Good explanation. Compare with: $explanation" else "Add a bit more detail connecting the core concept. $explanation",
            )
        }
        val matched = keywords.filter { kw -> norm.contains(PracticeGrader.normalizeText(kw)) }
        val missing = keywords.filterNot { it in matched }
        val pct = ((matched.size.toFloat() / keywords.size) * 100).toInt()
        val ok = pct >= 50 || matched.size >= 2
        return QuizEvalResult(
            correct = ok,
            scorePercent = pct.coerceAtLeast(if (ok) 65 else pct),
            feedback = if (ok) {
                "Solid answer (covered ${matched.size}/${keywords.size} key ideas). $explanation"
            } else {
                "Key ideas missing: ${missing.take(3).joinToString(", ")}. $explanation"
            },
        )
    }
}

/**
 * Builds structured, lesson-grounded content for all stages offline (and as a resilient fallback).
 */
object LessonContentBuilder {

    fun buildLearnSections(
        lesson: Lesson,
        difficulty: LearningDifficulty,
    ): GeneratedLearnPayload {
        val sections = mutableListOf<LearnSection>()

        val overviewBody = buildString {
            append(lesson.introduction.ifBlank { lesson.summary })
            if (lesson.whyItMatters.isNotBlank()) {
                append("\n\n**Why this matters:** ")
                append(lesson.whyItMatters)
            }
        }
        sections.add(
            LearnSection(
                id = "overview",
                title = "Overview & Goal",
                body = overviewBody,
                kind = "OVERVIEW",
                bullets = lesson.prerequisites.take(4).map { "Prerequisite: $it" },
            ),
        )

        val coreExplanation = when (difficulty) {
            LearningDifficulty.BEGINNER -> buildString {
                append("**Simple intuition:** ")
                append(lesson.eli5)
                append("\n\n")
                append(lesson.explanation.split("\n\n").firstOrNull().orEmpty())
            }
            LearningDifficulty.INTERMEDIATE -> lesson.explanation
            LearningDifficulty.ADVANCED -> buildString {
                append(lesson.explanation)
                if (lesson.practicalApplication.isNotBlank()) {
                    append("\n\n**Applied perspective:** ")
                    append(lesson.practicalApplication)
                }
            }
        }
        sections.add(
            LearnSection(
                id = "concepts",
                title = "Step-by-Step Concepts",
                body = coreExplanation,
                kind = "CONCEPT",
                bullets = lesson.keyConcepts.take(6),
            ),
        )

        sections.add(
            LearnSection(
                id = "example",
                title = "Worked Example: ${lesson.exampleTitle}",
                body = "Trace how the core idea works in a concrete scenario:",
                kind = "EXAMPLE",
                codeSnippet = lesson.exampleBody,
                walkthroughSteps = if (lesson.exampleWalkthrough.isNotEmpty()) {
                    lesson.exampleWalkthrough
                } else {
                    listOf(
                        "Identify the input, rule, or assumption stated in the example.",
                        "Apply ${lesson.keyConcepts.firstOrNull() ?: lesson.title} one step at a time.",
                        "Verify the outcome matches the lesson summary before moving on.",
                    )
                },
            ),
        )

        val hasVisual = lesson.diagram != null || lesson.simulation != null || lesson.codeTrace.isNotEmpty()
        if (hasVisual) {
            sections.add(
                LearnSection(
                    id = "visual",
                    title = "Visual & Interactive Model",
                    body = "Interact with the diagram or lab below to lock in your mental model before practicing.",
                    kind = "VISUAL",
                    includeVisuals = true,
                ),
            )
        }

        val takeawayBullets = buildList {
            addAll(lesson.revisionNotes.take(4))
            lesson.misconceptions.firstOrNull()?.let { add("Watch out: $it") }
            lesson.realWorldApps.firstOrNull()?.let { add("Real-world use: $it") }
        }
        sections.add(
            LearnSection(
                id = "takeaways",
                title = "Key Takeaways",
                body = if (difficulty == LearningDifficulty.ADVANCED && lesson.misconceptions.size > 1) {
                    "Review these essentials and common edge cases before starting Practice:\n\n" +
                        lesson.misconceptions.joinToString("\n") { "- $it" }
                } else {
                    "Review these core takeaways. Once clear, tap **Complete Learning** to unlock Practice."
                },
                kind = "TAKEAWAYS",
                bullets = takeawayBullets,
            ),
        )

        return GeneratedLearnPayload(sections = sections, source = "curriculum", model = "local-curriculum")
    }

    fun buildPracticeSet(
        course: Course,
        lesson: Lesson,
        practiceBank: List<PracticeItem>,
    ): GeneratedPracticePayload {
        val items = mutableListOf<LessonPracticeItem>()

        // 1. Warm-up (Easy) — lesson knowledge check if available, else concept recall MCQ
        val firstKc = lesson.knowledgeChecks.firstOrNull()
        if (firstKc != null && firstKc.options.size >= 2) {
            items.add(
                LessonPracticeItem(
                    id = "${lesson.id}-p-easy",
                    difficulty = "Easy",
                    type = "MCQ",
                    prompt = firstKc.prompt,
                    options = firstKc.options,
                    correctIndex = firstKc.correctIndex.coerceIn(0, firstKc.options.lastIndex),
                    hint = firstKc.hint.ifBlank { "Re-read the Step-by-Step Concepts section." },
                    explanation = firstKc.explanation,
                    solutionSteps = listOf("Check the core definition from ${lesson.title}.", firstKc.explanation),
                ),
            )
        } else {
            val coreConcept = lesson.keyConcepts.firstOrNull() ?: lesson.title
            items.add(
                LessonPracticeItem(
                    id = "${lesson.id}-p-easy",
                    difficulty = "Easy",
                    type = "MCQ",
                    prompt = "Which concept is central to \"${lesson.title}\"?",
                    options = listOf(
                        coreConcept,
                        "Skipping evaluation and relying on guesses",
                        "Ignoring prerequisites completely",
                        "Memorizing outputs without understanding",
                    ),
                    correctIndex = 0,
                    hint = "Recall the first bullet from Step-by-Step Concepts.",
                    explanation = "\"$coreConcept\" directly anchors ${lesson.title}: ${lesson.summary}",
                ),
            )
        }

        // 2. Application (Medium) — match subject practice bank or lesson key term fill-in
        val bankMatch = practiceBank.firstOrNull {
            it.subjectId == course.id && (it.type == "FILL_BLANK" || it.type == "MCQ") &&
                it.options.size != 1
        }
        val keyTerm = lesson.keyConcepts.firstOrNull()?.split("/")?.firstOrNull()?.trim().orEmpty()
        if (bankMatch != null && bankMatch.type == "FILL_BLANK" && bankMatch.acceptedAnswers.isNotEmpty()) {
            items.add(
                LessonPracticeItem(
                    id = "${lesson.id}-p-med",
                    difficulty = "Medium",
                    type = "FILL_BLANK",
                    prompt = bankMatch.prompt,
                    acceptedAnswers = bankMatch.acceptedAnswers,
                    hint = bankMatch.hints.firstOrNull().orEmpty().ifBlank { "Think of a core term in ${course.title}." },
                    explanation = bankMatch.explanation,
                    solutionSteps = bankMatch.solutionSteps,
                ),
            )
        } else if (keyTerm.length in 3..32 && !keyTerm.contains(" vs ")) {
            val hintWord = lesson.summary
            items.add(
                LessonPracticeItem(
                    id = "${lesson.id}-p-med",
                    difficulty = "Medium",
                    type = "FILL_BLANK",
                    prompt = "In \"${lesson.title}\", name the key concept we learned that connects directly to: \"$hintWord\"",
                    acceptedAnswers = listOf(keyTerm) + lesson.keyConcepts.map { it.trim() },
                    hint = "Starts with \"${keyTerm.take(2)}\" (${keyTerm.split(" ").size} word(s)).",
                    explanation = "A key focus of this lesson is **$keyTerm**. ${lesson.summary}",
                    solutionSteps = lesson.revisionNotes.take(2),
                ),
            )
        } else {
            val ex = lesson.practiceExercises.firstOrNull()
            val keywords = extractKeywords(lesson.keyConcepts + lesson.revisionNotes)
            items.add(
                LessonPracticeItem(
                    id = "${lesson.id}-p-med",
                    difficulty = "Medium",
                    type = "SHORT_ANSWER",
                    prompt = ex?.prompt ?: "Explain in 1–2 sentences how ${lesson.title} applies to ${lesson.exampleTitle}.",
                    keywords = keywords.take(4),
                    hint = ex?.hint.orEmpty().ifBlank { "Mention ${lesson.keyConcepts.take(2).joinToString(" and ")}." },
                    explanation = ex?.sampleSolution.orEmpty().ifBlank { lesson.revisionNotes.joinToString(" ") },
                    solutionSteps = lesson.exampleWalkthrough.ifEmpty { lesson.revisionNotes.take(3) },
                ),
            )
        }

        // 3. Synthesis (Hard) — guided short answer from the lesson exercise or real-world application
        val exHard = lesson.practiceExercises.lastOrNull()
        val hardKeywords = extractKeywords(lesson.keyConcepts + listOf(lesson.exampleTitle) + lesson.revisionNotes)
        items.add(
            LessonPracticeItem(
                id = "${lesson.id}-p-hard",
                difficulty = "Hard",
                type = "SHORT_ANSWER",
                prompt = exHard?.prompt
                    ?: "Apply **${lesson.title}** to a real situation (${lesson.realWorldApps.firstOrNull() ?: course.title}). What mistake should you avoid?",
                keywords = hardKeywords.take(5),
                hint = exHard?.hint.orEmpty().ifBlank { "Consider the misconception highlighted in Takeaways." },
                explanation = exHard?.sampleSolution.orEmpty().ifBlank {
                    lesson.misconceptions.firstOrNull().orEmpty() + " " + lesson.revisionNotes.firstOrNull().orEmpty()
                }.trim(),
                solutionSteps = listOfNotNull(
                    "Start from ${lesson.keyConcepts.firstOrNull() ?: lesson.title}.",
                    lesson.exampleWalkthrough.firstOrNull(),
                    lesson.revisionNotes.lastOrNull(),
                ),
            ),
        )

        return GeneratedPracticePayload(items = items, source = "curriculum", model = "local-curriculum")
    }

    /**
     * Builds 6 lesson-specific questions spanning ALL 4 required formats:
     * MCQ, MULTI_SELECT, TRUE_FALSE, and SHORT_ANSWER.
     */
    fun buildQuestionSet(
        course: Course,
        lesson: Lesson,
        practiceBank: List<PracticeItem>,
    ): GeneratedQuizPayload {
        val out = mutableListOf<LessonQuizItem>()
        var qNum = 1

        // Include lesson's own knowledge checks as MCQ
        lesson.knowledgeChecks.forEach { kc ->
            if (kc.options.size >= 2) {
                out.add(
                    LessonQuizItem(
                        id = "${lesson.id}-q-${qNum++}",
                        type = "MCQ",
                        prompt = kc.prompt,
                        options = kc.options,
                        correctIndices = listOf(kc.correctIndex.coerceIn(0, kc.options.lastIndex)),
                        hint = kc.hint,
                        explanation = kc.explanation,
                    ),
                )
            }
        }

        // Ensure at least 2 MCQ items by pulling from lesson summary / concepts
        if (out.count { it.type == "MCQ" } < 2) {
            val realApp = lesson.realWorldApps.firstOrNull() ?: course.skills.firstOrNull() ?: "solving practical problems in ${course.title}"
            out.add(
                LessonQuizItem(
                    id = "${lesson.id}-q-${qNum++}",
                    type = "MCQ",
                    prompt = "Where is \"${lesson.title}\" directly applied in practice?",
                    options = listOf(
                        realApp,
                        "Unrelated manual bookkeeping without models",
                        "Disabling validation checks entirely",
                        "Random guesswork without evidence",
                    ),
                    correctIndices = listOf(0),
                    hint = "Think back to the real-world example in Takeaways.",
                    explanation = "${lesson.title} supports real-world tasks such as $realApp.",
                ),
            )
        }

        // Add MULTI_SELECT covering key concepts vs distractors
        val trueConcepts = lesson.keyConcepts.take(2).ifEmpty { listOf(lesson.title) }
        val distractor1 = "Skipping verification and testing altogether"
        val distractor2 = lesson.misconceptions.firstOrNull()
            ?.take(80)
            ?.let { "Assuming this is always true: ${it.removeSuffix(".")}" }
            ?: "Memorizing surface phrasing instead of core assumptions"
        val msOptions = buildList {
            add(trueConcepts[0])
            add(distractor1)
            if (trueConcepts.size > 1) add(trueConcepts[1])
            add(distractor2)
        }
        val msCorrect = buildList {
            add(0)
            if (trueConcepts.size > 1) add(2)
        }
        out.add(
            LessonQuizItem(
                id = "${lesson.id}-q-${qNum++}",
                type = "MULTI_SELECT",
                prompt = "Select ALL statements that accurately belong to \"${lesson.title}\":",
                options = msOptions,
                correctIndices = msCorrect,
                hint = "There are ${msCorrect.size} correct items among the choices.",
                explanation = "Core concepts in this lesson include: ${trueConcepts.joinToString(", ")}.",
            ),
        )

        // Add TRUE_FALSE #1 (true statement from revision notes)
        val trueStatement = lesson.revisionNotes.firstOrNull() ?: lesson.summary
        out.add(
            LessonQuizItem(
                id = "${lesson.id}-q-${qNum++}",
                type = "TRUE_FALSE",
                prompt = "True or False: $trueStatement",
                options = listOf("True", "False"),
                correctIndices = listOf(0),
                hint = "Check your Key Takeaways list from Stage 1.",
                explanation = "True — this is a core takeaway from ${lesson.title}.",
            ),
        )

        // Add TRUE_FALSE #2 (false statement derived from misconception)
        val falseStatement = lesson.misconceptions.firstOrNull()?.take(140)
            ?: "Once a concept in ${lesson.title} works on one example, checking edge cases is unnecessary."
        out.add(
            LessonQuizItem(
                id = "${lesson.id}-q-${qNum++}",
                type = "TRUE_FALSE",
                prompt = "True or False: It is good practice to rely on this habit — $falseStatement",
                options = listOf("True", "False"),
                correctIndices = listOf(1),
                hint = "Watch out for common misconceptions discussed in the lesson.",
                explanation = "False — the lesson specifically warns against that pitfall.",
            ),
        )

        // Add 1 subject bank question if useful and not duplicated
        practiceBank.firstOrNull {
            it.subjectId == course.id && it.type in setOf("MCQ", "TRUE_FALSE") && it.options.size >= 2
        }?.let { bp ->
            out.add(
                LessonQuizItem(
                    id = "${lesson.id}-q-${qNum++}",
                    type = if (bp.type == "TRUE_FALSE") "TRUE_FALSE" else "MCQ",
                    prompt = bp.prompt,
                    options = bp.options,
                    correctIndices = listOf(bp.correctIndex.coerceIn(0, bp.options.lastIndex)),
                    hint = bp.hints.firstOrNull().orEmpty(),
                    explanation = bp.explanation,
                ),
            )
        }

        // Add SHORT_ANSWER reflecting understanding of the lesson
        out.add(
            LessonQuizItem(
                id = "${lesson.id}-q-${qNum}",
                type = "SHORT_ANSWER",
                prompt = "In your own words, summarize the main idea of \"${lesson.title}\" and explain why it matters.",
                keywords = extractKeywords(lesson.keyConcepts + lesson.revisionNotes).take(5),
                hint = "Reference ${lesson.keyConcepts.take(2).joinToString(" and ")}.",
                explanation = "${lesson.summary} ${lesson.whyItMatters}".trim(),
            ),
        )

        return GeneratedQuizPayload(items = out, source = "curriculum", model = "local-curriculum")
    }

    private fun extractKeywords(sources: List<String>): List<String> {
        val stop = setOf(
            "the", "and", "for", "with", "that", "this", "from", "into", "when", "your",
            "always", "never", "over", "under", "than", "then", "also", "have", "will",
            "does", "make", "more", "most", "using", "used", "about", "what", "which",
        )
        return sources
            .flatMap { it.lowercase().split(Regex("[^a-z0-9]+")) }
            .filter { it.length >= 4 && it !in stop }
            .distinct()
    }
}
