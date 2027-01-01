package com.nexora.learning.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.nexora.learning.core.designsystem.NexoraIcons
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Exact 4-tab bottom navigation matching nex.png & NEXORA 2.0 specification.
 */
enum class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("tab_home", "Home", NexoraIcons.Home),
    COURSES("tab_courses", "Courses", NexoraIcons.BookOpen),
    EXPLORE("tab_explore", "Explore", NexoraIcons.Explore),
    PROFILE("tab_profile", "Profile", NexoraIcons.Profile),
}

object Routes {
    const val ONBOARDING = "onboarding"
    const val AUTH = "auth/{initialTab}"
    const val SEARCH = "search"
    const val COURSE = "course/{courseId}"
    const val LESSON = "lesson/{lessonId}"
    const val ASSESSMENT = "assessment/{courseId}/{chapterId}"
    const val PRACTICE = "practice"
    const val PRACTICE_SESSION = "practice_session/{mode}/{filter}"
    const val FLASHCARDS = "flashcards/{subjectId}"
    const val TUTOR = "tutor?lessonId={lessonId}&prompt={prompt}"
    const val CAREER = "career_hub"
    const val CAREER_DETAIL = "career/{careerId}"
    const val SKILL_TREE = "skill_tree"
    const val MY_LEARNING = "my_learning"
    const val HISTORY = "history"
    const val CODING_STUDIO = "coding_studio"
    const val DOCUMENTS = "documents"
    const val COMMUNITY = "community"
    const val NOTES_BOOKMARKS = "notes_bookmarks/{tab}"
    const val SETTINGS = "settings"
    const val GEMINI_SETTINGS = "gemini_settings"

    fun auth(initialTab: String = "signin") = "auth/${enc(initialTab)}"
    fun course(id: String) = "course/${enc(id)}"
    fun lesson(id: String) = "lesson/${enc(id)}"
    fun assessment(courseId: String, chapterId: String? = null) =
        "assessment/${enc(courseId)}/${enc(chapterId ?: "final")}"
    fun practiceSession(mode: String = "all", filter: String = "all") =
        "practice_session/${enc(mode)}/${enc(filter)}"
    fun flashcards(subjectId: String = "all") = "flashcards/${enc(subjectId)}"
    fun tutor(lessonId: String? = null, prompt: String? = null): String {
        val parts = mutableListOf<String>()
        if (!lessonId.isNullOrBlank()) parts.add("lessonId=${enc(lessonId)}")
        if (!prompt.isNullOrBlank()) parts.add("prompt=${enc(prompt.take(1200))}")
        return if (parts.isEmpty()) "tutor" else "tutor?${parts.joinToString("&")}"
    }
    fun careerDetail(id: String) = "career/${enc(id)}"
    fun notesBookmarks(tab: String = "notes") = "notes_bookmarks/${enc(tab)}"

    private fun enc(raw: String): String = URLEncoder.encode(raw, StandardCharsets.UTF_8.toString())
}
