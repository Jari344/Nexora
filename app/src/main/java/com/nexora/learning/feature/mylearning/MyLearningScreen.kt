package com.nexora.learning.feature.mylearning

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar

@Composable
fun MyLearningScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenExplore: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val enrollments by container.progress.enrollments.collectAsStateWithLifecycle(emptyList())
    val progressRows by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val downloads by container.progress.observeDownloadedCourses().collectAsStateWithLifecycle(emptyList())
    val bookmarks by container.progress.bookmarks.collectAsStateWithLifecycle(emptyList())
    val notes by container.progress.notes.collectAsStateWithLifecycle(emptyList())

    val completedIds = remember(progressRows) { progressRows.filter { it.completed }.map { it.lessonId }.toSet() }
    val downloadedIds = remember(downloads) { downloads.map { it.courseId }.toSet() }
    val enrolledCourses = remember(enrollments) {
        enrollments.mapNotNull { container.curriculum.course(it.courseId) }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "My Learning", subtitle = "${enrolledCourses.size} enrolled · ${bookmarks.size} bookmarked", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexoraCard(modifier = Modifier.weight(1f), padding = 12.dp, onClick = onOpenNotes) {
                        Text("Notes", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        Text("${notes.size} saved", style = MaterialTheme.typography.bodySmall, color = colors.accent)
                    }
                    NexoraCard(modifier = Modifier.weight(1f), padding = 12.dp, onClick = onOpenNotes) {
                        Text("Bookmarks", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        Text("${bookmarks.size} lessons", style = MaterialTheme.typography.bodySmall, color = colors.cyan)
                    }
                    NexoraCard(modifier = Modifier.weight(1f), padding = 12.dp) {
                        Text("Offline", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        Text("${downloadedIds.size} courses", style = MaterialTheme.typography.bodySmall, color = colors.success)
                    }
                }
            }

            item { NexoraSectionHeader("Enrolled courses") }
            if (enrolledCourses.isEmpty()) {
                item {
                    NexoraEmptyState(
                        NexoraIcons.BookOpen,
                        "No courses enrolled yet",
                        "Explore Technology, AI, Math, Science, Law, and Business to begin your learning path.",
                        actionLabel = "Browse Library",
                        onAction = onOpenExplore,
                    )
                }
            } else {
                items(enrolledCourses, key = { it.id }) { c ->
                    val done = c.allLessons.count { it.id in completedIds }
                    val ratio = if (c.lessonCount > 0) done.toFloat() / c.lessonCount else 0f
                    NexoraCard(onClick = { onOpenCourse(c.id) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            if (c.id in downloadedIds) NexoraTag("Offline", color = colors.success, containerColor = colors.successMuted)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("$done / ${c.lessonCount} lessons completed", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        Spacer(Modifier.height(8.dp))
                        NexoraProgressBar(ratio, color = colors.cyan)
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item { NexoraSectionHeader("Saved lessons") }
                items(bookmarks.take(6), key = { it.lessonId }) { bm ->
                    NexoraCard(padding = 12.dp, onClick = { onOpenLesson(bm.lessonId) }) {
                        Text(bm.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(bm.subjectTitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    }
                }
            }
        }
    }
}
