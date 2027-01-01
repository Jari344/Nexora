package com.nexora.learning.feature.course

import androidx.compose.animation.AnimatedVisibility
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
    val completedCount = course.allLessons.count { it.id in completedIds }
    val ratio = if (course.lessonCount > 0) completedCount.toFloat() / course.lessonCount else 0f
    val nextLesson = course.allLessons.firstOrNull { it.id !in completedIds } ?: course.allLessons.firstOrNull()
    val finalBest = assessments.filter { it.courseId == course.id && it.chapterId == null }.maxByOrNull { it.score }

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
                NexoraSectionHeader(title = "Curriculum", subtitle = "14-part structured lessons, labs & tests")
            }

            items(course.chapters, key = { it.id }) { chapter ->
                val chBest = assessments.filter { it.courseId == course.id && it.chapterId == chapter.id }.maxByOrNull { it.score }
                NexoraCard {
                    Text(chapter.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(chapter.summary, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    Spacer(Modifier.height(12.dp))
                    chapter.lessons.forEachIndexed { idx, lesson ->
                        val done = lesson.id in completedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.surfaceInset)
                                .border(1.dp, if (done) colors.success.copy(alpha = 0.35f) else colors.borderSubtle, RoundedCornerShape(9.dp))
                                .clickable {
                                    scope.launch { container.progress.enrollInCourse(course.id, lesson.id) }
                                    onOpenLesson(lesson.id)
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedCompletionBadge(completed = done)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lesson.title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                Text(
                                    "~${lesson.durationMin} min" +
                                        (if (lesson.simulation != null) " · Interactive Lab" else "") +
                                        (if (lesson.codeTrace.isNotEmpty()) " · Code Trace" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary,
                                )
                            }
                            Icon(NexoraIcons.ChevronRight, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonScreen(
    lessonId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenAssessment: (String, String?) -> Unit,
    onOpenTutor: (String) -> Unit,
    onOpenNotes: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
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
    val lessonNotes by container.progress.notesForLesson(lesson.id).collectAsStateWithLifecycle(emptyList())
    val isCompleted = courseProgress.any { it.lessonId == lesson.id && it.completed }

    val voice = remember { VoiceController(context) }
    val voiceState by voice.state.collectAsStateWithLifecycle()
    LaunchedEffect(prefs.ttsSpeed, prefs.ttsVoiceName) {
        voice.setSpeed(prefs.ttsSpeed)
        if (prefs.ttsVoiceName.isNotBlank()) voice.selectVoice(prefs.ttsVoiceName)
    }

    val narrationSentences = remember(lesson.id) {
        VoiceController.splitIntoSentences(
            "${lesson.title}. ${lesson.introduction}. ${lesson.whyItMatters}. ${lesson.explanation}",
        )
    }

    var eli5Mode by remember { mutableStateOf(false) }
    var showNarrator by remember { mutableStateOf(false) }
    var showCompleteBanner by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var noteSavedBanner by remember { mutableStateOf(false) }
    val selectedChecks = remember { mutableStateMapOf<String, Int>() }
    val revealedHints = remember { mutableStateMapOf<String, Boolean>() }
    val revealedExercises = remember { mutableStateMapOf<Int, Boolean>() }
    val expandedSections = remember {
        mutableStateMapOf(
            1 to true, 2 to true, 4 to true, 5 to true, 7 to true, 8 to true, 11 to true, 13 to true,
        )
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

    val flatLessons = course.allLessons
    val currentIdx = flatLessons.indexOfFirst { it.id == lesson.id }
    val nextLesson = if (currentIdx >= 0 && currentIdx + 1 < flatLessons.size) flatLessons[currentIdx + 1] else null

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(
            title = lesson.title,
            subtitle = "${course.title} · ~${lesson.durationMin} min · 14 sections",
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (showNarrator || voiceState.isSpeaking) colors.cyanMuted else colors.surface)
                        .border(1.dp, if (voiceState.isSpeaking) colors.cyan else colors.border, RoundedCornerShape(9.dp))
                        .clickable { showNarrator = !showNarrator },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Volume, "Listen to lesson", tint = if (voiceState.isSpeaking) colors.cyan else colors.textSecondary, modifier = Modifier.size(17.dp))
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
                        "Bookmark",
                        tint = if (isBookmarked) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.accentMuted)
                        .clickable { onOpenTutor(lesson.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Spark, "Ask AI Teacher", tint = colors.accent, modifier = Modifier.size(17.dp))
                }
            },
        )

        // Voice Narration Bar (real Android TTS + live sentence highlighting!)
        AnimatedVisibility(visible = showNarrator || voiceState.isSpeaking || voiceState.isPaused) {
            NexoraCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                padding = 12.dp,
                accentBorder = colors.cyan.copy(alpha = 0.4f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (voiceState.isSpeaking) NexoraIcons.Pause else NexoraIcons.Play,
                        contentDescription = "Play or pause narration",
                        tint = colors.cyan,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable {
                                when {
                                    voiceState.isSpeaking -> voice.pause()
                                    voiceState.isPaused -> voice.resume()
                                    else -> voice.speakSentences(narrationSentences, 0)
                                }
                            },
                    )
                    VoiceWaveform(
                        amplitude = voiceState.amplitude,
                        active = voiceState.isSpeaking,
                        height = 24.dp,
                        modifier = Modifier.weight(1f),
                    )
                    if (voiceState.isSpeaking || voiceState.isPaused) {
                        Icon(NexoraIcons.Stop, "Stop", tint = colors.error, modifier = Modifier.size(17.dp).clickable { voice.stopSpeaking() })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed:", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                        NexoraFilterChip(
                            label = "${spd}x",
                            selected = kotlin.math.abs(voiceState.speed - spd) < 0.05f,
                            onClick = {
                                voice.setSpeed(spd)
                                scope.launch { container.preferences.setVoicePrefs(spd, voiceState.selectedVoiceName) }
                            },
                        )
                    }
                }
                if (voiceState.activeSentenceIndex in narrationSentences.indices) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.cyanMuted)
                            .padding(9.dp),
                    ) {
                        Text(
                            text = narrationSentences[voiceState.activeSentenceIndex],
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                        )
                    }
                }
                if (voiceState.error != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(voiceState.error.orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.warning)
                }
            }
        }

        AnimatedVisibility(visible = showCompleteBanner) {
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(2200); showCompleteBanner = false }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.successMuted)
                    .border(1.dp, colors.success.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedCompletionBadge(completed = true)
                Text("Lesson marked complete! Progress saved locally.", style = MaterialTheme.typography.labelLarge, color = colors.success)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Law Jurisdiction & Disclaimer Banner (when applicable)
            if (lesson.jurisdiction.isNotBlank() || lesson.legalDisclaimer.isNotBlank()) {
                item(key = "law_notice") {
                    NexoraCard(accentBorder = colors.warning.copy(alpha = 0.45f), padding = 12.dp) {
                        if (lesson.jurisdiction.isNotBlank()) {
                            NexoraTag("Jurisdiction: ${lesson.jurisdiction}", color = colors.warning, containerColor = colors.warningMuted)
                            Spacer(Modifier.height(6.dp))
                        }
                        if (lesson.legalDisclaimer.isNotBlank()) {
                            Text(lesson.legalDisclaimer, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }

            // 1. Introduction
            item(key = "s1") {
                ExpandableLessonSection(1, "Introduction", expandedSections[1] == true, { expandedSections[1] = !(expandedSections[1] == true) }) {
                    NexoraMarkdownText(lesson.introduction, textColor = colors.textSecondary)
                }
            }
            // 2. Why This Topic Matters
            item(key = "s2") {
                ExpandableLessonSection(2, "Why This Topic Matters", expandedSections[2] == true, { expandedSections[2] = !(expandedSections[2] == true) }, colors.cyan) {
                    NexoraMarkdownText(lesson.whyItMatters, textColor = colors.textSecondary)
                }
            }
            // 3. Prerequisite Knowledge
            item(key = "s3") {
                ExpandableLessonSection(3, "Prerequisite Knowledge", expandedSections[3] == true, { expandedSections[3] = !(expandedSections[3] == true) }) {
                    lesson.prerequisites.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
                }
            }
            // 4. Core Concepts
            item(key = "s4") {
                ExpandableLessonSection(4, "Core Concepts", expandedSections[4] == true, { expandedSections[4] = !(expandedSections[4] == true) }, colors.accent) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lesson.keyConcepts.forEach { NexoraTag(it, color = colors.accent, containerColor = colors.accentMuted) }
                    }
                }
            }
            // 5. Detailed Explanation (+ ELI5 Switch!)
            item(key = "s5") {
                ExpandableLessonSection(5, "Detailed Explanation", expandedSections[5] == true, { expandedSections[5] = !(expandedSections[5] == true) }, colors.accent) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Explain Like I'm 5", style = MaterialTheme.typography.labelLarge, color = colors.warning)
                        Switch(checked = eli5Mode, onCheckedChange = { eli5Mode = it }, colors = SwitchDefaults.colors(checkedTrackColor = colors.accent))
                    }
                    Spacer(Modifier.height(8.dp))
                    NexoraMarkdownText(if (eli5Mode) lesson.eli5 else lesson.explanation, textColor = colors.textSecondary)
                }
            }
            // 6. Real-World Examples
            item(key = "s6") {
                ExpandableLessonSection(6, "Real-World Examples", expandedSections[6] == true, { expandedSections[6] = !(expandedSections[6] == true) }, colors.success) {
                    lesson.realWorldApps.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
                }
            }
            // 7. Visual Explanation + Interactive Labs
            if (lesson.diagram != null || lesson.simulation != null || lesson.codeTrace.isNotEmpty()) {
                item(key = "s7") {
                    ExpandableLessonSection(7, "Visual & Interactive Explanation", expandedSections[7] == true, { expandedSections[7] = !(expandedSections[7] == true) }, colors.cyan) {
                        lesson.diagram?.let {
                            InteractiveDiagramCard(it)
                            Spacer(Modifier.height(10.dp))
                        }
                        lesson.simulation?.let {
                            InteractiveSimulationCard(it)
                            Spacer(Modifier.height(10.dp))
                        }
                        if (lesson.codeTrace.isNotEmpty()) {
                            CodeExecutionTracer(lesson.codeTrace)
                        }
                    }
                }
            }
            // 8. Worked Example
            item(key = "s8") {
                ExpandableLessonSection(8, "Worked Example", expandedSections[8] == true, { expandedSections[8] = !(expandedSections[8] == true) }, colors.cyan) {
                    Text(lesson.exampleTitle, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.codeBg)
                            .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            lesson.exampleBody,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = androidx.compose.ui.graphics.Color(0xFFE6EAF2),
                        )
                    }
                    if (lesson.exampleWalkthrough.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        lesson.exampleWalkthrough.forEachIndexed { i, step ->
                            NexoraMarkdownText("${i + 1}. $step", textColor = colors.textSecondary)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }
            // 9. Common Misconceptions
            item(key = "s9") {
                ExpandableLessonSection(9, "Common Misconceptions", expandedSections[9] == true, { expandedSections[9] = !(expandedSections[9] == true) }, colors.warning) {
                    lesson.misconceptions.forEach { m ->
                        NexoraMarkdownText("• $m", textColor = colors.textSecondary)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
            // 10. Practical Application
            item(key = "s10") {
                ExpandableLessonSection(10, "Practical Application", expandedSections[10] == true, { expandedSections[10] = !(expandedSections[10] == true) }, colors.success) {
                    NexoraMarkdownText(lesson.practicalApplication, textColor = colors.textSecondary)
                }
            }
            // 11. Knowledge Check
            if (lesson.knowledgeChecks.isNotEmpty()) {
                item(key = "s11") {
                    ExpandableLessonSection(11, "Knowledge Check", expandedSections[11] == true, { expandedSections[11] = !(expandedSections[11] == true) }, colors.accent) {
                        lesson.knowledgeChecks.forEach { q ->
                            val picked = selectedChecks[q.id] ?: -1
                            val showHint = revealedHints[q.id] == true
                            Text(q.prompt, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            q.options.forEachIndexed { idx, opt ->
                                val isChosen = picked == idx
                                val isRight = idx == q.correctIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                picked >= 0 && isRight -> colors.successMuted
                                                isChosen && !isRight -> colors.errorMuted
                                                else -> colors.surfaceInset
                                            },
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                picked >= 0 && isRight -> colors.success
                                                isChosen && !isRight -> colors.error
                                                else -> colors.border
                                            },
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable { selectedChecks[q.id] = idx }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text("${'A' + idx}. $opt", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                }
                            }
                            if (picked < 0 && q.hint.isNotBlank()) {
                                Text(
                                    if (showHint) "Hint: ${q.hint}" else "Need a hint?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.warning,
                                    modifier = Modifier.padding(top = 6.dp).clickable { revealedHints[q.id] = true },
                                )
                            }
                            if (picked >= 0) {
                                Text(
                                    q.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (picked == q.correctIndex) colors.success else colors.textSecondary,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
            // 12. Practice Exercises
            item(key = "s12") {
                ExpandableLessonSection(12, "Practice Exercises", expandedSections[12] == true, { expandedSections[12] = !(expandedSections[12] == true) }, colors.cyan) {
                    lesson.practiceExercises.forEachIndexed { idx, ex ->
                        val showSol = revealedExercises[idx] == true
                        NexoraMarkdownText("**Exercise ${idx + 1}:** ${ex.prompt}", textColor = colors.textPrimary)
                        if (ex.hint.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Hint: ${ex.hint}", style = MaterialTheme.typography.bodySmall, color = colors.warning)
                        }
                        Spacer(Modifier.height(6.dp))
                        NexoraSecondaryButton(if (showSol) "Hide solution" else "Reveal sample solution", onClick = { revealedExercises[idx] = !showSol })
                        if (showSol) {
                            Spacer(Modifier.height(6.dp))
                            NexoraMarkdownText(ex.sampleSolution, textColor = colors.textSecondary)
                        }
                        if (idx < lesson.practiceExercises.lastIndex) {
                            Spacer(Modifier.height(10.dp)); NexoraDivider(); Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
            // 13. Summary
            item(key = "s13") {
                ExpandableLessonSection(13, "Summary & Revision Notes", expandedSections[13] == true, { expandedSections[13] = !(expandedSections[13] == true) }, colors.success) {
                    lesson.revisionNotes.forEach { n ->
                        Row(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text("→ ", color = colors.cyan, fontWeight = FontWeight.Bold)
                            Text(n, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                    }
                }
            }
            // 14. Further Learning & References
            item(key = "s14") {
                ExpandableLessonSection(14, "Further Learning & References", expandedSections[14] == true, { expandedSections[14] = !(expandedSections[14] == true) }) {
                    lesson.furtherLearning.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
                    if (lesson.authoritativeRefs.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        NexoraDivider()
                        Spacer(Modifier.height(8.dp))
                        Text("Authoritative dated references", style = MaterialTheme.typography.labelLarge, color = colors.warning)
                        lesson.authoritativeRefs.forEach { refLine ->
                            Text("• $refLine", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }

            // Personal Notes
            item(key = "notes") {
                NexoraCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Personal note", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        if (lessonNotes.isNotEmpty()) {
                            Text("${lessonNotes.size} saved", style = MaterialTheme.typography.labelMedium, color = colors.accent, modifier = Modifier.clickable { onOpenNotes() })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it; noteSavedBanner = false },
                        placeholder = { Text("Capture a takeaway in your own words…", color = colors.textTertiary) },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(9.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceInset,
                            unfocusedContainerColor = colors.surfaceInset,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexoraSecondaryButton("Save note", enabled = noteDraft.isNotBlank(), onClick = {
                            scope.launch {
                                container.progress.saveNote(lessonId = lesson.id, courseId = course.id, title = lesson.title, content = noteDraft)
                                noteDraft = ""
                                noteSavedBanner = true
                            }
                        })
                        if (noteSavedBanner) Text("Saved to Notes.", style = MaterialTheme.typography.bodySmall, color = colors.success)
                    }
                }
            }

            // Actions
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraSecondaryButton(
                        text = "Ask AI Personal Teacher (7 modes)",
                        icon = NexoraIcons.Spark,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenTutor(lesson.id) },
                    )
                    NexoraPrimaryButton(
                        text = if (isCompleted) "Completed ✓" else "Mark lesson complete",
                        containerColor = if (isCompleted) colors.success else colors.accent,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val score = lesson.knowledgeChecks.count { selectedChecks[it.id] == it.correctIndex }
                            val pct = if (lesson.knowledgeChecks.isEmpty()) 100 else (score * 100) / lesson.knowledgeChecks.size
                            scope.launch {
                                container.progress.setLessonCompleted(course.id, lesson.id, !isCompleted, pct)
                                if (!isCompleted) showCompleteBanner = true
                            }
                        },
                    )
                    if (nextLesson != null) {
                        NexoraSecondaryButton("Next lesson: ${nextLesson.title}", icon = NexoraIcons.ArrowRight, modifier = Modifier.fillMaxWidth(), onClick = { onOpenLesson(nextLesson.id) })
                    } else if (course.finalAssessment.isNotEmpty()) {
                        NexoraSecondaryButton("Take final assessment", icon = NexoraIcons.Target, modifier = Modifier.fillMaxWidth(), onClick = { onOpenAssessment(course.id, null) })
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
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
