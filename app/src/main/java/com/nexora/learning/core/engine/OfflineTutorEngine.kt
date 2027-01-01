package com.nexora.learning.core.engine

import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson

/**
 * Deterministic local study coach used ONLY when no live AI backend is configured
 * or when the remote service is unreachable. Always labeled honestly as Offline Coach.
 */
object OfflineTutorEngine {

    fun respond(
        userMessage: String,
        action: String,
        mode: String,
        eli5: Boolean,
        course: Course?,
        lesson: Lesson?,
    ): String {
        val header = buildString {
            append("[Offline Coach · ")
            append(if (eli5) "ELI5" else mode)
            append("]")
        }
        if (lesson == null) {
            return "$header\n\n" + genericResponse(userMessage, action, mode, eli5, course)
        }

        val body = when (action.lowercase()) {
            "eli5" -> buildEli5(lesson)
            "example" -> buildExample(lesson, mode)
            "quiz" -> buildQuizPrompt(lesson)
            "hint" -> buildHint(lesson)
            "mistake" -> buildMistakeAnalysis(userMessage, lesson)
            "summary" -> buildSummary(lesson)
            "next" -> buildNextStep(course, lesson)
            else -> {
                val lower = userMessage.lowercase()
                when {
                    eli5 || "like i'm 5" in lower || "eli5" in lower -> buildEli5(lesson)
                    "hint" in lower || "stuck" in lower -> buildHint(lesson)
                    "example" in lower || "apply" in lower || "real" in lower -> buildExample(lesson, mode)
                    "quiz" in lower || "test" in lower || "question" in lower -> buildQuizPrompt(lesson)
                    "summar" in lower || "revision" in lower || "recap" in lower -> buildSummary(lesson)
                    "mistake" in lower || "wrong" in lower || "error" in lower -> buildMistakeAnalysis(userMessage, lesson)
                    "next" in lower -> buildNextStep(course, lesson)
                    else -> buildContextualAnswer(userMessage, mode, lesson)
                }
            }
        }
        return "$header\n\n$body\n\nConnect an AI backend in Profile → Settings for open-ended tutoring."
    }

    private fun buildEli5(lesson: Lesson): String = buildString {
        append("Simple mental model for **${lesson.title}**:\n\n")
        append(lesson.eli5)
        if (lesson.keyConcepts.isNotEmpty()) {
            append("\n\nRemember just one thing first: ${lesson.keyConcepts.first()}.")
        }
    }

    private fun buildExample(lesson: Lesson, mode: String): String = buildString {
        append("**${lesson.exampleTitle}**\n")
        append(lesson.exampleBody)
        if (lesson.realWorldApps.isNotEmpty()) {
            append("\n\nWhere it shows up in practice:\n")
            val takeCount = if (mode == "Beginner") 2 else lesson.realWorldApps.size
            lesson.realWorldApps.take(takeCount).forEach { app -> append("• $app\n") }
        }
    }

    private fun buildHint(lesson: Lesson): String {
        val q = lesson.knowledgeChecks.firstOrNull()
        return buildString {
            append("Here is a nudge without giving away the answer:\n\n")
            if (q != null && q.hint.isNotBlank()) {
                append("• ${q.hint}\n")
            }
            if (lesson.keyConcepts.isNotEmpty()) {
                append("• Re-read the relationship behind: ${lesson.keyConcepts.take(2).joinToString(" and ")}.\n")
            }
            append("• Try explaining the example in one sentence in your own words, then check the lesson revision notes.")
        }
    }

    private fun buildQuizPrompt(lesson: Lesson): String {
        val q = lesson.knowledgeChecks.firstOrNull()
        return if (q != null) {
            buildString {
                append("Try answering this before checking the lesson:\n\n")
                append(q.prompt)
                q.options.forEachIndexed { i, opt -> append("\n${'A' + i}. $opt") }
                append("\n\nReply with your choice and reasoning, or ask for a hint first.")
            }
        } else {
            "Self-check prompt: In two sentences, explain **${lesson.title}** and name one real-world use case from the lesson."
        }
    }

