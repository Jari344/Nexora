package com.nexora.learning.feature.course

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.AnimatedCompletionBadge
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraOrbitalCourseHero
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonJourneyEngine
import com.nexora.learning.core.engine.LessonStage
import com.nexora.learning.core.network.CourseFinalProjectDto
import com.nexora.learning.core.voice.VoiceController
import com.nexora.learning.data.repository.AiConnectionMode
import kotlinx.coroutines.launch

/**
 * Screen 5 — Course Details strictly matching Screen 3 of nex.png:
 * Floating back & bookmark icons, orbital 3D hero, green-dot difficulty pill, metadata row,
 * full-width orange Start Learning pill, Overview / Curriculum / Project underline tabs,
 * orange checkmark objectives, trophy banner card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseDetailScreen(
    courseId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenAssessment: (String, String?) -> Unit,
    onOpenPractice: (String) -> Unit,
    onOpenTutor: (String?) -> Unit,
    onOpenGeminiSettings: () -> Unit = {},
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val courses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val course = remember(courseId, courses) { courses.firstOrNull { it.id == courseId } }
    val courseEntity = remember(courseId, courses) { container.curriculum.courseEntity(courseId) }
    val roadmap = remember(courseId, courses) { container.curriculum.roadmapFor(courseId) }
    var finalProject by remember(courseId) { mutableStateOf<CourseFinalProjectDto?>(null) }
    LaunchedEffect(courseId) {
        container.aiCourses.touchCourse(courseId)
        finalProject = container.aiCourses.getFinalProject(courseId)
    }

    if (course == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            NexoraTopBar(title = "Course", onBack = onBack)
            NexoraEmptyState(NexoraIcons.Info, "Course not found", "Return to Explore to generate a new AI course.", modifier = Modifier.padding(16.dp))
        }
        return
    }

    val courseProgress by container.progress.courseProgress(course.id).collectAsStateWithLifecycle(emptyList())
    val completedIds = remember(courseProgress) { courseProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val progressByLessonId = remember(courseProgress) { courseProgress.associateBy { it.lessonId } }
    val orderedLessonIds = remember(course) { course.allLessons.map { it.id } }
    val completedCount = course.allLessons.count { it.id in completedIds }
    val nextLesson = course.allLessons.firstOrNull { it.id !in completedIds } ?: course.allLessons.firstOrNull()
    val isBookmarked = courseEntity?.isBookmarked == true

    var selectedTab by remember { mutableIntStateOf(0) }
    var lockBanner by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        // Floating icon header matching nex.png Screen 3
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surfaceElevated).border(1.dp, colors.border, CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(NexoraIcons.Back, "Back", tint = Color.White, modifier = Modifier.size(19.dp)) }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isBookmarked) colors.accentMuted else colors.surfaceElevated)
                    .border(1.dp, if (isBookmarked) colors.accent else colors.border, CircleShape)
                    .clickable { scope.launch { container.aiCourses.toggleCourseBookmark(course.id) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isBookmarked) NexoraIcons.BookmarkFilled else NexoraIcons.Bookmark,
                    "Bookmark course",
                    tint = if (isBookmarked) colors.accent else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Centered orbital hero artwork matching nex.png
            item(key = "orbital_hero") {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    NexoraOrbitalCourseHero(
                        categoryId = course.categoryId,
                        size = 152.dp,
                        reducedMotion = prefs.reducedMotion,
                    )
                }
            }

            // Difficulty pill, title, subtitle, meta row, full-width orange CTA
            item(key = "header_meta") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.successMuted)
                                .border(1.dp, colors.success.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(colors.success))
                            Text(course.difficulty, style = MaterialTheme.typography.labelSmall, color = colors.success, fontWeight = FontWeight.Bold)
                        }
                        if (!courseEntity?.model.isNullOrBlank()) {
                            NexoraTag("AI · ${courseEntity!!.model}", color = colors.accentSecondary, containerColor = colors.accentMuted)
                        }
                    }

                    Text(course.title, style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp), color = Color.White)
                    Text(course.shortDescription, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)

                    // Metadata icons row matching nex.png (duration, lesson count, chapters)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        MetaChip(NexoraIcons.Clock, "${course.estimatedHours}h")
                        MetaChip(NexoraIcons.BookOpen, "${course.lessonCount} Lessons")
                        MetaChip(NexoraIcons.Layers, "${course.chapters.size} Chapters")
                    }

                    Spacer(Modifier.height(4.dp))
                    NexoraPrimaryButton(
                        text = when {
                            completedCount == course.lessonCount && course.lessonCount > 0 -> "Review Course"
                            completedCount > 0 -> "Continue Learning ($completedCount/${course.lessonCount})"
                            else -> "Start Learning"
                        },
                        icon = NexoraIcons.Play,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                container.progress.enrollInCourse(course.id, nextLesson?.id)
                                nextLesson?.let { onOpenLesson(it.id) }
                            }
                        },
                    )
                }
            }

            // Underline tabs: Overview | Curriculum | Project
            item(key = "tabs") {
                Column {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Overview", "Curriculum", "Project").forEachIndexed { idx, label ->
                            val active = selectedTab == idx
                            Column(
                                modifier = Modifier.weight(1f).clickable { selectedTab = idx }.padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (active) Color.White else colors.textTertiary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                )
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (active) colors.accent else Color.Transparent),
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
                }
            }

            when (selectedTab) {
                0 -> item(key = "overview_tab") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(course.introduction, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)

                        if (course.objectives.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                course.objectives.forEach { obj ->
                                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(NexoraIcons.CheckCircle, null, tint = colors.accent, modifier = Modifier.size(18.dp).padding(top = 1.dp))
                                        Text(obj, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        if (course.skills.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                course.skills.forEach { NexoraTag(it, color = colors.accentSecondary, containerColor = colors.accentMuted) }
                            }
                        }

                        if (roadmap.isNotEmpty()) {
                            NexoraCard(elevated = true, padding = 14.dp) {
                                Text("Learning Roadmap", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                roadmap.forEachIndexed { idx, step ->
                                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.padding(vertical = 2.dp))
                                }
                            }
                        }

                        // Trophy achievement card matching nex.png Screen 3
                        NexoraCard(
                            elevated = true,
                            accentBorder = colors.accent.copy(alpha = 0.35f),
                            padding = 14.dp,
                            onClick = { selectedTab = 1 },
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(NexoraIcons.Trophy, null, tint = colors.accent, modifier = Modifier.size(22.dp))
                                Text("Learn. Practice. Achieve.", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                                Icon(NexoraIcons.ChevronRight, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                1 -> {
                    if (lockBanner != null) {
                        item(key = "lock_banner") {
                            LaunchedEffect(lockBanner) {
                                kotlinx.coroutines.delay(2400)
                                lockBanner = null
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.warningMuted)
                                    .border(1.dp, colors.warning.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(NexoraIcons.Lock, null, tint = colors.warning, modifier = Modifier.size(16.dp))
                                Text(lockBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                            }
                        }
                    }
                    items(course.chapters, key = { it.id }) { chapter ->
                        NexoraCard(elevated = true, padding = 14.dp) {
                            Text(chapter.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            if (chapter.summary.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(chapter.summary, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                            }
                            Spacer(Modifier.height(10.dp))
                            chapter.lessons.forEachIndexed { idx, lesson ->
                                val flatIdx = orderedLessonIds.indexOf(lesson.id)
                                val lp = progressByLessonId[lesson.id]
                                val done = lesson.id in completedIds
                                val unlocked = LessonJourneyEngine.isLessonUnlockedInCourse(flatIdx, orderedLessonIds, progressByLessonId)
                                val hasOfflineContent = container.curriculum.lessonEntity(lesson.id)?.hasFullContent == true
                                val stageLabel = when {
                                    done -> "Completed"
                                    !unlocked -> "Locked"
                                    lp != null -> "Stage ${LessonJourneyEngine.resolveInitialStage(lp).stepNumber} · ${LessonJourneyEngine.resolveInitialStage(lp).shortLabel}"
                                    hasOfflineContent -> "Ready offline"
                                    else -> "Generate on open"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (unlocked) colors.surfaceInset else colors.background)
                                        .border(1.dp, if (done) colors.success.copy(alpha = 0.4f) else if (unlocked && lp != null) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle, RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (unlocked) {
                                                scope.launch { container.progress.enrollInCourse(course.id, lesson.id) }
                                                onOpenLesson(lesson.id)
                                            } else {
                                                lockBanner = "Complete the previous lesson first to unlock this lesson."
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (unlocked) AnimatedCompletionBadge(completed = done)
                                    else Icon(NexoraIcons.Lock, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(lesson.title, style = MaterialTheme.typography.bodyMedium, color = if (unlocked) colors.textPrimary else colors.textTertiary, fontWeight = FontWeight.Medium)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MiniStageDots(progress = lp)
                                            Text("$stageLabel · ~${lesson.durationMin}m", style = MaterialTheme.typography.labelSmall, color = if (done) colors.success else if (hasOfflineContent) colors.accentSecondary else colors.textTertiary)
                                        }
                                    }
                                    Icon(if (unlocked) NexoraIcons.ChevronRight else NexoraIcons.Lock, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                                }
                                if (idx < chapter.lessons.lastIndex) Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }

                2 -> item(key = "project_tab") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val fp = finalProject
                        if (fp != null) {
                            NexoraCard(elevated = true, accentBorder = colors.accent.copy(alpha = 0.4f)) {
                                NexoraTag("Final Capstone Project", color = colors.accentSecondary, containerColor = colors.accentMuted)
                                Spacer(Modifier.height(8.dp))
                                Text(fp.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(fp.description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                if (fp.deliverables.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    fp.deliverables.forEach { d ->
                                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                            Icon(NexoraIcons.Check, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                            Text(d, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        } else {
                            NexoraCard(elevated = true) {
                                Text("No final project specified for this course.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            }
                        }
                        if (course.prerequisites.isNotEmpty()) {
                            NexoraCard(elevated = true) {
                                Text("Prerequisites", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                course.prerequisites.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary) }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun MetaChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = NexoraTheme.colors.textTertiary, modifier = Modifier.size(15.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = NexoraTheme.colors.textSecondary)
    }
}

/**
 * Screen 6 — Distraction-free Strict Sequential Lesson Interface matching Screen 4 of nex.png:
 * LEARN → PRACTICE → QUESTIONS → DOUBTS → COMPLETED.
 * Exposes strictly one active stage at a time; tablet >= 840dp shows vertical journey rail.
 */
