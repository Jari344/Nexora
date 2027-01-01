package com.nexora.learning.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class DiagramSpec(
    val type: String = "FLOW",
    val title: String = "",
    val nodes: List<String> = emptyList(),
    val caption: String = "",
    val nodeDetails: List<String> = emptyList(),
)

@Immutable
@Serializable
data class CodeTraceStep(
    val line: Int,
    val code: String,
    val state: String,
    val note: String,
)

@Immutable
@Serializable
data class SimulationSpec(
    val type: String, // "GRADIENT_DESCENT", "QUADRATIC_DERIVATIVE", "SOFTMAX_TEMP", "COMPOUND_GROWTH", "SUPPLY_DEMAND"
    val title: String,
    val description: String,
)

@Immutable
@Serializable
data class PracticeExercise(
    val prompt: String,
    val hint: String = "",
    val sampleSolution: String = "",
)

@Immutable
@Serializable
data class QuizQuestion(
    val id: String,
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String,
    val hint: String = "",
)

@Immutable
@Serializable
data class Lesson(
    val id: String,
    val title: String,
    val durationMin: Int,
    val summary: String,
    val introduction: String = "",
    val whyItMatters: String = "",
    val prerequisites: List<String> = emptyList(),
    val explanation: String,
    val eli5: String,
    val exampleTitle: String,
    val exampleBody: String,
    val exampleWalkthrough: List<String> = emptyList(),
    val keyConcepts: List<String>,
    val diagram: DiagramSpec? = null,
    val realWorldApps: List<String>,
    val misconceptions: List<String> = emptyList(),
    val practicalApplication: String = "",
    val revisionNotes: List<String>,
    val furtherLearning: List<String> = emptyList(),
    val practiceExercises: List<PracticeExercise> = emptyList(),
    val knowledgeChecks: List<QuizQuestion> = emptyList(),
    val codeTrace: List<CodeTraceStep> = emptyList(),
    val simulation: SimulationSpec? = null,
    val jurisdiction: String = "",
    val authoritativeRefs: List<String> = emptyList(),
    val legalDisclaimer: String = "",
)

@Immutable
@Serializable
data class Chapter(
    val id: String,
    val title: String,
    val summary: String,
    val lessons: List<Lesson>,
    val chapterTest: List<QuizQuestion> = emptyList(),
)

@Immutable
@Serializable
data class Course(
    val id: String,
    val categoryId: String,
    val categoryTitle: String,
    val title: String,
    val shortDescription: String,
    val introduction: String,
    val difficulty: String,
    val estimatedHours: Int,
    val prerequisites: List<String>,
    val objectives: List<String>,
    val skills: List<String>,
    val chapters: List<Chapter>,
    val finalAssessment: List<QuizQuestion> = emptyList(),
) {
    val allLessons: List<Lesson> get() = chapters.flatMap { it.lessons }
    val lessonCount: Int get() = chapters.sumOf { it.lessons.size }
}

@Immutable
@Serializable
data class CodeTestCase(
    val label: String,
    val args: List<String>,
    val expected: String,
)

@Immutable
@Serializable
data class PracticeItem(
    val id: String,
    val subjectId: String,
    val subjectTitle: String,
    val type: String, // MCQ, FILL_BLANK, TRUE_FALSE, SHORT_ANSWER, PROBLEM_SOLVING, CODING, MATH, PHYSICS, CONCEPTUAL, SCENARIO
    val difficulty: String, // Beginner, Intermediate, Advanced
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndex: Int = -1,
    val acceptedAnswers: List<String> = emptyList(),
    val numericAnswer: Double? = null,
    val tolerance: Double = 0.05,
    val unit: String = "",
    val keywords: List<String> = emptyList(),
    val hints: List<String> = emptyList(),
    val solutionSteps: List<String> = emptyList(),
    val explanation: String,
    val language: String = "python",
    val functionName: String = "",
    val starterCode: String = "",
    val solutionCode: String = "",
    val testCases: List<CodeTestCase> = emptyList(),
)

@Immutable
@Serializable
data class FlashcardItem(
    val id: String,
    val subjectId: String,
    val subjectTitle: String,
    val front: String,
    val back: String,
    val hint: String = "",
)

@Immutable
@Serializable
data class CareerProject(
    val id: String,
    val title: String,
    val description: String,
    val stage: String,
)

@Immutable
@Serializable
data class CareerStage(
    val name: String, // Beginner, Intermediate, Advanced
    val summary: String,
    val subjectIds: List<String>,
    val checkpointTitle: String,
)

@Immutable
@Serializable
data class CareerRoadmap(
    val id: String,
    val title: String,
    val tagline: String,
    val overview: String,
    val requiredKnowledge: List<String>,
    val skills: List<String>,
    val stages: List<CareerStage>,
    val projects: List<CareerProject>,
    val portfolioTips: List<String>,
)
