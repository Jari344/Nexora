package com.nexora.learning.feature.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMetricCell
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.engine.DailyActivityPoint
import com.nexora.learning.core.engine.ProgressAnalytics
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenTutor: () -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val sessions by container.progress.studySessions.collectAsStateWithLifecycle(emptyList())
    val totalSec by container.progress.totalSeconds.collectAsStateWithLifecycle(0L)
    val practiceAttempts by container.progress.practiceAttempts.collectAsStateWithLifecycle(emptyList())
    val bookmarks by container.progress.bookmarks.collectAsStateWithLifecycle(emptyList())
    val notes by container.progress.notes.collectAsStateWithLifecycle(emptyList())
    val careerEnrollments by container.careers.enrollments.collectAsStateWithLifecycle(emptyList())
    val tutorPromptCount by container.tutor.observeUserPromptCount().collectAsStateWithLifecycle(0)

    val allCourses = remember { container.curriculum.courses() }
    val completedLessons = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val completedCourses = remember(allCourses, completedLessons) {
        allCourses.count { c -> c.lessonCount > 0 && c.allLessons.all { it.id in completedLessons } }
    }
    val secondsByDate = remember(sessions) {
        sessions.groupBy { it.dateKey }.mapValues { (_, list) -> list.sumOf { it.durationSec } }
    }
    val activeDates = secondsByDate.keys
    val streak = remember(activeDates) { ProgressAnalytics.computeStreak(activeDates) }
    val bestStreak = remember(activeDates) { ProgressAnalytics.computeLongestStreak(activeDates) }
    val weekActivity = remember(secondsByDate) { ProgressAnalytics.lastNDaysActivity(secondsByDate, 7) }
    val practiceCorrect = remember(practiceAttempts) { practiceAttempts.count { it.correct } }
    val accuracy = ProgressAnalytics.accuracyPercent(practiceCorrect, practiceAttempts.size)

    val badges = remember(completedLessons.size, completedCourses, streak, practiceAttempts.size, practiceCorrect, notes.size, careerEnrollments.size, totalSec, tutorPromptCount) {
        ProgressAnalytics.computeBadges(
            completedLessons = completedLessons.size,
            completedCourses = completedCourses,
            streakDays = bestStreak,
            practiceTotal = practiceAttempts.size,
            practiceCorrect = practiceCorrect,
            notesCount = notes.size,
            careersEnrolled = careerEnrollments.size,
            totalMinutes = (totalSec / 60L).toInt(),
            tutorQuestions = tutorPromptCount,
        )
    }

    val acquiredSkills = remember(allCourses, completedLessons) {
        allCourses.filter { c -> c.allLessons.any { it.id in completedLessons } }
            .flatMap { it.skills }
            .distinct()
            .take(10)
    }

    var editingProfile by remember { mutableStateOf(false) }

    val displayName = profile?.name?.ifBlank { "Learner" } ?: "Learner"
    val initial = displayName.firstOrNull()?.uppercase() ?: "L"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "profile_hdr") {
            NexoraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(colors.accentMuted)
                            .border(1.5.dp, colors.accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initial, style = MaterialTheme.typography.headlineMedium, color = colors.accent, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text(
                            profile?.level ?: "Beginner",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.cyan,
                        )
                        if (!profile?.bio.isNullOrBlank()) {
                            Text(profile!!.bio, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                                .clickable { editingProfile = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NexoraIcons.Edit, contentDescription = "Edit profile", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                                .clickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NexoraIcons.Settings, contentDescription = "Settings", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }

        // Analytics KPIs
        item(key = "kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraMetricCell("Lessons", "${completedLessons.size}", NexoraIcons.CheckCircle, colors.success, Modifier.weight(1f))
                    NexoraMetricCell("Courses", "$completedCourses", NexoraIcons.BookOpen, colors.accent, Modifier.weight(1f))
                    NexoraMetricCell("Accuracy", if (practiceAttempts.isEmpty()) "—" else "$accuracy%", NexoraIcons.Target, colors.cyan, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraMetricCell("Streak", "${streak}d", NexoraIcons.Flame, colors.warning, Modifier.weight(1f))
                    NexoraMetricCell("Best", "${bestStreak}d", NexoraIcons.Trophy, colors.accent, Modifier.weight(1f))
                    NexoraMetricCell("Time", ProgressAnalytics.formatDuration(totalSec), NexoraIcons.Clock, colors.cyan, Modifier.weight(1f))
                }
            }
        }

        // 7-day Study Chart
        item(key = "chart") {
            NexoraCard {
                NexoraSectionHeader(title = "7-day study activity", subtitle = "Minutes logged locally")
                Spacer(Modifier.height(14.dp))
                WeeklyActivityChart(weekActivity)
            }
        }

        // Library Shortcuts
        item(key = "shortcuts") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShortcutTile("Notes", "${notes.size} saved", NexoraIcons.Note, colors.accent, Modifier.weight(1f), onOpenNotes)
                ShortcutTile("Bookmarks", "${bookmarks.size} saved", NexoraIcons.Bookmark, colors.cyan, Modifier.weight(1f), onOpenBookmarks)
                ShortcutTile("AI Teacher", "Open tutor", NexoraIcons.Spark, colors.success, Modifier.weight(1f), onOpenTutor)
            }
        }

        // Subject Accuracy Breakdown
        if (practiceAttempts.isNotEmpty()) {
            item(key = "subject_breakdown") {
                val bySubject = remember(practiceAttempts) {
                    practiceAttempts.groupBy { it.subjectId }.entries.take(5).map { (sid, list) ->
                        val title = container.curriculum.course(sid)?.title ?: sid
                        val acc = ProgressAnalytics.accuracyPercent(list.count { it.correct }, list.size)
                        Triple(title, acc, list.size)
                    }
                }
                NexoraCard {
                    Text("Practice mastery by subject", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(12.dp))
                    bySubject.forEach { (title, acc, count) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(title, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text("$acc% ($count)", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                        }
                        Spacer(Modifier.height(4.dp))
                        NexoraProgressBar(acc / 100f, color = if (acc >= 75) colors.success else colors.cyan, height = 5.dp)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }

        // Skills Acquired
        if (acquiredSkills.isNotEmpty()) {
            item(key = "skills") {
                NexoraCard {
                    Text("Skills in progress", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        acquiredSkills.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { NexoraTag(it, color = colors.cyan, containerColor = colors.cyanMuted) }
                            }
                        }
                    }
                }
            }
        }

        // Achievements / Badges
        item(key = "badges") {
            val unlockedCount = badges.count { it.unlocked }
            NexoraSectionHeader(title = "Achievements", subtitle = "$unlockedCount / ${badges.size} unlocked")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                badges.forEach { b ->
                    NexoraCard(
                        padding = 13.dp,
                        accentBorder = if (b.unlocked) colors.accent.copy(alpha = 0.4f) else null,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (b.unlocked) colors.accentMuted else colors.surfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (b.unlocked) NexoraIcons.Trophy else NexoraIcons.Lock,
                                    contentDescription = null,
                                    tint = if (b.unlocked) colors.accent else colors.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.title, style = MaterialTheme.typography.titleMedium, color = if (b.unlocked) colors.textPrimary else colors.textSecondary)
                                Text(b.description, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                            }
                            NexoraTag(
                                text = if (b.unlocked) "Unlocked" else b.progressLabel,
                                color = if (b.unlocked) colors.success else colors.textTertiary,
                                containerColor = if (b.unlocked) colors.successMuted else colors.surfaceElevated,
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (editingProfile) {
        var nameDraft by remember { mutableStateOf(profile?.name ?: "") }
        var bioDraft by remember { mutableStateOf(profile?.bio ?: "") }
        var levelDraft by remember { mutableStateOf(profile?.level ?: "Beginner") }
        AlertDialog(
            onDismissRequest = { editingProfile = false },
            containerColor = colors.surface,
            title = { Text("Edit profile", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it.take(36) },
                        label = { Text("Display name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { bioDraft = it.take(140) },
                        label = { Text("Learning goal / bio") },
                        maxLines = 3,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Beginner", "Intermediate", "Advanced").forEach { lvl ->
                            NexoraFilterChip(lvl, levelDraft == lvl, { levelDraft = lvl })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.progress.saveProfile(
                            name = nameDraft,
                            bio = bioDraft,
                            level = levelDraft,
                            avatarHex = profile?.avatarHex ?: "#8B7CFF",
                            interests = profile?.interestsCsv?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
                        )
                        editingProfile = false
                    }
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = false }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}

@Composable
private fun WeeklyActivityChart(points: List<DailyActivityPoint>) {
    val colors = NexoraTheme.colors
    val maxMins = (points.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(10)
    Column {
        Canvas(modifier = Modifier.fillMaxWidth().height(112.dp)) {
            val count = points.size.coerceAtLeast(1)
            val gap = size.width / count
            val barW = gap * 0.52f
            drawLine(colors.borderSubtle, Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), 1.5f)
            points.forEachIndexed { idx, pt ->
                val ratio = pt.minutes.toFloat() / maxMins
                val h = (size.height - 12f) * ratio
                val x = idx * gap + (gap - barW) / 2f
                val y = size.height - 2f - h
                drawRoundRect(
                    color = colors.borderSubtle,
                    topLeft = Offset(x, 8f),
                    size = Size(barW, size.height - 10f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                if (pt.minutes > 0) {
                    drawRoundRect(
                        color = if (idx == points.lastIndex) colors.accent else colors.cyan,
                        topLeft = Offset(x, y),
                        size = Size(barW, h.coerceAtLeast(8f)),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(it.label, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    Text(if (it.minutes > 0) "${it.minutes}m" else "·", style = MaterialTheme.typography.labelSmall, color = if (it.minutes > 0) colors.textSecondary else colors.textTertiary)
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, padding = 12.dp, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary, maxLines = 1)
    }
}
