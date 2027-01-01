package com.nexora.learning.feature.course

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.ChatMessageEntity
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.designsystem.AiOrbState
import com.nexora.learning.core.designsystem.AnimatedCompletionBadge
import com.nexora.learning.core.designsystem.CodeExecutionTracer
import com.nexora.learning.core.designsystem.InteractiveDiagramCard
import com.nexora.learning.core.designsystem.InteractiveSimulationCard
import com.nexora.learning.core.designsystem.NexoraAiOrb3D
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraDivider
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMarkdownText
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.SkeletonBlock
import com.nexora.learning.core.designsystem.TypingIndicatorDots
import com.nexora.learning.core.engine.GeneratedLearnPayload
import com.nexora.learning.core.engine.GeneratedPracticePayload
import com.nexora.learning.core.engine.GeneratedQuizPayload
import com.nexora.learning.core.engine.LearningDifficulty
import com.nexora.learning.core.engine.LessonQuizGrader
import com.nexora.learning.core.engine.LessonQuizItem
import com.nexora.learning.core.engine.QuizEvalResult
import com.nexora.learning.core.voice.VoiceController
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.model.Lesson
import com.nexora.learning.data.repository.AiConnectionMode
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// STAGE 1 — LEARN
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearnStageView(
    course: Course,
    chapterTitle: String,
    lesson: Lesson,
    progress: LessonProgressEntity?,
    difficulty: LearningDifficulty,
    aiMode: AiConnectionMode,
    container: AppContainer,
    voice: VoiceController,
    showNarrator: Boolean,
    onChangeDifficulty: (LearningDifficulty) -> Unit,
    onCompleteLearning: () -> Unit,
    onGoToPractice: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val isLearnDone = progress?.learnCompleted == true || progress?.completed == true

    var payload by remember(lesson.id, difficulty) { mutableStateOf<GeneratedLearnPayload?>(null) }
    var loading by remember(lesson.id, difficulty) { mutableStateOf(true) }
    var notice by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var sectionIndex by remember(lesson.id) {
        mutableIntStateOf((progress?.learnSectionIndex ?: 0).coerceAtLeast(0))
    }
    var extraAidKind by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }
    var extraAidText by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }
    var extraAidLoading by remember(lesson.id, difficulty) { mutableStateOf(false) }
    var extraAidNotice by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }

    fun loadStudyAid(kind: String, force: Boolean = false) {
        if (extraAidLoading) return
        extraAidKind = kind
        extraAidLoading = true
        extraAidNotice = null
        scope.launch {
            val res = container.lessonAi.generateExtraStudyAid(
                course = course,
                chapterTitle = chapterTitle,
                lesson = lesson,
                difficulty = difficulty,
                kind = kind,
                forceRefresh = force,
            )
            extraAidText = res.payload
            extraAidNotice = res.notice
            extraAidLoading = false
        }
    }

    LaunchedEffect(lesson.id, difficulty, refreshNonce) {
        loading = true
        notice = null
        val res = container.lessonAi.getOrGenerateLearnContent(
            course = course,
            chapterTitle = chapterTitle,
            lesson = lesson,
            difficulty = difficulty,
            forceRefresh = refreshNonce > 0,
        )
        payload = res.payload
        notice = res.notice
        if (sectionIndex > res.payload.sections.lastIndex) {
            sectionIndex = 0
        }
        loading = false
    }

    LaunchedEffect(sectionIndex, difficulty) {
        if (!loading && payload != null) {
            container.progress.saveLearnProgress(course.id, lesson.id, sectionIndex, difficulty.label)
        }
    }

    val sections = payload?.sections.orEmpty()
    val activeIdx = sectionIndex.coerceIn(0, (sections.size - 1).coerceAtLeast(0))
    val activeSection = sections.getOrNull(activeIdx)
    val isLastSection = sections.isNotEmpty() && activeIdx >= sections.lastIndex

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Difficulty + AI status row (minimal, clean)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LearningDifficulty.entries) { diff ->
                            NexoraFilterChip(
                                label = diff.label,
                                selected = diff == difficulty,
                                onClick = {
                                    onChangeDifficulty(diff)
                                    refreshNonce = 0
                                },
                            )
                        }
                    }
                    if (aiMode != AiConnectionMode.UNCONFIGURED) {
                        Text(
                            text = if (payload?.source == "gemini") "AI · Refresh" else "Enhance AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !loading) { refreshNonce += 1 }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    } else {
                        Text(
                            text = "Built-in",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                    }
                }

                // Section progress indicator
                if (sections.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Section ${activeIdx + 1} of ${sections.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = when (payload?.source) {
                                    "gemini" -> "Gemini AI"
                                    "backend" -> "Server AI"
                                    "saved" -> "Saved offline"
                                    "unavailable" -> "Needs AI / Internet"
                                    else -> "~${lesson.durationMin} min"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (payload?.source == "unavailable") colors.warning else colors.accentSecondary,
                            )
                        }
                        NexoraProgressBar(
                            progress = (activeIdx + 1).toFloat() / sections.size.coerceAtLeast(1),
                            color = colors.accent,
                            height = 5.dp,
                        )
                    }
                }

                if (showNarrator && activeSection != null) {
                    val textToRead = "${activeSection.title}. ${activeSection.body}. ${activeSection.bullets.joinToString(". ")}"
                    LessonNarrationStrip(voice = voice, text = textToRead)
                }

                if (!notice.isNullOrBlank()) {
                    InlineNoticeBanner(
                        message = notice.orEmpty(),
                        actionLabel = if (aiMode != AiConnectionMode.UNCONFIGURED) "Retry" else "API Setup",
                        onAction = {
                            if (aiMode != AiConnectionMode.UNCONFIGURED) refreshNonce += 1 else onOpenGeminiSettings()
                        },
                    )
                }

                if (loading) {
                    NexoraCard(padding = 20.dp) {
                        SkeletonBlock(height = 24.dp, modifier = Modifier.fillMaxWidth(0.6f))
                        Spacer(Modifier.height(14.dp))
                        SkeletonBlock(height = 14.dp)
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(height = 14.dp, modifier = Modifier.fillMaxWidth(0.9f))
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(height = 14.dp, modifier = Modifier.fillMaxWidth(0.75f))
                        Spacer(Modifier.height(16.dp))
                        SkeletonBlock(height = 68.dp)
                    }
                } else if (sections.isEmpty()) {
                    NexoraCard(elevated = true, accentBorder = colors.warning.copy(alpha = 0.45f), padding = 20.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(NexoraIcons.Warning, null, tint = colors.warning, modifier = Modifier.size(22.dp))
                            Text("Lesson content not generated yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            notice ?: "Connect to the internet with a verified Gemini model to generate this lesson.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton("Retry", icon = NexoraIcons.Refresh, modifier = Modifier.weight(1f), onClick = { refreshNonce += 1 })
                            NexoraSecondaryButton("AI Setup", onClick = onOpenGeminiSettings)
                        }
                    }
                } else if (activeSection != null) {
                    // Law jurisdiction banner when relevant on overview
                    if (activeIdx == 0 && (lesson.jurisdiction.isNotBlank() || lesson.legalDisclaimer.isNotBlank())) {
                        NexoraCard(accentBorder = colors.warning.copy(alpha = 0.45f), padding = 12.dp) {
                            if (lesson.jurisdiction.isNotBlank()) {
                                NexoraTag("Jurisdiction: ${lesson.jurisdiction}", color = colors.warning, containerColor = colors.warningMuted)
                                Spacer(Modifier.height(4.dp))
                            }
                            if (lesson.legalDisclaimer.isNotBlank()) {
                                Text(lesson.legalDisclaimer, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                        }
                    }

                    NexoraCard(padding = 20.dp) {
                        NexoraTag(
                            text = when (activeSection.kind.uppercase()) {
                                "OVERVIEW" -> "STEP 1 · OVERVIEW"
                                "CONCEPT" -> "CORE CONCEPT · ${difficulty.label.uppercase()}"
                                "EXAMPLE" -> "WORKED EXAMPLE"
                                "VISUAL" -> "INTERACTIVE MODEL"
                                "TAKEAWAYS" -> "SUMMARY & TAKEAWAYS"
                                else -> "LESSON SECTION"
                            },
                            color = colors.accent,
                            containerColor = colors.accentMuted,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = activeSection.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(12.dp))
                        NexoraMarkdownText(markdown = activeSection.body, textColor = colors.textSecondary)

                        if (activeSection.codeSnippet.isNotBlank()) {
                            Spacer(Modifier.height(14.dp))
                            val snippetLines = activeSection.codeSnippet.lines()
                            var runOutput by remember(activeSection.codeSnippet) { mutableStateOf<String?>(null) }
                            // Screen 4 nex.png numbered dark code block
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.codeBg)
                                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column {
                                    snippetLines.indices.forEach { lineIdx ->
                                        Text(
                                            text = "${lineIdx + 1}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = colors.textTertiary,
                                        )
                                    }
                                }
                                Text(
                                    text = com.nexora.learning.core.designsystem.highlightGenericCode(activeSection.codeSnippet),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (activeSection.codeSnippet.contains("print(") || activeSection.codeSnippet.contains("def ")) {
                                Spacer(Modifier.height(10.dp))
                                // Screen 4 nex.png Try It Yourself outlined orange button card
                                NexoraCard(elevated = true, padding = 14.dp) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(NexoraIcons.Play, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Text("Try It Yourself", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("Run the snippet inside the bounded offline Python runner.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Spacer(Modifier.height(10.dp))
                                    NexoraSecondaryButton(
                                        text = ">_  Run Code",
                                        accentOutline = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            val exec = com.nexora.learning.core.engine.SafeCodeEvaluator.runPythonTests(activeSection.codeSnippet, "__script__", emptyList())
                                            runOutput = if (exec.error != null) "Error: ${exec.error}" else exec.stdout.ifBlank { "(Executed cleanly — no printed output)" }
                                        },
                                    )
                                    if (!runOutput.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(runOutput.orEmpty(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = colors.accentSecondary)
                                    }
                                }
                            }
                        }

                        // Screen 4 nex.png Quick Tip card
                        val quickTipText = container.curriculum.lessonEntity(lesson.id)?.quickTip.orEmpty()
                        if (quickTipText.isNotBlank() && activeIdx == 0) {
                            Spacer(Modifier.height(12.dp))
                            NexoraCard(elevated = true, accentBorder = colors.accent.copy(alpha = 0.35f), padding = 14.dp) {
                                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(NexoraIcons.Lightbulb, null, tint = colors.accentSecondary, modifier = Modifier.size(20.dp))
                                    Column {
                                        Text("Quick Tip", style = MaterialTheme.typography.titleMedium, color = colors.accentSecondary)
                                        Spacer(Modifier.height(2.dp))
                                        Text(quickTipText, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    }
                                }
                            }
                        }

                        if (activeSection.walkthroughSteps.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Text("Step-by-step walkthrough", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                            Spacer(Modifier.height(8.dp))
                            activeSection.walkthroughSteps.forEachIndexed { i, step ->
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(colors.cyanMuted),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = colors.cyan, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    NexoraMarkdownText(step, textColor = colors.textPrimary, modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (activeSection.bullets.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            NexoraDivider()
                            Spacer(Modifier.height(12.dp))
                            if (activeSection.kind.equals("CONCEPT", ignoreCase = true)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    activeSection.bullets.forEach {
                                        NexoraTag(it, color = colors.cyan, containerColor = colors.cyanMuted)
                                    }
                                }
                            } else {
                                activeSection.bullets.forEach { b ->
                                    Row(modifier = Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                                        Text("• ", color = colors.success, fontWeight = FontWeight.Bold)
                                        Text(b, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        if (activeSection.includeVisuals) {
                            Spacer(Modifier.height(14.dp))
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

                    // Show diagram/lab nicely if AI returned sections without includeVisuals on the example step
                    if (!activeSection.includeVisuals && activeSection.kind.equals("EXAMPLE", ignoreCase = true) &&
                        sections.none { it.includeVisuals } && (lesson.diagram != null || lesson.simulation != null)
                    ) {
                        lesson.diagram?.let { InteractiveDiagramCard(it) }
                        lesson.simulation?.let { InteractiveSimulationCard(it) }
                    }

                    // Quiet contextual AI helpers for extra worked examples or quick revision summary
                    if (activeSection.kind.uppercase() in setOf("EXAMPLE", "TAKEAWAYS") || isLastSection) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraFilterChip(
                                label = "More examples",
                                selected = extraAidKind == "EXAMPLES" && extraAidText != null,
                                onClick = { loadStudyAid("EXAMPLES") },
                            )
                            NexoraFilterChip(
                                label = "Quick summary",
                                selected = extraAidKind == "SUMMARY" && extraAidText != null,
                                onClick = { loadStudyAid("SUMMARY") },
                            )
                        }
                        if (extraAidLoading || extraAidText != null) {
                            NexoraCard(accentBorder = colors.cyan.copy(alpha = 0.35f), padding = 16.dp) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (extraAidKind == "SUMMARY") "Generated Summary" else "Extra Worked Examples",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.cyan,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (!extraAidLoading && extraAidKind != null) {
                                            Text(
                                                "Refresh",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.accent,
                                                modifier = Modifier.clickable { loadStudyAid(extraAidKind!!, force = true) },
                                            )
                                        }
                                        Text(
                                            "Hide",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textTertiary,
                                            modifier = Modifier.clickable { extraAidText = null; extraAidKind = null; extraAidNotice = null },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                if (extraAidLoading) {
                                    SkeletonBlock(height = 14.dp)
                                    Spacer(Modifier.height(6.dp))
                                    SkeletonBlock(height = 14.dp, modifier = Modifier.fillMaxWidth(0.8f))
                                } else {
                                    if (!extraAidNotice.isNullOrBlank()) {
                                        Text(extraAidNotice.orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.warning)
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    NexoraMarkdownText(extraAidText.orEmpty(), textColor = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        // Clean pinned bottom action bar
        StageBottomBar {
            if (activeIdx > 0) {
                NexoraSecondaryButton(
                    text = "Previous",
                    onClick = { sectionIndex = (activeIdx - 1).coerceAtLeast(0) },
                )
            }
            if (!isLastSection && !loading) {
                NexoraPrimaryButton(
                    text = "Next section",
                    icon = NexoraIcons.ArrowRight,
                    modifier = Modifier.weight(1f),
                    onClick = { sectionIndex = (activeIdx + 1).coerceAtMost(sections.lastIndex) },
                )
            } else {
                NexoraPrimaryButton(
                    text = if (isLearnDone) "Go to Practice" else "Complete Learning",
                    icon = if (isLearnDone) NexoraIcons.ArrowRight else NexoraIcons.CheckCircle,
                    containerColor = if (isLearnDone) colors.success else colors.accent,
                    enabled = !loading && sections.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        scope.launch {
                            if (isLearnDone) onGoToPractice() else onCompleteLearning()
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// STAGE 2 — PRACTICE
// ---------------------------------------------------------------------------
@Composable
fun PracticeStageView(
    course: Course,
    chapterTitle: String,
    lesson: Lesson,
    progress: LessonProgressEntity?,
    difficulty: LearningDifficulty,
    aiMode: AiConnectionMode,
    container: AppContainer,
    onCompletePractice: (correct: Int, total: Int) -> Unit,
    onGoToQuestions: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val practiceBank = remember { container.curriculum.practiceItems() }
    val alreadyDone = progress?.practiceCompleted == true || progress?.completed == true

    var payload by remember(lesson.id, difficulty) { mutableStateOf<GeneratedPracticePayload?>(null) }
    var loading by remember(lesson.id, difficulty) { mutableStateOf(true) }
    var notice by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    var currentIdx by remember(lesson.id, refreshNonce) { mutableIntStateOf(0) }
    var evaluating by remember { mutableStateOf(false) }
    val results = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, QuizEvalResult>() }
    val selectedOptions = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, Int>() }
    val textAnswers = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, String>() }
    val hintsVisible = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, Boolean>() }
    val solutionsVisible = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(lesson.id, difficulty, refreshNonce) {
        loading = true
        notice = null
        val res = container.lessonAi.getOrGeneratePracticeSet(
            course = course,
            chapterTitle = chapterTitle,
            lesson = lesson,
            difficulty = difficulty,
            practiceBank = practiceBank,
            forceRefresh = refreshNonce > 0,
        )
        payload = res.payload
        notice = res.notice
        loading = false
    }

    val items = payload?.items.orEmpty()
    val activeItem = items.getOrNull(currentIdx.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val answeredCount = items.count { it.id in results }
    val correctCount = items.count { results[it.id]?.correct == true }
    val allAnswered = items.isNotEmpty() && answeredCount >= items.size

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(
                            text = if (items.isEmpty()) "Practice" else "Exercise ${currentIdx + 1} of ${items.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "$correctCount correct · $answeredCount completed",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        activeItem?.let {
                            val (badgeColor, badgeBg) = when (it.difficulty.lowercase()) {
                                "easy" -> colors.success to colors.successMuted
                                "hard" -> colors.warning to colors.warningMuted
                                else -> colors.cyan to colors.cyanMuted
                            }
                            NexoraTag(it.difficulty, color = badgeColor, containerColor = badgeBg)
                        }
                        if (aiMode != AiConnectionMode.UNCONFIGURED) {
                            Icon(
                                NexoraIcons.Refresh,
                                contentDescription = "Regenerate practice",
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(enabled = !loading) { refreshNonce += 1 },
                            )
                        }
                    }
                }

                if (items.isNotEmpty()) {
                    NexoraProgressBar(
                        progress = answeredCount.toFloat() / items.size.coerceAtLeast(1),
                        color = colors.cyan,
                        height = 5.dp,
                    )
                }

                if (!notice.isNullOrBlank()) {
                    InlineNoticeBanner(
                        message = notice.orEmpty(),
                        actionLabel = if (aiMode != AiConnectionMode.UNCONFIGURED) "Retry" else "API Setup",
                        onAction = {
                            if (aiMode != AiConnectionMode.UNCONFIGURED) refreshNonce += 1 else onOpenGeminiSettings()
                        },
                    )
                }

                if (loading) {
                    NexoraCard(padding = 20.dp) {
                        SkeletonBlock(height = 20.dp, modifier = Modifier.fillMaxWidth(0.75f))
                        Spacer(Modifier.height(14.dp))
                        SkeletonBlock(height = 46.dp)
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(height = 46.dp)
                    }
                } else if (items.isEmpty()) {
                    NexoraCard(elevated = true, accentBorder = colors.warning.copy(alpha = 0.45f), padding = 20.dp) {
                        Text("Practice exercises unavailable", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(notice ?: "Connect to the internet with a verified Gemini model to generate practice exercises.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton("Retry", icon = NexoraIcons.Refresh, modifier = Modifier.weight(1f), onClick = { refreshNonce += 1 })
                            NexoraSecondaryButton("AI Setup", onClick = onOpenGeminiSettings)
                        }
                    }
                } else if (activeItem != null) {
                    val eval = results[activeItem.id]
                    val chosen = selectedOptions[activeItem.id] ?: -1
                    val draft = textAnswers[activeItem.id].orEmpty()
                    val showHint = hintsVisible[activeItem.id] == true
                    val showSol = solutionsVisible[activeItem.id] == true

                    NexoraCard(padding = 20.dp) {
                        NexoraTag(
                            text = when (activeItem.type.uppercase()) {
                                "FILL_BLANK" -> "FILL IN THE BLANK"
                                "SHORT_ANSWER" -> "APPLICATION PROMPT"
                                else -> "CONCEPT CHECK"
                            },
                            color = colors.cyan,
                            containerColor = colors.cyanMuted,
                        )
                        Spacer(Modifier.height(12.dp))
                        NexoraMarkdownText(activeItem.prompt, textColor = colors.textPrimary)
                        Spacer(Modifier.height(16.dp))

                        if (activeItem.type.uppercase() == "MCQ" && activeItem.options.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                activeItem.options.forEachIndexed { idx, opt ->
                                    val isChosen = chosen == idx
                                    val isRight = idx == activeItem.correctIndex
                                    val bg = when {
                                        eval != null && isRight -> colors.successMuted
                                        eval != null && isChosen && !isRight -> colors.errorMuted
                                        isChosen -> colors.accentMuted
                                        else -> colors.surfaceInset
                                    }
                                    val border = when {
                                        eval != null && isRight -> colors.success
                                        eval != null && isChosen && !isRight -> colors.error
                                        isChosen -> colors.accent
                                        else -> colors.border
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bg)
                                            .border(1.dp, border, RoundedCornerShape(10.dp))
                                            .clickable(enabled = eval == null) { selectedOptions[activeItem.id] = idx }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${'A' + idx}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(12.dp))
                                        Text(opt, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { textAnswers[activeItem.id] = it },
                                placeholder = {
                                    Text(
                                        if (activeItem.type == "FILL_BLANK") "Type the missing concept…" else "Write your short response…",
                                        color = colors.textTertiary,
                                    )
                                },
                                enabled = eval == null,
                                minLines = if (activeItem.type == "FILL_BLANK") 1 else 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = nexoraFieldColors(),
                            )
                        }

                        if (eval == null && activeItem.hint.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            if (showHint) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.warningMuted)
                                        .padding(10.dp),
                                ) {
                                    Icon(NexoraIcons.Lightbulb, null, tint = colors.warning, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(activeItem.hint, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                }
                            } else {
                                Text(
                                    text = "Need a hint?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.warning,
                                    modifier = Modifier.clickable { hintsVisible[activeItem.id] = true },
                                )
                            }
                        }
                    }

                    // Instant feedback card
                    if (eval != null) {
                        NexoraCard(
                            accentBorder = if (eval.correct) colors.success else colors.warning,
                            padding = 16.dp,
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        if (eval.correct) NexoraIcons.CheckCircle else NexoraIcons.Info,
                                        contentDescription = null,
                                        tint = if (eval.correct) colors.success else colors.warning,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = if (eval.correct) "Great work!" else "Let's review why",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (eval.correct) colors.success else colors.warning,
                                    )
                                }
                                if (activeItem.type.equals("SHORT_ANSWER", ignoreCase = true)) {
                                    NexoraTag(
                                        text = if (eval.gradedByAi) "AI Graded" else "Local Rubric",
                                        color = if (eval.gradedByAi) colors.cyan else colors.textTertiary,
                                        containerColor = if (eval.gradedByAi) colors.cyanMuted else colors.surfaceElevated,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            NexoraMarkdownText(eval.feedback, textColor = colors.textSecondary)

                            if (activeItem.solutionSteps.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = if (showSol) "Hide solution steps" else "Show step-by-step solution",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.cyan,
                                    modifier = Modifier.clickable { solutionsVisible[activeItem.id] = !showSol },
                                )
                                if (showSol) {
                                    Spacer(Modifier.height(6.dp))
                                    activeItem.solutionSteps.forEachIndexed { idx, s ->
                                        Text("${idx + 1}. $s", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        StageBottomBar {
            if (currentIdx > 0) {
                NexoraSecondaryButton("Previous", onClick = { currentIdx -= 1 })
            }
            val item = activeItem
            val eval = item?.let { results[it.id] }
            when {
                item == null -> {
                    NexoraPrimaryButton("Continue", enabled = false, modifier = Modifier.weight(1f), onClick = {})
                }
                eval == null -> {
                    val canSubmit = if (item.type.uppercase() == "MCQ" && item.options.isNotEmpty()) {
                        (selectedOptions[item.id] ?: -1) >= 0
                    } else {
                        textAnswers[item.id].orEmpty().isNotBlank()
                    }
                    NexoraPrimaryButton(
                        text = if (evaluating) "Evaluating…" else "Check answer",
                        enabled = canSubmit && !loading && !evaluating,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (item.type.equals("SHORT_ANSWER", ignoreCase = true)) {
                                evaluating = true
                                scope.launch {
                                    val res = container.lessonAi.evaluateShortAnswer(
                                        course = course,
                                        lesson = lesson,
                                        difficulty = difficulty,
                                        prompt = item.prompt,
                                        expectedExplanation = item.explanation,
                                        keywords = item.keywords,
                                        acceptedAnswers = item.acceptedAnswers,
                                        userAnswer = textAnswers[item.id].orEmpty(),
                                    )
                                    results[item.id] = res
                                    evaluating = false
                                    val newAnswered = items.count { it.id in results }
                                    val newCorrect = items.count { results[it.id]?.correct == true }
                                    container.progress.updatePracticeProgress(course.id, lesson.id, newAnswered, newCorrect, items.size)
                                    container.progress.recordPracticeAttempt(
                                        questionId = item.id,
                                        subjectId = course.id,
                                        questionType = item.type,
                                        difficulty = item.difficulty,
                                        correct = res.correct,
                                        hintsUsed = if (hintsVisible[item.id] == true) 1 else 0,
                                        userAnswer = textAnswers[item.id].orEmpty(),
                                    )
                                    container.aiCourses.recordUserAnswer(course.id, lesson.id, item.id, "PRACTICE", textAnswers[item.id].orEmpty(), res.correct, res.scorePercent, res.feedback)
                                }
                            } else {
                                val res = LessonQuizGrader.gradePracticeItem(
                                    item = item,
                                    selectedOption = selectedOptions[item.id] ?: -1,
                                    textInput = textAnswers[item.id].orEmpty(),
                                )
                                results[item.id] = res
                                val newAnswered = items.count { it.id in results }
                                val newCorrect = items.count { results[it.id]?.correct == true }
                                val ansText = if (item.options.isNotEmpty()) item.options.getOrElse(selectedOptions[item.id] ?: -1) { "" } else textAnswers[item.id].orEmpty()
                                scope.launch {
                                    container.progress.updatePracticeProgress(course.id, lesson.id, newAnswered, newCorrect, items.size)
                                    container.progress.recordPracticeAttempt(
                                        questionId = item.id,
                                        subjectId = course.id,
                                        questionType = item.type,
                                        difficulty = item.difficulty,
                                        correct = res.correct,
                                        hintsUsed = if (hintsVisible[item.id] == true) 1 else 0,
                                        userAnswer = ansText,
                                    )
                                    container.aiCourses.recordUserAnswer(course.id, lesson.id, item.id, "PRACTICE", ansText, res.correct, res.scorePercent, res.feedback)
                                }
                            }
                        },
                    )
                }
                currentIdx < items.lastIndex -> {
                    NexoraPrimaryButton(
                        text = "Next exercise",
                        icon = NexoraIcons.ArrowRight,
                        modifier = Modifier.weight(1f),
                        onClick = { currentIdx += 1 },
                    )
                }
                allAnswered -> {
                    NexoraPrimaryButton(
                        text = if (alreadyDone) "Go to Questions" else "Continue to Questions",
                        icon = NexoraIcons.ArrowRight,
                        containerColor = colors.success,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (alreadyDone) onGoToQuestions() else onCompletePractice(correctCount, items.size)
                        },
                    )
                }
                else -> {
                    val firstUnanswered = items.indexOfFirst { it.id !in results }.coerceAtLeast(0)
                    NexoraPrimaryButton(
                        text = "Finish remaining",
                        modifier = Modifier.weight(1f),
                        onClick = { currentIdx = firstUnanswered },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// STAGE 3 — QUESTIONS (One at a time + MCQ / Multi-select / True-False / Short Answer + Summary)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionsStageView(
    course: Course,
    chapterTitle: String,
    lesson: Lesson,
    progress: LessonProgressEntity?,
    difficulty: LearningDifficulty,
    aiMode: AiConnectionMode,
    container: AppContainer,
    onCompleteQuestions: (correct: Int, total: Int, mistakes: List<String>) -> Unit,
    onGoToDoubts: (mistakes: List<String>) -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val practiceBank = remember { container.curriculum.practiceItems() }
    val alreadyDone = progress?.questionsCompleted == true || progress?.completed == true

    var payload by remember(lesson.id, difficulty) { mutableStateOf<GeneratedQuizPayload?>(null) }
    var loading by remember(lesson.id, difficulty) { mutableStateOf(true) }
    var notice by remember(lesson.id, difficulty) { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    var currentIdx by remember(lesson.id, refreshNonce) { mutableIntStateOf(0) }
    var showSummary by remember(lesson.id, refreshNonce) { mutableStateOf(false) }
    var grading by remember { mutableStateOf(false) }

    val selectedMap = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, Set<Int>>() }
    val textMap = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, String>() }
    val evalMap = remember(lesson.id, refreshNonce) { mutableStateMapOf<String, QuizEvalResult>() }

    LaunchedEffect(lesson.id, difficulty, refreshNonce) {
        loading = true
        notice = null
        val res = container.lessonAi.getOrGenerateQuestionSet(
            course = course,
            chapterTitle = chapterTitle,
            lesson = lesson,
            difficulty = difficulty,
            practiceBank = practiceBank,
            forceRefresh = refreshNonce > 0,
        )
        payload = res.payload
        notice = res.notice
        loading = false
    }

    val questions = payload?.items.orEmpty()
    val activeQ = questions.getOrNull(currentIdx.coerceIn(0, (questions.size - 1).coerceAtLeast(0)))
    val correctCount = questions.count { evalMap[it.id]?.correct == true }
    val missedList = questions.filter { evalMap[it.id]?.correct == false }.map { q ->
        "Missed (${q.type}): ${q.prompt.take(100)} — ${q.explanation.take(120)}"
    }

    if (showSummary && questions.isNotEmpty()) {
        val pct = (correctCount * 100) / questions.size.coerceAtLeast(1)
        val byType = questions.groupBy { it.type.uppercase() }

        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NexoraCard(
                        accentBorder = if (pct >= 70) colors.success else colors.warning,
                        padding = 22.dp,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnimatedCompletionBadge(completed = pct >= 70)
                            Column {
                                Text(
                                    text = if (pct >= 70) "Strong Understanding" else "Good Effort — Review Below",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "$correctCount of ${questions.size} correct ($pct%)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (pct >= 70) colors.success else colors.warning,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        NexoraProgressBar(
                            progress = correctCount.toFloat() / questions.size.coerceAtLeast(1),
                            color = if (pct >= 70) colors.success else colors.warning,
                            height = 7.dp,
                        )
                        Spacer(Modifier.height(14.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            byType.forEach { (type, list) ->
                                val ok = list.count { evalMap[it.id]?.correct == true }
                                NexoraTag(
                                    text = "${formatQuestionType(type)}: $ok/${list.size}",
                                    color = if (ok == list.size) colors.success else colors.cyan,
                                    containerColor = if (ok == list.size) colors.successMuted else colors.cyanMuted,
                                )
                            }
                        }
                    }

                    Text("Review your answers", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    questions.forEachIndexed { idx, q ->
                        val ev = evalMap[q.id]
                        val ok = ev?.correct == true
                        NexoraCard(
                            accentBorder = if (ok) colors.success.copy(alpha = 0.35f) else colors.warning.copy(alpha = 0.4f),
                            padding = 14.dp,
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Q${idx + 1} · ${formatQuestionType(q.type)}", style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                                Text(
                                    if (ok) "Correct" else "Review",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (ok) colors.success else colors.warning,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(q.prompt, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Text(ev?.feedback ?: q.explanation, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }

            StageBottomBar {
                NexoraSecondaryButton(
                    text = "Retake",
                    icon = NexoraIcons.Refresh,
                    onClick = {
                        selectedMap.clear()
                        textMap.clear()
                        evalMap.clear()
                        currentIdx = 0
                        showSummary = false
                    },
                )
                NexoraPrimaryButton(
                    text = if (alreadyDone) "Go to Doubts" else "Continue to Doubt Solving",
                    icon = NexoraIcons.ArrowRight,
                    containerColor = colors.accent,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (alreadyDone) onGoToDoubts(missedList)
                        else onCompleteQuestions(correctCount, questions.size, missedList)
                    },
                )
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (questions.isEmpty()) "Questions" else "Question ${currentIdx + 1} of ${questions.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    activeQ?.let {
                        NexoraTag(
                            text = formatQuestionType(it.type),
                            color = colors.accent,
                            containerColor = colors.accentMuted,
                        )
                    }
                }
                if (questions.isNotEmpty()) {
                    NexoraProgressBar(
                        progress = (currentIdx + 1).toFloat() / questions.size.coerceAtLeast(1),
                        color = colors.accent,
                        height = 5.dp,
                    )
                }

                if (!notice.isNullOrBlank()) {
                    InlineNoticeBanner(
                        message = notice.orEmpty(),
                        actionLabel = if (aiMode != AiConnectionMode.UNCONFIGURED) "Retry" else "API Setup",
                        onAction = {
                            if (aiMode != AiConnectionMode.UNCONFIGURED) refreshNonce += 1 else onOpenGeminiSettings()
                        },
                    )
                }

                if (loading) {
                    NexoraCard(padding = 20.dp) {
                        SkeletonBlock(height = 22.dp, modifier = Modifier.fillMaxWidth(0.8f))
                        Spacer(Modifier.height(14.dp))
                        SkeletonBlock(height = 48.dp)
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(height = 48.dp)
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(height = 48.dp)
                    }
                } else if (questions.isEmpty()) {
                    NexoraCard(elevated = true, accentBorder = colors.warning.copy(alpha = 0.45f), padding = 20.dp) {
                        Text("Assessment questions unavailable", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(notice ?: "Connect to the internet with a verified Gemini model to generate lesson questions.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton("Retry", icon = NexoraIcons.Refresh, modifier = Modifier.weight(1f), onClick = { refreshNonce += 1 })
                            NexoraSecondaryButton("AI Setup", onClick = onOpenGeminiSettings)
                        }
                    }
                } else if (activeQ != null) {
                    val eval = evalMap[activeQ.id]
                    val picked = selectedMap[activeQ.id] ?: emptySet()
                    val textVal = textMap[activeQ.id].orEmpty()

                    NexoraCard(padding = 20.dp) {
                        Text(activeQ.prompt, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        if (activeQ.type.equals("MULTI_SELECT", ignoreCase = true)) {
                            Spacer(Modifier.height(4.dp))
                            Text("Select all answers that apply.", style = MaterialTheme.typography.bodySmall, color = colors.cyan)
                        }
                        Spacer(Modifier.height(16.dp))

                        when (activeQ.type.uppercase()) {
                            "TRUE_FALSE" -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf("True", "False").forEachIndexed { idx, label ->
                                        val isChosen = idx in picked
                                        val isRight = idx in activeQ.correctIndices
                                        val bg = when {
                                            eval != null && isRight -> colors.successMuted
                                            eval != null && isChosen && !isRight -> colors.errorMuted
                                            isChosen -> colors.accentMuted
                                            else -> colors.surfaceInset
                                        }
                                        val border = when {
                                            eval != null && isRight -> colors.success
                                            eval != null && isChosen && !isRight -> colors.error
                                            isChosen -> colors.accent
                                            else -> colors.border
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bg)
                                                .border(1.5.dp, border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = eval == null) { selectedMap[activeQ.id] = setOf(idx) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                            "MULTI_SELECT" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    activeQ.options.forEachIndexed { idx, opt ->
                                        val isChosen = idx in picked
                                        val isRight = idx in activeQ.correctIndices
                                        val bg = when {
                                            eval != null && isRight -> colors.successMuted
                                            eval != null && isChosen && !isRight -> colors.errorMuted
                                            isChosen -> colors.accentMuted
                                            else -> colors.surfaceInset
                                        }
                                        val border = when {
                                            eval != null && isRight -> colors.success
                                            eval != null && isChosen && !isRight -> colors.error
                                            isChosen -> colors.accent
                                            else -> colors.border
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bg)
                                                .border(1.dp, border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = eval == null) {
                                                    selectedMap[activeQ.id] = if (isChosen) picked - idx else picked + idx
                                                }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(if (isChosen) colors.accent else Color.Transparent)
                                                    .border(1.5.dp, if (isChosen) colors.accent else colors.textTertiary, RoundedCornerShape(5.dp)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isChosen) {
                                                    Icon(NexoraIcons.Check, null, tint = colors.onAccent, modifier = Modifier.size(13.dp))
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(opt, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                            "SHORT_ANSWER" -> {
                                OutlinedTextField(
                                    value = textVal,
                                    onValueChange = { textMap[activeQ.id] = it },
                                    placeholder = { Text("Explain in your own words…", color = colors.textTertiary) },
                                    enabled = eval == null && !grading,
                                    minLines = 3,
                                    maxLines = 7,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = nexoraFieldColors(),
                                )
                            }
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    activeQ.options.forEachIndexed { idx, opt ->
                                        val isChosen = idx in picked
                                        val isRight = idx in activeQ.correctIndices
                                        val bg = when {
                                            eval != null && isRight -> colors.successMuted
                                            eval != null && isChosen && !isRight -> colors.errorMuted
                                            isChosen -> colors.accentMuted
                                            else -> colors.surfaceInset
                                        }
                                        val border = when {
                                            eval != null && isRight -> colors.success
                                            eval != null && isChosen && !isRight -> colors.error
                                            isChosen -> colors.accent
                                            else -> colors.border
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bg)
                                                .border(1.dp, border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = eval == null) { selectedMap[activeQ.id] = setOf(idx) }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("${'A' + idx}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.width(12.dp))
                                            Text(opt, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (eval != null) {
                        NexoraCard(
                            accentBorder = if (eval.correct) colors.success else colors.error,
                            padding = 16.dp,
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (eval.correct) "Correct · ${eval.scorePercent}%" else "Needs Review · ${eval.scorePercent}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (eval.correct) colors.success else colors.error,
                                )
                                if (activeQ.type.equals("SHORT_ANSWER", ignoreCase = true)) {
                                    NexoraTag(
                                        text = if (eval.gradedByAi) "AI Graded" else "Local Rubric",
                                        color = if (eval.gradedByAi) colors.cyan else colors.textTertiary,
                                        containerColor = if (eval.gradedByAi) colors.cyanMuted else colors.surfaceElevated,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            NexoraMarkdownText(eval.feedback, textColor = colors.textSecondary)
                        }
                    }
                }
            }
        }

        StageBottomBar {
            if (currentIdx > 0) {
                NexoraSecondaryButton("Previous", onClick = { currentIdx -= 1 })
            }
            val q = activeQ
            val eval = q?.let { evalMap[it.id] }
            when {
                q == null -> {
                    NexoraPrimaryButton("Continue", enabled = false, modifier = Modifier.weight(1f), onClick = {})
                }
                eval == null -> {
                    val canSubmit = if (q.type.equals("SHORT_ANSWER", ignoreCase = true)) {
                        textMap[q.id].orEmpty().isNotBlank()
                    } else {
                        !selectedMap[q.id].isNullOrEmpty()
                    }
                    NexoraPrimaryButton(
                        text = if (grading) "Evaluating…" else "Submit answer",
                        enabled = canSubmit && !grading && !loading,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (q.type.equals("SHORT_ANSWER", ignoreCase = true)) {
                                grading = true
                                scope.launch {
                                    val res = container.lessonAi.evaluateShortAnswer(
                                        course = course,
                                        lesson = lesson,
                                        difficulty = difficulty,
                                        prompt = q.prompt,
                                        expectedExplanation = q.explanation,
                                        keywords = q.keywords,
                                        acceptedAnswers = q.acceptedAnswers,
                                        userAnswer = textMap[q.id].orEmpty(),
                                    )
                                    evalMap[q.id] = res
                                    grading = false
                                    container.progress.recordPracticeAttempt(
                                        questionId = q.id,
                                        subjectId = course.id,
                                        questionType = q.type,
                                        difficulty = difficulty.label,
                                        correct = res.correct,
                                        hintsUsed = 0,
                                        userAnswer = textMap[q.id].orEmpty(),
                                    )
                                    container.aiCourses.recordUserAnswer(course.id, lesson.id, q.id, "QUESTION", textMap[q.id].orEmpty(), res.correct, res.scorePercent, res.feedback)
                                }
                            } else {
                                val res = LessonQuizGrader.gradeQuizItem(
                                    item = q,
                                    selectedIndices = selectedMap[q.id].orEmpty(),
                                    textInput = "",
                                )
                                evalMap[q.id] = res
                                val ansStr = selectedMap[q.id].orEmpty().sorted().mapNotNull { q.options.getOrNull(it) }.joinToString(", ")
                                scope.launch {
                                    container.progress.recordPracticeAttempt(
                                        questionId = q.id,
                                        subjectId = course.id,
                                        questionType = q.type,
                                        difficulty = difficulty.label,
                                        correct = res.correct,
                                        hintsUsed = 0,
                                        userAnswer = ansStr,
                                    )
                                    container.aiCourses.recordUserAnswer(course.id, lesson.id, q.id, "QUESTION", ansStr, res.correct, res.scorePercent, res.feedback)
                                }
                            }
                        },
                    )
                }
                currentIdx < questions.lastIndex -> {
                    NexoraPrimaryButton(
                        text = "Next question",
                        icon = NexoraIcons.ArrowRight,
                        modifier = Modifier.weight(1f),
                        onClick = { currentIdx += 1 },
                    )
                }
                else -> {
                    NexoraPrimaryButton(
                        text = "View summary",
                        icon = NexoraIcons.Chart,
                        containerColor = colors.cyan,
                        modifier = Modifier.weight(1f),
                        onClick = { showSummary = true },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// STAGE 4 — DOUBT SOLVING (Contextual AI + Follow-ups + Image Upload)
// ---------------------------------------------------------------------------
@Composable
fun DoubtsStageView(
    course: Course,
    chapterTitle: String,
    lesson: Lesson,
    progress: LessonProgressEntity?,
    difficulty: LearningDifficulty,
    quizMistakes: List<String>,
    aiMode: AiConnectionMode,
    reducedMotion: Boolean,
    container: AppContainer,
    voice: VoiceController,
    onFinishLesson: () -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val threadId = "lesson:${lesson.id}"
    val messages by container.tutor.observeThread(threadId).collectAsStateWithLifecycle(emptyList())

    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var attachedImage by remember { mutableStateOf<AttachedImagePayload?>(null) }
    var loadingImage by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, sending) {
        if (messages.isNotEmpty() || sending) {
            listState.animateScrollToItem((messages.size + if (sending) 1 else 0).coerceAtLeast(0))
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        loadingImage = true
        notice = null
        scope.launch {
            ImageUploadHelper.loadAndCompress(context, uri).fold(
                onSuccess = { attachedImage = it },
                onFailure = { notice = it.message ?: "Unable to load selected image." },
            )
            loadingImage = false
        }
    }

    val fallbackDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        loadingImage = true
        notice = null
        scope.launch {
            ImageUploadHelper.loadAndCompress(context, uri).fold(
                onSuccess = { attachedImage = it },
                onFailure = { notice = it.message ?: "Unable to load selected image." },
            )
            loadingImage = false
        }
    }

    val practiceSummary = remember(progress) {
        if (progress != null && progress.practiceAnswered > 0) {
            "${progress.practiceCorrect}/${progress.practiceAnswered} solved (${progress.practiceBestScore}% best)"
        } else ""
    }

    fun submitDoubt(prompt: String, action: String = "ask") {
        val img = attachedImage
        if (sending || (prompt.isBlank() && img == null)) return
        sending = true
        notice = null
        val snapshot = messages
        if (action == "ask") draft = ""
        attachedImage = null
        scope.launch {
            val outcome = container.lessonAi.sendDoubtMessage(
                course = course,
                chapterTitle = chapterTitle,
                lesson = lesson,
                difficulty = difficulty,
                practiceSummary = practiceSummary,
                quizMistakes = quizMistakes,
                recentHistory = snapshot,
                userText = prompt,
                action = action,
                imageBase64 = img?.base64Data,
                imageMimeType = img?.mimeType,
                attachmentLabel = img?.displayName,
            )
            if (outcome.source != "none" && outcome.source != "error") {
                container.progress.incrementDoubtCount(course.id, lesson.id)
            }
            notice = outcome.notice
            sending = false
        }
    }

    val quickPrompts = remember(lesson.id, quizMistakes.isNotEmpty()) {
        buildList {
            add(Triple("eli5", "Explain simply", "Explain the core idea of ${lesson.title} in simpler words."))
            add(Triple("example", "Step-by-step", "Walk through an example of ${lesson.title} step by step."))
            add(Triple("ask", "Give an analogy", "Give a fresh everyday analogy for ${lesson.keyConcepts.firstOrNull() ?: lesson.title}."))
            if (quizMistakes.isNotEmpty()) {
                add(Triple("mistake", "Review my mistakes", "Help me understand the questions I missed in this lesson's quiz."))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        // Minimal context header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NexoraAiOrb3D(
                state = if (sending) AiOrbState.THINKING else AiOrbState.IDLE,
                amplitude = 0f,
                reducedMotion = reducedMotion,
                size = 34.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Doubt Tutor · ${difficulty.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = when (aiMode) {
                        AiConnectionMode.DIRECT_BYOK -> "Gemini AI · Context linked · Vision ready"
                        AiConnectionMode.SERVER_GATEWAY -> "Server Gateway · Context linked"
                        AiConnectionMode.UNCONFIGURED -> "API not configured · Tap to setup"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (aiMode == AiConnectionMode.UNCONFIGURED) colors.warning else colors.cyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = aiMode == AiConnectionMode.UNCONFIGURED) { onOpenGeminiSettings() },
                )
            }
            if (aiMode == AiConnectionMode.UNCONFIGURED) {
                NexoraTag(
                    text = "Setup",
                    color = colors.accent,
                    containerColor = colors.accentMuted,
                    modifier = Modifier.clickable(onClick = onOpenGeminiSettings),
                )
            }
        }

        if (!notice.isNullOrBlank()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                InlineNoticeBanner(
                    message = notice.orEmpty(),
                    actionLabel = if (aiMode == AiConnectionMode.UNCONFIGURED) "API Setup" else "Dismiss",
                    onAction = {
                        if (aiMode == AiConnectionMode.UNCONFIGURED) onOpenGeminiSettings() else notice = null
                    },
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty() && !sending) {
                item(key = "doubt_welcome") {
                    NexoraCard(padding = 18.dp) {
                        Text("Any doubts about ${lesson.title}?", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Type a question, ask for a simpler explanation or step-by-step solution, or attach a photo of a question or textbook page. Context from ${course.title} → $chapterTitle stays linked automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Everything crystal clear? Tap Finish Lesson below anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (isUser) 300.dp else 420.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isUser) colors.accentMuted else colors.surface)
                            .border(1.dp, if (isUser) colors.accent.copy(alpha = 0.35f) else colors.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        if (!msg.attachmentLabel.isNullOrBlank()) {
                            NexoraTag(
                                text = "Image: ${msg.attachmentLabel}",
                                color = colors.cyan,
                                containerColor = colors.cyanMuted,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        if (!isUser) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = when (msg.source) {
                                        "gemini" -> "Gemini Tutor"
                                        "offline" -> "Local Coach"
                                        else -> msg.source.uppercase()
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.source == "offline") colors.warning else colors.cyan,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(
                                        NexoraIcons.Volume,
                                        contentDescription = "Read aloud",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(15.dp).clickable { voice.speakText(msg.content) },
                                    )
                                    Icon(
                                        NexoraIcons.Copy,
                                        contentDescription = "Copy",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(14.dp).clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("NEXORA Answer", msg.content))
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            NexoraMarkdownText(msg.content, textColor = colors.textPrimary)
                        } else {
                            Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        }
                    }
                }
            }

            if (sending) {
                item(key = "thinking") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TypingIndicatorDots()
                        Text("Thinking in lesson context…", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                    }
                }
            }
        }

        // Quick helper chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(quickPrompts, key = { it.second }) { (action, label, prompt) ->
                NexoraFilterChip(
                    label = label,
                    selected = false,
                    onClick = { submitDoubt(prompt, action) },
                )
            }
        }

        // Attached image preview
        AnimatedVisibility(visible = attachedImage != null || loadingImage) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.cyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val img = attachedImage
                if (loadingImage) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.cyan)
                    Text("Preparing image…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                } else if (img != null) {
                    img.previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                        )
                    }
                    Text(
                        text = img.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        NexoraIcons.Close,
                        contentDescription = "Remove attachment",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp).clickable { attachedImage = null },
                    )
                }
            }
        }

        // Composer row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .border(1.dp, colors.borderSubtle)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                    .clickable {
                        runCatching {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }.onFailure {
                            fallbackDocPicker.launch(arrayOf("image/*"))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(NexoraIcons.Image, contentDescription = "Attach image", tint = colors.cyan, modifier = Modifier.size(19.dp))
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(2000) },
                placeholder = { Text("Ask a doubt about this lesson…", color = colors.textTertiary) },
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
                colors = nexoraFieldColors(),
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if ((draft.isNotBlank() || attachedImage != null) && !sending) colors.accent else colors.surfaceElevated)
                    .clickable(enabled = (draft.isNotBlank() || attachedImage != null) && !sending) {
                        submitDoubt(draft, "ask")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    NexoraIcons.Send,
                    contentDescription = "Send doubt",
                    tint = if ((draft.isNotBlank() || attachedImage != null) && !sending) colors.onAccent else colors.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Dedicated clear Finish Lesson bar
        StageBottomBar {
            NexoraPrimaryButton(
                text = "Finish Lesson",
                icon = NexoraIcons.CheckCircle,
                containerColor = colors.success,
                modifier = Modifier.fillMaxWidth(),
                onClick = onFinishLesson,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// STAGE 5 — COMPLETED
// ---------------------------------------------------------------------------
@Composable
fun CompletedStageView(
    course: Course,
    lesson: Lesson,
    progress: LessonProgressEntity?,
    nextLesson: Lesson?,
    container: AppContainer,
    onOpenNextLesson: (String) -> Unit,
    onOpenAssessment: (String, String?) -> Unit,
    onReviewFromStart: () -> Unit,
    onBackToCourse: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    var noteDraft by remember { mutableStateOf("") }
    var showNoteBox by remember { mutableStateOf(false) }
    var noteSaved by remember { mutableStateOf(false) }

    val practicePct = progress?.practiceBestScore ?: 0
    val quizPct = progress?.questionsBestScore ?: 0
    val doubts = progress?.doubtsCount ?: 0
    val xp = progress?.xpAwarded?.takeIf { it > 0 } ?: 100

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.successMuted)
                        .border(2.dp, colors.success, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Check, contentDescription = "Lesson Completed", tint = colors.success, modifier = Modifier.size(32.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Lesson Completed", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(lesson.title, style = MaterialTheme.typography.titleMedium, color = colors.cyan)
                }

                // XP Earned Highlight
                NexoraCard(accentBorder = colors.accent.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("REWARD EARNED", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                            Text("+$xp XP", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                        }
                        NexoraTag(
                            text = if (nextLesson != null) "Next lesson unlocked" else "Course milestone reached",
                            color = colors.success,
                            containerColor = colors.successMuted,
                        )
                    }
                }

                // 2x2 Summary Metrics Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummaryStatTile(
                            label = "Learning",
                            value = "Completed",
                            sub = progress?.difficultyLevel ?: "Beginner",
                            accent = colors.success,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatTile(
                            label = "Practice",
                            value = "$practicePct%",
                            sub = "${progress?.practiceCorrect ?: 0}/${progress?.practiceAnswered ?: 0} solved",
                            accent = colors.cyan,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummaryStatTile(
                            label = "Questions",
                            value = "$quizPct%",
                            sub = "${progress?.questionsCorrect ?: 0}/${progress?.questionsTotal ?: 0} best",
                            accent = colors.accent,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatTile(
                            label = "Doubts Resolved",
                            value = if (doubts == 0) "0" else "$doubts",
                            sub = if (doubts == 0) "All clear" else "Question(s) answered",
                            accent = colors.warning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Optional subtle personal note toggle
                if (!showNoteBox) {
                    Text(
                        text = "+ Add a personal takeaway note",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showNoteBox = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                } else {
                    NexoraCard(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it; noteSaved = false },
                            placeholder = { Text("Write a short takeaway for revision…", color = colors.textTertiary) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = nexoraFieldColors(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NexoraSecondaryButton("Save note", enabled = noteDraft.isNotBlank(), onClick = {
                                scope.launch {
                                    container.progress.saveNote(lessonId = lesson.id, courseId = course.id, title = lesson.title, content = noteDraft)
                                    noteDraft = ""
                                    noteSaved = true
                                }
                            })
                            if (noteSaved) Text("Saved!", style = MaterialTheme.typography.bodySmall, color = colors.success)
                        }
                    }
                }
            }
        }

        StageBottomBar {
            NexoraSecondaryButton("Review", onClick = onReviewFromStart)
            when {
                nextLesson != null -> {
                    NexoraPrimaryButton(
                        text = "Next: ${nextLesson.title}",
                        icon = NexoraIcons.ArrowRight,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenNextLesson(nextLesson.id) },
                    )
                }
                course.finalAssessment.isNotEmpty() -> {
                    NexoraPrimaryButton(
                        text = "Final Assessment",
                        icon = NexoraIcons.Target,
                        containerColor = colors.cyan,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenAssessment(course.id, null) },
                    )
                }
                else -> {
                    NexoraPrimaryButton(
                        text = "Back to Course",
                        modifier = Modifier.weight(1f),
                        onClick = onBackToCourse,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared minimal stage helpers
// ---------------------------------------------------------------------------
@Composable
private fun StageBottomBar(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val colors = NexoraTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.navBarBg)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, padding = 14.dp) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InlineNoticeBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = NexoraTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(colors.warningMuted)
            .border(1.dp, colors.warning.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(NexoraIcons.Info, null, tint = colors.warning, modifier = Modifier.size(16.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelMedium,
            color = colors.accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(onClick = onAction).padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun LessonNarrationStrip(voice: VoiceController, text: String) {
    val colors = NexoraTheme.colors
    val state by voice.state.collectAsStateWithLifecycle()
    val sentences = remember(text) { VoiceController.splitIntoSentences(text) }

    NexoraCard(padding = 12.dp, accentBorder = colors.cyan.copy(alpha = 0.4f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = if (state.isSpeaking) NexoraIcons.Pause else NexoraIcons.Play,
                contentDescription = "Play or pause narration",
                tint = colors.cyan,
                modifier = Modifier.size(22.dp).clickable {
                    when {
                        state.isSpeaking -> voice.pause()
                        state.isPaused -> voice.resume()
                        else -> voice.speakSentences(sentences, 0)
                    }
                },
            )
            Text(
                text = if (state.isSpeaking) "Reading section aloud…" else if (state.isPaused) "Paused" else "Listen to this section",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (state.isSpeaking || state.isPaused) {
                Icon(NexoraIcons.Stop, "Stop", tint = colors.error, modifier = Modifier.size(16.dp).clickable { voice.stopSpeaking() })
            }
        }
    }
}

@Composable
private fun nexoraFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NexoraTheme.colors.surfaceInset,
    unfocusedContainerColor = NexoraTheme.colors.surfaceInset,
    focusedBorderColor = NexoraTheme.colors.accent,
    unfocusedBorderColor = NexoraTheme.colors.border,
    focusedTextColor = NexoraTheme.colors.textPrimary,
    unfocusedTextColor = NexoraTheme.colors.textPrimary,
)

private fun formatQuestionType(raw: String): String = when (raw.uppercase()) {
    "MULTI_SELECT" -> "Multi-Select"
    "TRUE_FALSE" -> "True / False"
    "SHORT_ANSWER" -> "Short Answer"
    else -> "MCQ"
}
