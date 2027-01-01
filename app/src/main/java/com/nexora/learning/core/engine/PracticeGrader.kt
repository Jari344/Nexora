package com.nexora.learning.core.engine

import com.nexora.learning.data.model.PracticeItem
import kotlin.math.abs

data class GradeResult(
    val correct: Boolean,
    val scorePercent: Int,
    val feedback: String,
    val matchedKeywords: List<String> = emptyList(),
    val missingKeywords: List<String> = emptyList(),
)

object PracticeGrader {

    fun normalizeText(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9+*/=^._\\-\\s]"), "")
            .replace(Regex("\\s+"), " ")

    fun gradeChoice(selectedIndex: Int, correctIndex: Int, explanation: String): GradeResult {
        val ok = selectedIndex == correctIndex
        return GradeResult(
            correct = ok,
            scorePercent = if (ok) 100 else 0,
            feedback = if (ok) "Correct. $explanation" else "Not quite. $explanation",
        )
    }

    fun gradeItem(item: PracticeItem, userInput: String, selectedOption: Int = -1): GradeResult {
        return when (item.type.uppercase()) {
            "MCQ", "TRUE_FALSE", "CONCEPTUAL", "SCENARIO" -> {
                if (item.options.isNotEmpty() && item.correctIndex >= 0) {
                    gradeChoice(selectedOption, item.correctIndex, item.explanation)
                } else {
                    gradeShortAnswer(item, userInput)
                }
            }

            "FILL_BLANK" -> {
                val normalized = normalizeText(userInput)
                val ok = normalized.isNotBlank() && item.acceptedAnswers.any { normalizeText(it) == normalized }
                GradeResult(
                    correct = ok,
                    scorePercent = if (ok) 100 else 0,
                    feedback = if (ok) {
                        "Exact match. ${item.explanation}"
                    } else {
                        "Expected: ${item.acceptedAnswers.firstOrNull().orEmpty()}. ${item.explanation}"
                    },
                )
            }

            "MATH", "PHYSICS" -> {
                val target = item.numericAnswer
                if (target != null) {
                    val parsed = parseNumeric(userInput)
                    if (parsed == null) {
                        return GradeResult(
                            correct = false,
                            scorePercent = 0,
                            feedback = "Enter a valid number${if (item.unit.isNotBlank()) " (${item.unit})" else ""}.",
                        )
                    }
                    val ok = abs(parsed - target) <= item.tolerance
                    val formattedTarget = formatCompact(target) + if (item.unit.isNotBlank()) " ${item.unit}" else ""
                    GradeResult(
                        correct = ok,
                        scorePercent = if (ok) 100 else 0,
                        feedback = if (ok) {
                            "Solved within tolerance ($formattedTarget). ${item.explanation}"
                        } else {
                            "Your answer ($parsed) differs from $formattedTarget. ${item.explanation}"
                        },
                    )
                } else {
                    gradeShortAnswer(item, userInput)
                }
            }

            "SHORT_ANSWER", "PROBLEM_SOLVING" -> gradeShortAnswer(item, userInput)

            else -> gradeShortAnswer(item, userInput)
        }
    }

    private fun gradeShortAnswer(item: PracticeItem, userInput: String): GradeResult {
        val norm = normalizeText(userInput)
        if (norm.isBlank()) {
            return GradeResult(
                correct = false,
                scorePercent = 0,
                feedback = "Write a brief answer before checking.",
            )
        }
        val acceptedExact = item.acceptedAnswers.any { normalizeText(it) == norm }
        if (acceptedExact) {
            return GradeResult(true, 100, "Strong answer. ${item.explanation}")
        }
        if (item.keywords.isEmpty()) {
            return GradeResult(
                correct = norm.length >= 12,
                scorePercent = if (norm.length >= 12) 80 else 35,
                feedback = "Compare your reasoning against the explanation: ${item.explanation}",
            )
        }
        val matched = item.keywords.filter { kw -> norm.contains(normalizeText(kw)) }
        val missing = item.keywords.filterNot { it in matched }
        val pct = ((matched.size.toFloat() / item.keywords.size) * 100).toInt()
        val ok = pct >= 55
        return GradeResult(
            correct = ok,
            scorePercent = pct,
            feedback = if (ok) {
                "Key ideas covered (${matched.size}/${item.keywords.size}). ${item.explanation}"
            } else {
                "Covered ${matched.size}/${item.keywords.size} key concepts. Missing: ${missing.joinToString(", ")}. ${item.explanation}"
            },
            matchedKeywords = matched,
            missingKeywords = missing,
        )
    }

    fun parseNumeric(raw: String): Double? {
        val cleaned = raw.trim()
            .replace(",", "")
            .replace(Regex("[a-zA-Z%°µ]+$"), "")
            .trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.contains("/")) {
            val parts = cleaned.split("/")
            if (parts.size == 2) {
                val a = parts[0].trim().toDoubleOrNull()
                val b = parts[1].trim().toDoubleOrNull()
                if (a != null && b != null && b != 0.0) return a / b
            }
        }
        return cleaned.toDoubleOrNull()
    }

    private fun formatCompact(v: Double): String =
        if (abs(v - v.toLong()) < 1e-9) v.toLong().toString()
        else String.format(java.util.Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
}