    private fun buildMistakeAnalysis(userMessage: String, lesson: Lesson): String = buildString {
        append("How to debug your reasoning on **${lesson.title}**:\n\n")
        if (userMessage.length > 16) {
            append("1. Compare your statement against the core concept: ${lesson.keyConcepts.firstOrNull() ?: lesson.summary}.\n")
        }
        append("2. Check assumptions — most mistakes happen when skipping a constraint or mixing up definitions.\n")
        append("3. Re-walk **${lesson.exampleTitle}** step by step and mark the exact line where your expectation diverged.\n")
        if (lesson.revisionNotes.isNotEmpty()) {
            append("\nAnchor rule: ${lesson.revisionNotes.first()}")
        }
    }

    private fun buildSummary(lesson: Lesson): String = buildString {
        append("Revision summary — **${lesson.title}**\n\n")
        append(lesson.summary)
        if (lesson.revisionNotes.isNotEmpty()) {
            append("\n\nKey takeaways:\n")
            lesson.revisionNotes.forEach { append("• $it\n") }
        }
        if (lesson.keyConcepts.isNotEmpty()) {
            append("\nTerms to recall: ${lesson.keyConcepts.joinToString(" · ")}")
        }
    }

    private fun buildNextStep(course: Course?, lesson: Lesson): String {
        if (course == null) {
            return "Finish the knowledge check for **${lesson.title}**, then head to Practice Lab to cement recall."
        }
        val flat = course.allLessons
        val idx = flat.indexOfFirst { it.id == lesson.id }
        val next = if (idx >= 0 && idx + 1 < flat.size) flat[idx + 1] else null
        return if (next != null) {
            "Next up in **${course.title}**: **${next.title}** (~${next.durationMin} min). Complete today's knowledge check first, then save 1 personal note summarizing the main rule."
        } else {
            "You are at the final lesson of **${course.title}**! Take the Final Assessment to verify mastery, then test yourself in the Practice Lab."
        }
    }

    private fun buildContextualAnswer(question: String, mode: String, lesson: Lesson): String {
        val tone = when (mode) {
            "Intermediate" -> "Connecting the mechanics:"
            "Advanced" -> "Examining edge cases and trade-offs:"
            "Expert" -> "First-principles framing:"
            else -> "Clear breakdown:"
        }
        val matchedConcept = lesson.keyConcepts.firstOrNull { concept ->
            concept.split(" ").any { word -> word.length > 3 && question.lowercase().contains(word.lowercase()) }
        }
        return buildString {
            append("$tone **${lesson.title}**\n\n")
            if (matchedConcept != null) {
                append("Your question touches **$matchedConcept**.\n\n")
            }
            val snippet = when (mode) {
                "Beginner" -> lesson.explanation.split("\n\n").firstOrNull() ?: lesson.summary
                "Intermediate" -> lesson.explanation
                else -> "${lesson.explanation}\n\nPractical boundary: Verify how these concepts behave under real-world constraints (${lesson.realWorldApps.firstOrNull() ?: "production workloads"})."
            }
            append(snippet)
        }
    }

    private fun genericResponse(
        userMessage: String,
        action: String,
        mode: String,
        eli5: Boolean,
        course: Course?,
    ): String {
        val lower = userMessage.lowercase()
        val courseNote = if (course != null) " Currently scoped to **${course.title}** (${course.difficulty})." else ""
        return when {
            eli5 || action == "eli5" ->
                "Open any lesson and tap **Ask AI Teacher** to unlock lesson-specific Explain-Like-I'm-5 analogies.$courseNote"
            action == "next" || "next" in lower ->
                "Pick one active course from Home, complete one focused lesson, then run 3 mixed questions in Practice Lab.$courseNote"
            action == "summary" || "summar" in lower ->
                "Visit Profile → Notes to review your takeaways, or launch Flashcards from Practice Lab for spaced repetition.$courseNote"
            else ->
                "I'm running in offline coach mode ($mode). Open any lesson for tailored explanations, hints, worked examples, and quizzes — or configure your NEXORA backend server in Profile → Settings for full live AI conversations.$courseNote"
        }
    }
}
