package com.nexora.learning.data.repository

import android.content.Context
import com.nexora.learning.core.database.AiChapterEntity
import com.nexora.learning.core.database.AiCourseEntity
import com.nexora.learning.core.database.AiLessonEntity
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.data.model.CareerRoadmap
import com.nexora.learning.data.model.Chapter
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.FlashcardItem
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.model.PracticeItem
import com.nexora.learning.data.model.QuizQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class LessonRef(
    val course: Course,
    val chapterId: String,
    val chapterTitle: String,
    val lesson: Lesson,
)

data class SearchHit(
    val id: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val courseId: String? = null,
    val lessonId: String? = null,
    val careerId: String? = null,
    val score: Int = 0,
)

/**
 * NEXORA 2.0 Course Repository backed EXCLUSIVELY by AI-generated courses persisted in Room.
 * ZERO preloaded JSON catalogues, ZERO hardcoded courses, ZERO static demo lessons.
 */
class CurriculumRepository(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val db: NexoraDatabase,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile private var loaded = false
    private val _coursesFlow = MutableStateFlow<List<Course>>(emptyList())
    val coursesFlow: StateFlow<List<Course>> = _coursesFlow.asStateFlow()

    @Volatile private var coursesById: Map<String, Course> = emptyMap()
    @Volatile private var lessonsById: Map<String, LessonRef> = emptyMap()
    @Volatile private var courseEntitiesById: Map<String, AiCourseEntity> = emptyMap()
    @Volatile private var lessonEntitiesById: Map<String, AiLessonEntity> = emptyMap()

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            reloadFromDatabase()
            loaded = true
        }
    }

    suspend fun reloadFromDatabase() = withContext(Dispatchers.IO) {
        val aiDao = db.aiCourseDao()
        val courseRows = aiDao.getAllCourses()
        val rebuilt = mutableListOf<Course>()
        val lessonMap = mutableMapOf<String, LessonRef>()
        val lessonRowMap = mutableMapOf<String, AiLessonEntity>()

        for (cRow in courseRows) {
            val chRows = aiDao.getChaptersForCourse(cRow.id)
            val lRows = aiDao.getLessonsForCourse(cRow.id)
            val lByChapter = lRows.groupBy { it.chapterId }

            val chapters = chRows.map { ch ->
                val lessons = lByChapter[ch.id].orEmpty().sortedBy { it.orderIndex }.map { l ->
                    lessonRowMap[l.id] = l
                    val objectives = decodeStringList(l.objectivesJson)
                    val concepts = decodeStringList(l.keyConceptsJson)
                    Lesson(
                        id = l.id,
                        title = l.title,
                        durationMin = l.durationMin.coerceAtLeast(5),
                        summary = l.summary,
                        introduction = l.summary,
                        whyItMatters = objectives.firstOrNull().orEmpty(),
                        prerequisites = decodeStringList(cRow.prerequisitesJson),
                        explanation = if (l.hasFullContent) l.summary else "",
                        eli5 = "",
                        exampleTitle = l.quickTip.take(40),
                        exampleBody = l.quickTip,
                        keyConcepts = concepts,
                        realWorldApps = emptyList(),
                        revisionNotes = objectives,
                    )
                }
                Chapter(
                    id = ch.id,
                    title = ch.title,
                    summary = ch.summary,
                    lessons = lessons,
                    chapterTest = runCatching { json.decodeFromString<List<QuizQuestion>>(ch.chapterTestJson) }.getOrDefault(emptyList()),
                )
            }

            val course = Course(
                id = cRow.id,
                categoryId = cRow.categoryId,
                categoryTitle = cRow.categoryTitle,
                title = cRow.title,
                shortDescription = cRow.shortDescription,
                introduction = cRow.introduction,
                difficulty = cRow.difficulty,
                estimatedHours = cRow.estimatedHours.coerceAtLeast(1),
                prerequisites = decodeStringList(cRow.prerequisitesJson),
                objectives = decodeStringList(cRow.objectivesJson),
                skills = decodeStringList(cRow.skillsJson),
                chapters = chapters,
                finalAssessment = runCatching { json.decodeFromString<List<QuizQuestion>>(cRow.finalAssessmentJson) }.getOrDefault(emptyList()),
            )
            rebuilt.add(course)
            for (ch in chapters) {
                for (l in ch.lessons) {
                    lessonMap[l.id] = LessonRef(course, ch.id, ch.title, l)
                }
            }
        }

        courseEntitiesById = courseRows.associateBy { it.id }
        lessonEntitiesById = lessonRowMap
        coursesById = rebuilt.associateBy { it.id }
        lessonsById = lessonMap
        _coursesFlow.value = rebuilt
    }

    private fun decodeStringList(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    fun courses(): List<Course> = _coursesFlow.value
    fun course(id: String): Course? = coursesById[id]
    fun courseEntity(id: String): AiCourseEntity? = courseEntitiesById[id]
    fun lessonEntity(id: String): AiLessonEntity? = lessonEntitiesById[id]
    fun courseTitlesMap(): Map<String, String> = coursesById.mapValues { it.value.title }
    fun lessonTitlesMap(): Map<String, String> = lessonsById.mapValues { it.value.lesson.title }
    fun lessonRef(lessonId: String): LessonRef? = lessonsById[lessonId]

    // Intentionally empty: zero preloaded static items in NEXORA 2.0.
    fun practiceItems(): List<PracticeItem> = emptyList()
    fun practiceItem(id: String): PracticeItem? = null
    fun flashcards(): List<FlashcardItem> = emptyList()
    fun careers(): List<CareerRoadmap> = emptyList()
    fun career(id: String): CareerRoadmap? = null
    fun totalLessonCount(): Int = lessonsById.size

    fun search(query: String, limit: Int = 36): List<SearchHit> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<SearchHit>()
        for (course in _coursesFlow.value) {
            var score = 0
            if (course.title.lowercase().contains(q)) score += 10
            if (course.categoryTitle.lowercase().contains(q)) score += 3
            if (course.shortDescription.lowercase().contains(q)) score += 4
            if (course.skills.any { it.lowercase().contains(q) }) score += 5
            if (score > 0) {
                hits.add(
                    SearchHit(
                        id = "course:${course.id}",
                        kind = "Saved Course",
                        title = course.title,
                        subtitle = "${course.categoryTitle} · ${course.difficulty} · ${course.lessonCount} lessons",
                        courseId = course.id,
                        score = score + 2,
                    ),
                )
            }
            for (chapter in course.chapters) {
                for (lesson in chapter.lessons) {
                    var lScore = 0
                    if (lesson.title.lowercase().contains(q)) lScore += 9
                    if (lesson.summary.lowercase().contains(q)) lScore += 4
                    if (lesson.keyConcepts.any { it.lowercase().contains(q) }) lScore += 5
                    if (lScore > 0) {
                        hits.add(
                            SearchHit(
                                id = "lesson:${lesson.id}",
                                kind = "Lesson",
                                title = lesson.title,
                                subtitle = "${course.title} · ${chapter.title}",
                                courseId = course.id,
                                lessonId = lesson.id,
                                score = lScore,
                            ),
                        )
                    }
                }
            }
        }
        return hits.sortedByDescending { it.score }.take(limit)
    }

    fun recommendedCourses(
        enrolledIds: Set<String>,
        careerSubjectIds: Set<String>,
        interests: Set<String>,
        limit: Int = 6,
    ): List<Course> {
        val pool = _coursesFlow.value
        if (pool.isEmpty()) return emptyList()
        return pool.filterNot { it.id in enrolledIds }.ifEmpty { pool }.take(limit)
    }

    fun roadmapFor(courseId: String): List<String> =
        courseEntitiesById[courseId]?.let { decodeStringList(it.roadmapJson) }.orEmpty()

    fun isBookmarkedCourse(courseId: String): Boolean =
        courseEntitiesById[courseId]?.isBookmarked == true
}
