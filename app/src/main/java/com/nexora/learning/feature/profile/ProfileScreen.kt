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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMetricCell
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.engine.DailyActivityPoint
import com.nexora.learning.core.engine.ProgressAnalytics
import kotlinx.coroutines.launch

/**
 * Screen 10 — Profile, Account, AI Setup & Progress Analytics matching nex.png.
 */
@Composable
fun ProfileScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenSettings: () -> Unit,
    onOpenGeminiSettings: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenNotes: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenTutor: () -> Unit,
    onOpenAuth: () -> Unit = {},
    onOpenCodingStudio: () -> Unit = {},
    onOpenDocuments: () -> Unit = {},
    onOpenLesson: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val latestAccount by container.auth.observeLatestAccount().collectAsStateWithLifecycle(null)
    val modelCfg by container.aiCourses.observeModelConfig().collectAsStateWithLifecycle(null)
    val allCourses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val sessions by container.progress.studySessions.collectAsStateWithLifecycle(emptyList())
    val totalSec by container.progress.totalSeconds.collectAsStateWithLifecycle(0L)
    val practiceAttempts by container.progress.practiceAttempts.collectAsStateWithLifecycle(emptyList())
    val bookmarks by container.progress.bookmarks.collectAsStateWithLifecycle(emptyList())
    val notes by container.progress.notes.collectAsStateWithLifecycle(emptyList())
    val tutorPromptCount by container.tutor.observeUserPromptCount().collectAsStateWithLifecycle(0)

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

    val badges = remember(completedLessons.size, completedCourses, bestStreak, practiceAttempts.size, practiceCorrect, notes.size, totalSec, tutorPromptCount) {
        ProgressAnalytics.computeBadges(
            completedLessons = completedLessons.size,
            completedCourses = completedCourses,
            streakDays = bestStreak,
            practiceTotal = practiceAttempts.size,
            practiceCorrect = practiceCorrect,
            notesCount = notes.size,
            careersEnrolled = 0,
            totalMinutes = (totalSec / 60L).toInt(),
            tutorQuestions = tutorPromptCount,
        )
    }

    var editingProfile by remember { mutableStateOf(false) }
    val isSignedIn = prefs.signedInAccountId.isNotBlank() && latestAccount?.id == prefs.signedInAccountId
    val displayName = (if (isSignedIn) latestAccount?.displayName else null) ?: profile?.name?.ifBlank { "Learner" } ?: "Learner"
    val initial = displayName.firstOrNull()?.uppercase() ?: "N"
    val aiVerified = modelCfg?.lastStatus == "VERIFIED" && !modelCfg?.fastModel.isNullOrBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Profile Header
        item(key = "profile_hdr") {
            NexoraCard(elevated = true, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.accentMuted)
                            .border(2.dp, colors.accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initial, style = MaterialTheme.typography.headlineMedium, color = colors.accent, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text(
                            if (isSignedIn) latestAccount!!.email else "Guest profile · ${profile?.level ?: "Beginner"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.surfaceInset).border(1.dp, colors.border, CircleShape).clickable { editingProfile = true },
                            contentAlignment = Alignment.Center,
                        ) { Icon(NexoraIcons.Edit, "Edit profile", tint = colors.textSecondary, modifier = Modifier.size(17.dp)) }
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.surfaceInset).border(1.dp, colors.border, CircleShape).clickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center,
                        ) { Icon(NexoraIcons.Settings, "Settings", tint = colors.textSecondary, modifier = Modifier.size(17.dp)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (isSignedIn) {
                    NexoraSecondaryButton("Sign Out", modifier = Modifier.fillMaxWidth(), onClick = {
                        scope.launch { container.auth.signOut() }
                    })
                } else {
                    NexoraPrimaryButton("Sign In / Create Account", modifier = Modifier.fillMaxWidth(), onClick = onOpenAuth)
                }
            }
        }

        // Prominent AI Configuration Card
        item(key = "ai_cfg_card") {
            NexoraCard(
                elevated = true,
                accentBorder = if (aiVerified) colors.success.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.45f),
                onClick = onOpenGeminiSettings,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        NexoraTag(
                            text = if (aiVerified) "AI Verified" else "AI Setup Needed",
                            color = if (aiVerified) colors.success else colors.accentSecondary,
                            containerColor = if (aiVerified) colors.successMuted else colors.accentMuted,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("AI Configuration", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text(
                            if (aiVerified) "Fast: ${modelCfg!!.fastModel} · Strong: ${modelCfg!!.strongModel.ifBlank { modelCfg!!.fastModel }}"
                            else "Add your Gemini API key & auto-discover working models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Icon(NexoraIcons.ChevronRight, null, tint = colors.accentSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }

        // KPIs
        item(key = "kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraMetricCell("Lessons", "${completedLessons.size}", NexoraIcons.CheckCircle, colors.success, Modifier.weight(1f))
                    NexoraMetricCell("Courses", "${allCourses.size}", NexoraIcons.BookOpen, colors.accent, Modifier.weight(1f))
                    NexoraMetricCell("Accuracy", if (practiceAttempts.isEmpty()) "—" else "$accuracy%", NexoraIcons.Target, colors.accentSecondary, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraMetricCell("Streak", "${streak}d", NexoraIcons.Flame, colors.accent, Modifier.weight(1f))
                    NexoraMetricCell("Best", "${bestStreak}d", NexoraIcons.Trophy, colors.accentSecondary, Modifier.weight(1f))
                    NexoraMetricCell("Time", ProgressAnalytics.formatDuration(totalSec), NexoraIcons.Clock, colors.info, Modifier.weight(1f))
                }
            }
        }

        // 7-day activity chart
        item(key = "chart") {
            NexoraCard(elevated = true) {
                NexoraSectionHeader("7-day Study Activity", subtitle = "Logged locally", actionLabel = "History →", onAction = onOpenHistory)
                Spacer(Modifier.height(14.dp))
                WeeklyActivityChart(weekActivity)
            }
        }

        // Quick ecosystem shortcuts
        item(key = "shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile("History", "Progress log", NexoraIcons.History, colors.accent, Modifier.weight(1f), onOpenHistory)
                    ShortcutTile("Notes", "${notes.size} saved", NexoraIcons.Note, colors.accentSecondary, Modifier.weight(1f), onOpenNotes)
                    ShortcutTile("Bookmarks", "${bookmarks.size} saved", NexoraIcons.Bookmark, colors.success, Modifier.weight(1f), onOpenBookmarks)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile("AI Tutor", "Ask doubts", NexoraIcons.Spark, colors.accent, Modifier.weight(1f), onOpenTutor)
                    ShortcutTile("Code Lab", "Python IDE", NexoraIcons.Code, colors.info, Modifier.weight(1f), onOpenCodingStudio)
                    ShortcutTile("Documents", "Q&A notes", NexoraIcons.Document, colors.accentSecondary, Modifier.weight(1f), onOpenDocuments)
                }
            }
        }

        // Achievements
        item(key = "badges") {
            val unlockedCount = badges.count { it.unlocked }
            NexoraSectionHeader("Achievements", subtitle = "$unlockedCount / ${badges.size} unlocked")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                badges.forEach { b ->
                    NexoraCard(elevated = true, padding = 13.dp, accentBorder = if (b.unlocked) colors.accent.copy(alpha = 0.45f) else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(if (b.unlocked) colors.accentMuted else colors.surfaceInset),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(if (b.unlocked) NexoraIcons.Trophy else NexoraIcons.Lock, null, tint = if (b.unlocked) colors.accent else colors.textTertiary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(b.title, style = MaterialTheme.typography.titleMedium, color = if (b.unlocked) colors.textPrimary else colors.textSecondary)
                                Text(b.description, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                            }
                            NexoraTag(
                                text = if (b.unlocked) "Unlocked" else b.progressLabel,
                                color = if (b.unlocked) colors.success else colors.textTertiary,
                                containerColor = if (b.unlocked) colors.successMuted else colors.surfaceInset,
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }

    if (editingProfile) {
        var nameDraft by remember { mutableStateOf(profile?.name ?: "") }
        var bioDraft by remember { mutableStateOf(profile?.bio ?: "") }
        var levelDraft by remember { mutableStateOf(profile?.level ?: "Beginner") }
        AlertDialog(
            onDismissRequest = { editingProfile = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Edit profile", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it.take(36) }, label = { Text("Display name") }, singleLine = true)
                    OutlinedTextField(value = bioDraft, onValueChange = { bioDraft = it.take(140) }, label = { Text("Goal / bio") }, maxLines = 3)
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
                        container.progress.saveProfile(nameDraft, bioDraft, levelDraft, "#FF7900", emptyList())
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
            val barW = gap * 0.50f
            drawLine(colors.borderSubtle, Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), 1.5f)
            points.forEachIndexed { idx, pt ->
                val ratio = pt.minutes.toFloat() / maxMins
                val h = (size.height - 12f) * ratio
                val x = idx * gap + (gap - barW) / 2f
                val y = size.height - 2f - h
                drawRoundRect(colors.surfaceInset, Offset(x, 8f), Size(barW, size.height - 10f), CornerRadius(8f, 8f))
                if (pt.minutes > 0) {
                    drawRoundRect(
                        color = if (idx == points.lastIndex) colors.accent else colors.accentSecondary,
                        topLeft = Offset(x, y),
                        size = Size(barW, h.coerceAtLeast(10f)),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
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
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, elevated = true, padding = 12.dp, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary, maxLines = 1)
    }
}
