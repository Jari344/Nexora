package com.nexora.learning.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraBentoCard
import com.nexora.learning.core.designsystem.NexoraBentoPalette
import com.nexora.learning.core.designsystem.NexoraBrandWordmark
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSearchTrigger
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.Subject3DObject
import com.nexora.learning.core.engine.ProgressAnalytics
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenSearch: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenTutor: (String?) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenPractice: (String, String) -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenCareer: () -> Unit,
    onOpenCodingStudio: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenSkillTree: () -> Unit,
    onOpenCommunity: () -> Unit,
    onOpenMyLearning: () -> Unit,
    onOpenEcosystemMenu: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val enrollments by container.progress.enrollments.collectAsStateWithLifecycle(emptyList())
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val sessions by container.progress.studySessions.collectAsStateWithLifecycle(emptyList())
    val todaySec by container.progress.todaySeconds().collectAsStateWithLifecycle(0L)
    val totalSec by container.progress.totalSeconds.collectAsStateWithLifecycle(0L)
    val practiceAttempts by container.progress.practiceAttempts.collectAsStateWithLifecycle(emptyList())
    val assessments by container.progress.assessments.collectAsStateWithLifecycle(emptyList())
    val flashcards by container.progress.flashcardProgress.collectAsStateWithLifecycle(emptyList())
    val projects by container.database.ecosystemDao().observeProjects().collectAsStateWithLifecycle(emptyList())
    val recentlyViewed by container.progress.recentlyViewed.collectAsStateWithLifecycle(emptyList())

    val completedIds = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val activeDates = remember(sessions) { sessions.map { it.dateKey }.toSet() }
    val streak = remember(activeDates) { ProgressAnalytics.computeStreak(activeDates) }
    val xp = remember(completedIds.size, practiceAttempts.size, assessments.size, flashcards.size, projects.size) {
        ProgressAnalytics.computeXp(
            completedLessons = completedIds.size,
            correctPractice = practiceAttempts.count { it.correct },
            assessmentsPassed = assessments.count { it.passed },
            flashcardsReviewed = flashcards.count { it.repetitions > 0 },
            codingProjects = projects.size,
        )
    }
    val level = ProgressAnalytics.computeLevel(xp)
    val xpRatio = ProgressAnalytics.xpProgressInLevel(xp)
    val todayMins = (todaySec / 60L).toInt()
    val dailyRatio = (todayMins.toFloat() / prefs.dailyGoalMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)

    val enrolledCourses = remember(enrollments) {
        enrollments.mapNotNull { en -> container.curriculum.course(en.courseId)?.let { it to en } }
    }
    val resumeTarget = remember(enrolledCourses, completedIds) {
        enrolledCourses.firstOrNull()?.let { (c, en) ->
            val lid = en.lastLessonId?.takeIf { id -> c.allLessons.any { it.id == id } }
                ?: c.allLessons.firstOrNull { it.id !in completedIds }?.id
                ?: c.allLessons.firstOrNull()?.id
            lid?.let { c to it }
        }
    }
    val weakTopic = remember(practiceAttempts) {
        practiceAttempts.groupBy { it.subjectId }
            .map { (sid, list) -> Triple(sid, container.curriculum.course(sid)?.title ?: sid, ProgressAnalytics.accuracyPercent(list.count { it.correct }, list.size)) }
            .filter { it.third < 70 }
            .minByOrNull { it.third }
    }
    val recommended = remember(enrollments) {
        container.curriculum.recommendedCourses(enrollments.map { it.courseId }.toSet(), emptySet(), emptySet(), 6)
    }

    val widgetOrder = remember(prefs.dashboardOrderCsv) {
        prefs.dashboardOrderCsv.split(",").filter { it.isNotBlank() }.ifEmpty {
            listOf("bento_hero", "metrics", "shortcuts", "continue", "insights", "recommended", "recent")
        }
    }
    val hiddenWidgets = remember(prefs.hiddenWidgetsCsv) {
        prefs.hiddenWidgetsCsv.split(",").filter { it.isNotBlank() }.toSet()
    }
    var showCustomize by remember { mutableStateOf(false) }

    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: "Learner"

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Brand & Actions Header
        item(key = "brand_hdr") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                NexoraBrandWordmark(logoSize = 36.dp, reducedMotion = prefs.reducedMotion)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(colors.surface).clickable { showCustomize = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(NexoraIcons.Grid, "Customize dashboard", tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(colors.surface).clickable(onClick = onOpenEcosystemMenu),
                        contentAlignment = Alignment.Center,
                    ) { Icon(NexoraIcons.Menu, "All sections", tint = colors.textPrimary, modifier = Modifier.size(19.dp)) }
                }
            }
        }

        item(key = "search") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Welcome back, $displayName", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                NexoraSearchTrigger("Search subjects, docs, code labs, or ask AI…", onClick = onOpenSearch)
            }
        }

        widgetOrder.filterNot { it in hiddenWidgets }.forEach { widgetId ->
            when (widgetId) {
                "bento_hero" -> item(key = "bento_hero") {
                    // Asymmetrical Multicolour Bento Grid
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Tall dominant left Violet Bento card — AI Workspace
                        NexoraBentoCard(
                            containerColor = NexoraBentoPalette.Violet,
                            modifier = Modifier.weight(1.25f).height(176.dp),
                            onClick = { onOpenTutor(resumeTarget?.second) },
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                        Text("AI WORKSPACE", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                    Subject3DObject("AI", size = 40.dp)
                                }
                                Column {
                                    Text("Ask & Converse", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(3.dp))
                                    Text("9 specialist modes · 3D Voice Orb", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                                }
                            }
                        }
                        // Stacked asymmetrical right column: Teal Coding Studio + Emerald Skill Tree
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NexoraBentoCard(
                                containerColor = NexoraBentoPalette.Teal,
                                modifier = Modifier.fillMaxWidth().height(83.dp),
                                contentPadding = 12.dp,
                                onClick = onOpenCodingStudio,
                            ) {
                                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("Coding Studio", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("${projects.size} project(s)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                                    }
                                    Icon(NexoraIcons.Code, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            NexoraBentoCard(
                                containerColor = NexoraBentoPalette.Emerald,
                                modifier = Modifier.fillMaxWidth().height(83.dp),
                                contentPadding = 12.dp,
                                onClick = onOpenSkillTree,
                            ) {
                                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("Skill Tree", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("Track mastery", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                                    }
                                    Icon(NexoraIcons.Nodes, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                "metrics" -> item(key = "metrics") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexoraBentoCard(containerColor = NexoraBentoPalette.Indigo, modifier = Modifier.weight(1.3f), contentPadding = 14.dp) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("LEVEL $level", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                Text("$xp XP", style = MaterialTheme.typography.labelMedium, color = Color(0xFF6AE8F2), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(8.dp))
                            NexoraProgressBar(xpRatio, color = Color(0xFF6AE8F2), trackColor = Color.White.copy(alpha = 0.16f), height = 6.dp)
                            Spacer(Modifier.height(6.dp))
                            Text("Goal today: $todayMins / ${prefs.dailyGoalMinutes} min (${(dailyRatio * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                        }
                        NexoraBentoCard(containerColor = NexoraBentoPalette.Amber, modifier = Modifier.weight(0.9f), contentPadding = 14.dp) {
                            Text("STREAK", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                            Spacer(Modifier.height(4.dp))
                            Text("${streak}d", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(ProgressAnalytics.formatDuration(totalSec), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }

                "shortcuts" -> item(key = "shortcuts") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { BentoChip("My Learning", NexoraIcons.BookOpen, NexoraBentoPalette.Slate, onOpenMyLearning) }
                        item { BentoChip("Documents", NexoraIcons.Document, NexoraBentoPalette.Crimson, onOpenDocuments) }
                        item { BentoChip("Roadmaps", NexoraIcons.Career, NexoraBentoPalette.TealDark, onOpenCareer) }
                        item { BentoChip("Community", NexoraIcons.Users, NexoraBentoPalette.VioletDark, onOpenCommunity) }
                        item { BentoChip("Flashcards", NexoraIcons.Cards, NexoraBentoPalette.Slate, onOpenFlashcards) }
                        item { BentoChip("Practice", NexoraIcons.Practice, NexoraBentoPalette.Slate) { onOpenPractice("all", "all") } }
                        item { BentoChip("Notes", NexoraIcons.Note, NexoraBentoPalette.Slate, onOpenNotes) }
                    }
                }

                "continue" -> item(key = "continue") {
                    if (resumeTarget != null) {
                        val (course, lid) = resumeTarget
                        val lesson = course.allLessons.firstOrNull { it.id == lid }
                        val done = course.allLessons.count { it.id in completedIds }
                        NexoraCard(accentBorder = colors.accent.copy(alpha = 0.4f), onClick = { onOpenLesson(lid) }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Subject3DObject(course.categoryId, size = 34.dp)
                                    Column {
                                        Text("CONTINUE LEARNING", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                                        Text(course.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    }
                                }
                                NexoraTag("$done/${course.lessonCount}", color = colors.accent, containerColor = colors.accentMuted)
                            }
                            if (lesson != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(lesson.title, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(10.dp))
                            NexoraProgressBar(if (course.lessonCount > 0) done.toFloat() / course.lessonCount else 0f, color = colors.accent)
                            Spacer(Modifier.height(12.dp))
                            NexoraPrimaryButton("Resume lesson", icon = NexoraIcons.Play, modifier = Modifier.fillMaxWidth(), onClick = { onOpenLesson(lid) })
                        }
                    } else {
                        NexoraEmptyState(
                            NexoraIcons.BookOpen,
                            "Start your first course",
                            "Pick from 33 structured subjects across Technology, AI, Math, Science, Law, and Business.",
                            actionLabel = "Explore Library",
                            onAction = onOpenExplore,
                        )
                    }
                }

                "insights" -> item(key = "insights") {
                    NexoraCard(padding = 14.dp) {
                        Text("AI Learning Insights", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                weakTopic != null -> "Your lowest accuracy right now is ${weakTopic.second} (${weakTopic.third}%). Run a targeted drill or ask the AI Tutor for a Socratic review."
                                completedIds.isEmpty() -> "Complete 1 lesson today to unlock personalized pace and weak-topic insights."
                                else -> "Strong momentum! You've completed ${completedIds.size} lesson(s) and earned $xp XP across your learning tracks."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        if (weakTopic != null) {
                            Spacer(Modifier.height(8.dp))
                            NexoraTag(
                                "Drill ${weakTopic.second} →",
                                color = colors.warning,
                                containerColor = colors.warningMuted,
                                modifier = Modifier.clickable { onOpenPractice("subject", weakTopic.first) },
                            )
                        }
                    }
                }

                "recommended" -> item(key = "recommended") {
                    NexoraSectionHeader("Recommended paths", actionLabel = "Explore all", onAction = onOpenExplore)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recommended, key = { it.id }) { c ->
                            NexoraCard(modifier = Modifier.width(220.dp), padding = 14.dp, onClick = { onOpenCourse(c.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Subject3DObject(c.categoryId, size = 34.dp)
                                    Column {
                                        Text(c.categoryTitle, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                                        Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(c.shortDescription, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NexoraTag(c.difficulty)
                                    NexoraTag("${c.estimatedHours}h")
                                }
                            }
                        }
                    }
                }

                "recent" -> if (recentlyViewed.isNotEmpty()) {
                    item(key = "recent") {
                        NexoraSectionHeader("Recent activity")
                        Spacer(Modifier.height(6.dp))
                        recentlyViewed.take(3).forEach { rv ->
                            NexoraCard(padding = 12.dp, onClick = { onOpenLesson(rv.lessonId) }) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(rv.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(rv.subjectTitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                                    }
                                    Icon(NexoraIcons.ChevronRight, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (showCustomize) {
        val labels = mapOf(
            "bento_hero" to "Bento Hero (AI · Code · Skill Tree)",
            "metrics" to "XP Level & Daily Streak",
            "shortcuts" to "Ecosystem Quick Shortcuts",
            "continue" to "Continue Learning",
            "insights" to "AI Learning Insights",
            "recommended" to "Recommended Paths",
            "recent" to "Recent Activity",
        )
        AlertDialog(
            onDismissRequest = { showCustomize = false },
            containerColor = colors.surface,
            title = { Text("Customize dashboard", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    widgetOrder.forEachIndexed { idx, id ->
                        val visible = id !in hiddenWidgets
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[id] ?: id, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            if (idx > 0) {
                                Text("↑", color = colors.cyan, modifier = Modifier.clickable {
                                    val next = widgetOrder.toMutableList()
                                    val tmp = next[idx - 1]; next[idx - 1] = next[idx]; next[idx] = tmp
                                    scope.launch { container.preferences.setDashboardConfig(next, hiddenWidgets) }
                                }.padding(horizontal = 8.dp))
                            }
                            Switch(checked = visible, onCheckedChange = { on ->
                                val nextHidden = if (on) hiddenWidgets - id else hiddenWidgets + id
                                scope.launch { container.preferences.setDashboardConfig(widgetOrder, nextHidden) }
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomize = false }) { Text("Done", color = colors.accent) } },
        )
    }
}

@Composable
private fun BentoChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Medium)
    }
}