@Composable
fun LessonScreen(
    lessonId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenAssessment: (String, String?) -> Unit,
    onOpenTutor: (String) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val ref = remember(lessonId) { container.curriculum.lessonRef(lessonId) }
    if (ref == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            NexoraTopBar("Lesson", onBack = onBack)
            NexoraEmptyState(NexoraIcons.Info, "Lesson not found", "Return to your course syllabus.", modifier = Modifier.padding(16.dp))
        }
        return
    }

    val course = ref.course
    val lesson = ref.lesson
    val isBookmarked by container.progress.isBookmarked(lesson.id).collectAsStateWithLifecycle(false)
    val courseProgress by container.progress.courseProgress(course.id).collectAsStateWithLifecycle(emptyList())
    val lessonProgress = remember(courseProgress, lesson.id) { courseProgress.firstOrNull { it.lessonId == lesson.id } }

    var activeStage by remember(lesson.id) { mutableStateOf(LessonStage.LEARN) }
    var stageInitialized by remember(lesson.id) { mutableStateOf(false) }
    LaunchedEffect(lesson.id, courseProgress) {
        if (!stageInitialized) {
            val row = container.progress.getOrInitLessonProgress(course.id, lesson.id, prefs.preferredDifficulty)
            activeStage = LessonJourneyEngine.resolveInitialStage(row)
            stageInitialized = true
        }
    }

    var difficulty by remember(lesson.id) {
        mutableStateOf(LearningDifficulty.fromLabel(lessonProgress?.difficultyLevel ?: profile?.level ?: prefs.preferredDifficulty))
    }
    var aiMode by remember { mutableStateOf(AiConnectionMode.UNCONFIGURED) }
    LaunchedEffect(prefs.geminiConnectionMode, prefs.aiBackendUrl, prefs.geminiModel) {
        aiMode = container.lessonAi.resolveActiveMode()
    }

    var lockHint by remember { mutableStateOf<String?>(null) }
    var quizMistakes by remember(lesson.id) { mutableStateOf<List<String>>(emptyList()) }
    var showNarrator by remember { mutableStateOf(false) }

    val voice = remember { VoiceController(context) }
    val voiceState by voice.state.collectAsStateWithLifecycle()
    LaunchedEffect(prefs.ttsSpeed, prefs.ttsVoiceName) {
        voice.setSpeed(prefs.ttsSpeed)
        if (prefs.ttsVoiceName.isNotBlank()) voice.selectVoice(prefs.ttsVoiceName)
    }

    val startedAt = remember(lesson.id) { System.currentTimeMillis() }
    LaunchedEffect(lesson.id) {
        container.progress.markLessonOpened(course.id, lesson.id, lesson.title, course.title)
    }
    DisposableEffect(lesson.id) {
        onDispose {
            voice.release()
            val elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
            if (elapsedSec >= 10L) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    container.progress.recordStudySession(course.id, lesson.id, elapsedSec)
                }
            }
        }
    }

    val flatLessons = remember(course) { course.allLessons }
    val currentIdx = flatLessons.indexOfFirst { it.id == lesson.id }
    val nextLesson = if (currentIdx >= 0 && currentIdx + 1 < flatLessons.size) flatLessons[currentIdx + 1] else null

    val onStageSelected: (LessonStage) -> Unit = { target ->
        if (LessonJourneyEngine.canAccessStage(target, lessonProgress)) {
            lockHint = null
            if (target != LessonStage.LEARN) voice.stopSpeaking()
            activeStage = target
        } else {
            lockHint = LessonJourneyEngine.lockReason(target, lessonProgress)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(colors.background)) {
        val useVerticalRail = maxWidth >= 840.dp
        Row(modifier = Modifier.fillMaxSize()) {
            if (useVerticalRail) {
                VerticalJourneyRail(
                    courseTitle = course.title,
                    chapterTitle = ref.chapterTitle,
                    activeStage = activeStage,
                    progress = lessonProgress,
                    onStageClick = onStageSelected,
                    modifier = Modifier.fillMaxHeight(),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.borderSubtle))
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NexoraTopBar(
                    title = course.title,
                    subtitle = "${currentIdx + 1} / ${flatLessons.size} · ${lesson.title}",
                    onBack = onBack,
                    actions = {
                        if (activeStage == LessonStage.LEARN) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (showNarrator || voiceState.isSpeaking) colors.accentMuted else colors.surfaceElevated)
                                    .border(1.dp, if (voiceState.isSpeaking) colors.accent else colors.border, CircleShape)
                                    .clickable { showNarrator = !showNarrator },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(NexoraIcons.Volume, "Listen", tint = if (voiceState.isSpeaking) colors.accent else colors.textSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isBookmarked) colors.accentMuted else colors.surfaceElevated)
                                .border(1.dp, if (isBookmarked) colors.accent else colors.border, CircleShape)
                                .clickable {
                                    scope.launch {
                                        container.progress.toggleBookmark(lesson.id, course.id, lesson.title, course.title, isBookmarked)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (isBookmarked) NexoraIcons.BookmarkFilled else NexoraIcons.Bookmark, "Bookmark", tint = if (isBookmarked) colors.accent else colors.textSecondary, modifier = Modifier.size(17.dp))
                        }
                    },
                )

                // Thin orange lesson progress bar matching nex.png Screen 4
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    NexoraProgressBar(
                        progress = ((currentIdx + 1).toFloat() / flatLessons.size.coerceAtLeast(1)),
                        color = colors.accent,
                        height = 4.dp,
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (!useVerticalRail) {
                    HorizontalJourneyStepper(
                        activeStage = activeStage,
                        progress = lessonProgress,
                        reducedMotion = prefs.reducedMotion,
                        onStageClick = onStageSelected,
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
                }

                AnimatedVisibility(visible = lockHint != null) {
                    LaunchedEffect(lockHint) {
                        kotlinx.coroutines.delay(2400)
                        lockHint = null
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().background(colors.warningMuted).padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(NexoraIcons.Lock, null, tint = colors.warning, modifier = Modifier.size(14.dp))
                        Text(lockHint.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }

                val animMs = if (prefs.reducedMotion) 0 else 200
                AnimatedContent(
                    targetState = activeStage,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        if (prefs.reducedMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else (fadeIn(tween(animMs)) + slideInHorizontally(tween(animMs)) { if (forward) it / 16 else -it / 16 }) togetherWith
                            (fadeOut(tween(animMs)) + slideOutHorizontally(tween(animMs)) { if (forward) -it / 16 else it / 16 })
                    },
                    label = "lesson_stage_transition",
                ) { stage ->
                    when (stage) {
                        LessonStage.LEARN -> LearnStageView(
                            course = course,
                            chapterTitle = ref.chapterTitle,
                            lesson = lesson,
                            progress = lessonProgress,
                            difficulty = difficulty,
                            aiMode = aiMode,
                            container = container,
                            voice = voice,
                            showNarrator = showNarrator,
                            onChangeDifficulty = { nextDiff ->
                                difficulty = nextDiff
                                scope.launch {
                                    container.preferences.setPreferredDifficulty(nextDiff.label)
                                    container.progress.saveLearnProgress(course.id, lesson.id, lessonProgress?.learnSectionIndex ?: 0, nextDiff.label)
                                }
                            },
                            onCompleteLearning = {
                                scope.launch {
                                    container.progress.completeLearnStage(course.id, lesson.id, difficulty.label)
                                    voice.stopSpeaking()
                                    activeStage = LessonStage.PRACTICE
                                }
                            },
                            onGoToPractice = {
                                voice.stopSpeaking()
                                activeStage = LessonStage.PRACTICE
                            },
                            onOpenGeminiSettings = onOpenGeminiSettings,
                        )
                        LessonStage.PRACTICE -> PracticeStageView(
                            course = course,
                            chapterTitle = ref.chapterTitle,
                            lesson = lesson,
                            progress = lessonProgress,
                            difficulty = difficulty,
                            aiMode = aiMode,
                            container = container,
                            onCompletePractice = { correct, total ->
                                scope.launch {
                                    container.progress.completePracticeStage(course.id, lesson.id, correct, total)
                                    activeStage = LessonStage.QUESTIONS
                                }
                            },
                            onGoToQuestions = { activeStage = LessonStage.QUESTIONS },
                            onOpenGeminiSettings = onOpenGeminiSettings,
                        )
                        LessonStage.QUESTIONS -> QuestionsStageView(
                            course = course,
                            chapterTitle = ref.chapterTitle,
                            lesson = lesson,
                            progress = lessonProgress,
                            difficulty = difficulty,
                            aiMode = aiMode,
                            container = container,
                            onCompleteQuestions = { correct, total, mistakes ->
                                quizMistakes = mistakes
                                scope.launch {
                                    container.progress.completeQuestionsStage(course.id, lesson.id, correct, total)
                                    activeStage = LessonStage.DOUBTS
                                }
                            },
                            onGoToDoubts = { mistakes ->
                                quizMistakes = mistakes
                                activeStage = LessonStage.DOUBTS
                            },
                            onOpenGeminiSettings = onOpenGeminiSettings,
                        )
                        LessonStage.DOUBTS -> DoubtsStageView(
                            course = course,
                            chapterTitle = ref.chapterTitle,
                            lesson = lesson,
                            progress = lessonProgress,
                            difficulty = difficulty,
                            quizMistakes = quizMistakes,
                            aiMode = aiMode,
                            reducedMotion = prefs.reducedMotion,
                            container = container,
                            voice = voice,
                            onFinishLesson = {
                                scope.launch {
                                    container.progress.finishLessonJourney(course.id, lesson.id)
                                    activeStage = LessonStage.COMPLETED
                                }
                            },
                            onOpenGeminiSettings = onOpenGeminiSettings,
                        )
                        LessonStage.COMPLETED -> CompletedStageView(
                            course = course,
                            lesson = lesson,
                            progress = lessonProgress,
                            nextLesson = nextLesson,
                            container = container,
                            onOpenNextLesson = onOpenLesson,
                            onOpenAssessment = onOpenAssessment,
                            onReviewFromStart = { activeStage = LessonStage.LEARN },
                            onBackToCourse = onBack,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AssessmentScreen(
    courseId: String,
    chapterId: String?,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val course = remember(courseId) { container.curriculum.course(courseId) }
    val chapter = remember(course, chapterId) { if (chapterId == null) null else course?.chapters?.firstOrNull { it.id == chapterId } }
    val questions = remember(course, chapter) { if (chapter != null) chapter.chapterTest else course?.finalAssessment.orEmpty() }
    val title = if (chapter != null) "${chapter.title} Test" else "${course?.title ?: "Course"} Final"

    val answers = remember { mutableStateMapOf<String, Int>() }
    var submitted by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = title, subtitle = "${questions.size} questions · 70% to pass", onBack = onBack)
        if (questions.isEmpty()) {
            NexoraEmptyState(NexoraIcons.Info, "No assessment items yet", "Complete lessons inside this course to unlock chapter questions.", modifier = Modifier.padding(16.dp))
            return@Column
        }
        val score = questions.count { answers[it.id] == it.correctIndex }
        val pct = if (questions.isEmpty()) 0 else (score * 100) / questions.size
        val passed = pct >= 70
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (submitted) {
                item(key = "summary") {
                    NexoraCard(elevated = true, accentBorder = if (passed) colors.success else colors.warning) {
                        Text(if (passed) "Assessment passed" else "Keep reviewing", style = MaterialTheme.typography.headlineMedium, color = if (passed) colors.success else colors.warning)
                        Spacer(Modifier.height(4.dp))
                        Text("Score: $score / ${questions.size} ($pct%)", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        NexoraProgressBar(score.toFloat() / questions.size, color = if (passed) colors.success else colors.warning)
                        Spacer(Modifier.height(12.dp))
                        NexoraSecondaryButton("Retry", icon = NexoraIcons.Refresh, onClick = { answers.clear(); submitted = false })
                    }
                }
            }
            items(questions, key = { it.id }) { q ->
                val chosen = answers[q.id] ?: -1
                NexoraCard(elevated = true) {
                    Text(q.prompt, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    q.options.forEachIndexed { idx, opt ->
                        val isCorrect = idx == q.correctIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        submitted && isCorrect -> colors.successMuted
                                        submitted && chosen == idx && !isCorrect -> colors.errorMuted
                                        chosen == idx -> colors.accentMuted
                                        else -> colors.surfaceInset
                                    },
                                )
                                .border(1.dp, if (chosen == idx) colors.accent else colors.border, RoundedCornerShape(10.dp))
                                .clickable(enabled = !submitted) { answers[q.id] = idx }
                                .padding(12.dp),
                        ) {
                            Text("${'A' + idx}. $opt", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        }
                    }
                    if (submitted) {
                        Spacer(Modifier.height(8.dp))
                        Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
            }
            if (!submitted) {
                item(key = "submit") {
                    NexoraPrimaryButton(
                        text = "Submit (${answers.size}/${questions.size})",
                        enabled = answers.size == questions.size,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            submitted = true
                            scope.launch { container.progress.recordAssessment(courseId, chapterId, score, questions.size) }
                        },
                    )
                }
            }
        }
    }
}
