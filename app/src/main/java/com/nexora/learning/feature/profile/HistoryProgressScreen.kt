package com.nexora.learning.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMetricCell
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.engine.ProgressAnalytics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screen 12 — Learning History & Progress backed strictly by Room database rows.
 */
@Composable
fun HistoryProgressScreen(
    container: AppContainer,
    isWide: Boolean = false,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val courses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val recentlyViewed by container.progress.recentlyViewed.collectAsStateWithLifecycle(emptyList())
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val answers by container.aiCourses.observeRecentAnswers().collectAsStateWithLifecycle(emptyList())
    val totalSec by container.progress.totalSeconds.collectAsStateWithLifecycle(0L)

    val completedCount = remember(lessonProgress) { lessonProgress.count { it.completed } }
    val correctAnswers = remember(answers) { answers.count { it.isCorrect } }
    val accuracy = ProgressAnalytics.accuracyPercent(correctAnswers, answers.size)
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "History & Progress", subtitle = "Saved locally in Room DB", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "kpis") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraMetricCell("Courses", "${courses.size}", NexoraIcons.BookOpen, colors.accent, Modifier.weight(1f))
                    NexoraMetricCell("Done", "$completedCount", NexoraIcons.CheckCircle, colors.success, Modifier.weight(1f))
                    NexoraMetricCell("Accuracy", if (answers.isEmpty()) "—" else "$accuracy%", NexoraIcons.Target, colors.accentSecondary, Modifier.weight(1f))
                }
            }

            item(key = "study_time") {
                NexoraCard(elevated = true, padding = 14.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Total Study Time", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(ProgressAnalytics.formatDuration(totalSec), style = MaterialTheme.typography.titleLarge, color = colors.accentSecondary)
                    }
                }
            }

            if (recentlyViewed.isEmpty() && answers.isEmpty() && courses.isEmpty()) {
                item(key = "empty") {
                    NexoraEmptyState(
                        icon = NexoraIcons.History,
                        title = "No learning history yet",
                        message = "Generate an AI course, finish lessons, and answer practice questions to build your real study history here.",
                    )
                }
            } else {
                if (recentlyViewed.isNotEmpty()) {
                    item(key = "recent_hdr") { NexoraSectionHeader("Recently Opened Lessons") }
                    items(recentlyViewed, key = { it.lessonId }) { rv ->
                        NexoraCard(elevated = true, padding = 13.dp, onClick = { onOpenLesson(rv.lessonId) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(NexoraIcons.Clock, null, tint = colors.accentSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(rv.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${rv.subjectTitle} · ${dateFmt.format(Date(rv.viewedAtMs))}", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                                }
                                Icon(NexoraIcons.ChevronRight, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (answers.isNotEmpty()) {
                    item(key = "answers_hdr") { NexoraSectionHeader("Recent Practice & Quiz Answers") }
                    items(answers.take(20), key = { it.id }) { ans ->
                        NexoraCard(elevated = true, accentBorder = if (ans.isCorrect) colors.success.copy(alpha = 0.35f) else colors.warning.copy(alpha = 0.35f), padding = 12.dp) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                NexoraTag(ans.itemKind, color = colors.accentSecondary, containerColor = colors.accentMuted)
                                Text(
                                    if (ans.isCorrect) "Correct · ${ans.scorePercent}%" else "Review · ${ans.scorePercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (ans.isCorrect) colors.success else colors.warning,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(ans.userAnswer.ifBlank { "(empty)" }, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (ans.feedback.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(ans.feedback, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (courses.isNotEmpty()) {
                    item(key = "courses_hdr") { NexoraSectionHeader("Generated Course Timeline") }
                    items(courses, key = { "hist_${it.id}" }) { c ->
                        NexoraCard(elevated = true, padding = 13.dp, onClick = { onOpenCourse(c.id) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(NexoraIcons.forCategory(c.categoryId), null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text("${c.difficulty} · ${c.lessonCount} lessons", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                                }
                                Icon(NexoraIcons.ChevronRight, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}
