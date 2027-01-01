package com.nexora.learning.feature.course

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonJourneyEngine
import com.nexora.learning.core.engine.LessonStage
import com.nexora.learning.data.repository.AiConnectionMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.AnimatedCompletionBadge
import com.nexora.learning.core.designsystem.CodeExecutionTracer
import com.nexora.learning.core.designsystem.CourseArtworkStrip
import com.nexora.learning.core.designsystem.ExpandableLessonSection
import com.nexora.learning.core.designsystem.InteractiveDiagramCard
import com.nexora.learning.core.designsystem.InteractiveSimulationCard
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraDivider
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIconBadge
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMarkdownText
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.designsystem.VoiceWaveform
import com.nexora.learning.core.voice.VoiceController
import kotlinx.coroutines.launch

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
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val course = remember(courseId) { container.curriculum.course(courseId) }
    if (course == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            NexoraTopBar(title = "Course", onBack = onBack)
            NexoraEmptyState(NexoraIcons.Info, "Course not found", "Return to Explore to pick a subject.", modifier = Modifier.padding(16.dp))
        }
        return
    }

    val enrollments by container.progress.enrollments.collectAsStateWithLifecycle(emptyList())
    val courseProgress by container.progress.courseProgress(course.id).collectAsStateWithLifecycle(emptyList())
    val assessments by container.progress.assessments.collectAsStateWithLifecycle(emptyList())
    val downloads by container.progress.observeDownloadedCourses().collectAsStateWithLifecycle(emptyList())

    val isEnrolled = enrollments.any { it.courseId == course.id }
    val isDownloaded = downloads.any { it.courseId == course.id }
    val completedIds = remember(courseProgress) { courseProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val progressByLessonId = remember(courseProgress) { courseProgress.associateBy { it.lessonId } }
    val orderedLessonIds = remember(course) { course.allLessons.map { it.id } }
    val completedCount = course.allLessons.count { it.id in completedIds }
    val ratio = if (course.lessonCount > 0) completedCount.toFloat() / course.lessonCount else 0f
    val nextLesson = course.allLessons.firstOrNull { it.id !in completedIds } ?: course.allLessons.firstOrNull()
    val finalBest = assessments.filter { it.courseId == course.id && it.chapterId == null }.maxByOrNull { it.score }
    var lockBanner by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(
            title = course.title,
            subtitle = "${course.categoryTitle} · ${course.difficulty} · ${course.estimatedHours}h",
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isDownloaded) colors.successMuted else colors.surface)
                        .border(1.dp, if (isDownloaded) colors.success else colors.border, RoundedCornerShape(9.dp))
                        .clickable {
                            scope.launch {
                                container.progress.toggleCourseDownloaded(course.id, course.lessonCount, isDownloaded)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isDownloaded) NexoraIcons.Check else NexoraIcons.Download,
                        contentDescription = "Save offline",
                        tint = if (isDownloaded) colors.success else colors.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.accentMuted)
                        .clickable { onOpenTutor(nextLesson?.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Spark, contentDescription = "Ask AI Tutor", tint = colors.accent, modifier = Modifier.size(17.dp))
                }
            },
        )

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "hero") {
                NexoraCard {
                    CourseArtworkStrip(course.categoryId)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NexoraIconBadge(NexoraIcons.forSubject(course.id), colors.accent, 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(course.title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(
                                "${course.chapters.size} chapters · ${course.lessonCount} lessons" + if (isDownloaded) " · Offline ready" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDownloaded) colors.success else colors.textTertiary,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(course.introduction, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                    Spacer(Modifier.height(14.dp))
                    if (isEnrolled) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Course progress", style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                            Text("$completedCount/${course.lessonCount} completed", style = MaterialTheme.typography.labelMedium, color = colors.cyan)
                        }
                        Spacer(Modifier.height(6.dp))
                        NexoraProgressBar(ratio, color = colors.cyan)
                        Spacer(Modifier.height(14.dp))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexoraPrimaryButton(
                            text = when {
                                !isEnrolled -> "Enroll & start"
                                completedCount == course.lessonCount -> "Review course"
                                completedCount > 0 -> "Continue learning"
                                else -> "Start first lesson"
                            },
                            icon = NexoraIcons.Play,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    container.progress.enrollInCourse(course.id, nextLesson?.id)
                                    nextLesson?.let { onOpenLesson(it.id) }
                                }
                            },
                        )
                        NexoraSecondaryButton(text = "Practice", onClick = { onOpenPractice(course.id) })
                    }
                }
            }

            item(key = "prereqs_obj") {
                NexoraCard {
                    Text("Prerequisites", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    course.prerequisites.forEach { p ->
                        Text("• $p", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                    Spacer(Modifier.height(14.dp))
                    NexoraDivider()
                    Spacer(Modifier.height(14.dp))
                    Text("Learning objectives", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    course.objectives.forEach { o ->
                        Row(modifier = Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Icon(NexoraIcons.Check, null, tint = colors.success, modifier = Modifier.size(16.dp).padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(o, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        course.skills.forEach { NexoraTag(it, color = colors.cyan, containerColor = colors.cyanMuted) }
                    }
                }
            }

            item(key = "syllabus_hdr") {
                NexoraSectionHeader(
                    title = "Sequential Learning Path",
                    subtitle = "Learn → Practice → Questions → Doubts → Completed",
                )
            }

            if (lockBanner != null) {
                item(key = "lock_banner") {
                    LaunchedEffect(lockBanner) {
                        kotlinx.coroutines.delay(2600)
                        lockBanner = null
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.warningMuted)
                            .border(1.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(NexoraIcons.Lock, null, tint = colors.warning, modifier = Modifier.size(16.dp))
                        Text(lockBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }
            }

            items(course.chapters, key = { it.id }) { chapter ->
                val chBest = assessments.filter { it.courseId == course.id && it.chapterId == chapter.id }.maxByOrNull { it.score }
                NexoraCard {
                    Text(chapter.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(chapter.summary, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    Spacer(Modifier.height(12.dp))
                    chapter.lessons.forEachIndexed { idx, lesson ->
                        val flatIdx = orderedLessonIds.indexOf(lesson.id)
                        val lp = progressByLessonId[lesson.id]
                        val done = lesson.id in completedIds
                        val unlocked = LessonJourneyEngine.isLessonUnlockedInCourse(flatIdx, orderedLessonIds, progressByLessonId)
                        val currentStageLabel = when {
                            done -> "Completed"
                            !unlocked -> "Locked"
                            lp == null -> "Start · Learn"
                            else -> "Stage ${LessonJourneyEngine.resolveInitialStage(lp).stepNumber} · ${LessonJourneyEngine.resolveInitialStage(lp).shortLabel}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (unlocked) colors.surfaceInset else colors.background)
                                .border(
                                    1.dp,
                                    when {
                                        done -> colors.success.copy(alpha = 0.35f)
                                        unlocked && lp != null -> colors.accent.copy(alpha = 0.4f)
                                        else -> colors.borderSubtle
                                    },
                                    RoundedCornerShape(9.dp),
                                )
                                .clickable {
                                    if (unlocked) {
                                        scope.launch { container.progress.enrollInCourse(course.id, lesson.id) }
                                        onOpenLesson(lesson.id)
                                    } else {
                                        val prevTitle = orderedLessonIds.getOrNull(flatIdx - 1)
                                            ?.let { id -> course.allLessons.firstOrNull { it.id == id }?.title }
                                        lockBanner = if (prevTitle != null) "Complete \"$prevTitle\" first to unlock this lesson." else "Complete the previous lesson first."
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (unlocked) {
                                AnimatedCompletionBadge(completed = done)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.surfaceElevated)
                                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(NexoraIcons.Lock, contentDescription = "Locked", tint = colors.textTertiary, modifier = Modifier.size(13.dp))
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    lesson.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (unlocked) colors.textPrimary else colors.textTertiary,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MiniStageDots(progress = lp)
                                    Text(
                                        "$currentStageLabel · ~${lesson.durationMin}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            done -> colors.success
                                            unlocked && lp != null -> colors.accent
                                            else -> colors.textTertiary
                                        },
                                    )
                                }
                            }
                            Icon(
                                if (unlocked) NexoraIcons.ChevronRight else NexoraIcons.Lock,
                                null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (idx < chapter.lessons.lastIndex) Spacer(Modifier.height(6.dp))
                    }
                    if (chapter.chapterTest.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        NexoraSecondaryButton(
                            text = if (chBest != null) "Chapter test (Best: ${chBest.score}/${chBest.total})" else "Take chapter test (${chapter.chapterTest.size} Q)",
                            icon = NexoraIcons.Target,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenAssessment(course.id, chapter.id) },
                        )
                    }
                }
            }

            if (course.finalAssessment.isNotEmpty()) {
                item(key = "final_assessment") {
                    NexoraCard(accentBorder = colors.cyan.copy(alpha = 0.35f)) {
                        Text("Final Assessment", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (finalBest != null) "Best score: ${finalBest.score}/${finalBest.total} (${if (finalBest.passed) "Passed" else "Retry to pass 70%"})"
                            else "Verify mastery across ${course.title} (70% pass mark).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        NexoraPrimaryButton(
                            text = if (finalBest != null) "Retake final assessment" else "Start final assessment",
                            containerColor = colors.cyan,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenAssessment(course.id, null) },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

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
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val ref = remember(lessonId) { container.curriculum.lessonRef(lessonId) }
    if (ref == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            NexoraTopBar("Lesson", onBack = onBack)
            NexoraEmptyState(NexoraIcons.Info, "Lesson not found", "Return to the course syllabus.", modifier = Modifier.padding(16.dp))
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
            // Initialize once from persisted Room progress so reopening lands on the active stage.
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
                // Distraction-free lesson top bar: title, chapter/subject, and minimal quiet controls
                NexoraTopBar(
                    title = lesson.title,
                    subtitle = "${course.title} · ${ref.chapterTitle}",
                    onBack = onBack,
                    actions = {
                        if (activeStage == LessonStage.LEARN) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (showNarrator || voiceState.isSpeaking) colors.cyanMuted else colors.surface)
                                    .border(1.dp, if (voiceState.isSpeaking) colors.cyan else colors.border, RoundedCornerShape(9.dp))
                                    .clickable { showNarrator = !showNarrator },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    NexoraIcons.Volume,
                                    contentDescription = "Listen to lesson",
                                    tint = if (voiceState.isSpeaking) colors.cyan else colors.textSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isBookmarked) colors.accentMuted else colors.surface)
                                .border(1.dp, if (isBookmarked) colors.accent else colors.border, RoundedCornerShape(9.dp))
                                .clickable {
                                    scope.launch {
                                        container.progress.toggleBookmark(lesson.id, course.id, lesson.title, course.title, isBookmarked)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (isBookmarked) NexoraIcons.BookmarkFilled else NexoraIcons.Bookmark,
                                contentDescription = "Bookmark lesson",
                                tint = if (isBookmarked) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                )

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
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.warningMuted)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(NexoraIcons.Lock, contentDescription = null, tint = colors.warning, modifier = Modifier.size(14.dp))
                        Text(lockHint.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }

                // Single active stage content only — zero simultaneous distractions!
                val animMs = if (prefs.reducedMotion) 0 else 200
                AnimatedContent(
                    targetState = activeStage,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        if (prefs.reducedMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(animMs)) + slideInHorizontally(tween(animMs)) { if (forward) it / 16 else -it / 16 }) togetherWith
                                (fadeOut(tween(animMs)) + slideOutHorizontally(tween(animMs)) { if (forward) -it / 16 else it / 16 })
                        }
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
                                    container.progress.saveLearnProgress(
                                        course.id,
                                        lesson.id,
                                        lessonProgress?.learnSectionIndex ?: 0,
                                        nextDiff.label,
                                    )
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
    val chapter = remember(course, chapterId) {
        if (chapterId == null) null else course?.chapters?.firstOrNull { it.id == chapterId }
    }
    val questions = remember(course, chapter) {
        if (chapter != null) chapter.chapterTest else course?.finalAssessment.orEmpty()
    }
    val title = if (chapter != null) "${chapter.title} Test" else "${course?.title ?: "Course"} Final"

    val answers = remember { mutableStateMapOf<String, Int>() }
    var submitted by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = title, subtitle = "${questions.size} questions · 70% to pass", onBack = onBack)

        if (questions.isEmpty()) {
            NexoraEmptyState(NexoraIcons.Info, "No assessment items", "Return to the course to continue studying.", modifier = Modifier.padding(16.dp))
            return@Column
        }

        val score = questions.count { answers[it.id] == it.correctIndex }
        val pct = if (questions.isEmpty()) 0 else (score * 100) / questions.size
        val passed = pct >= 70

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (submitted) {
                item(key = "summary") {
                    NexoraCard(accentBorder = if (passed) colors.success else colors.warning) {
                        Text(
                            if (passed) "Assessment passed" else "Keep reviewing",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (passed) colors.success else colors.warning,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Score: $score / ${questions.size} ($pct%)", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        NexoraProgressBar(score.toFloat() / questions.size, color = if (passed) colors.success else colors.warning)
                        Spacer(Modifier.height(12.dp))
                        NexoraSecondaryButton("Retry assessment", icon = NexoraIcons.Refresh, onClick = { answers.clear(); submitted = false })
                    }
                }
            }

            items(questions, key = { it.id }) { q ->
                val chosen = answers[q.id] ?: -1
                NexoraCard {
                    Text(q.prompt, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    q.options.forEachIndexed { idx, opt ->
                        val isCorrect = idx == q.correctIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        submitted && isCorrect -> colors.successMuted
                                        submitted && chosen == idx && !isCorrect -> colors.errorMuted
                                        chosen == idx -> colors.accentMuted
                                        else -> colors.surfaceInset
                                    },
                                )
                                .border(
                                    1.dp,
                                    when {
                                        submitted && isCorrect -> colors.success
                                        submitted && chosen == idx && !isCorrect -> colors.error
                                        chosen == idx -> colors.accent
                                        else -> colors.border
                                    },
                                    RoundedCornerShape(8.dp),
                                )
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
                        text = "Submit answers (${answers.size}/${questions.size})",
                        enabled = answers.size == questions.size,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            submitted = true
                            scope.launch { container.progress.recordAssessment(courseId, chapterId, score, questions.size) }
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}
