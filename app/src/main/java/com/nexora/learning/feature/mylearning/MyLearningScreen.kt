package com.nexora.learning.feature.mylearning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraCircularProgressRing
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import kotlinx.coroutines.launch

/**
 * Courses Tab — Lists all AI-generated courses persisted in Room (available offline).
 */
@Composable
fun MyLearningScreen(
    container: AppContainer,
    isWide: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenHistory: () -> Unit = {},
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val courses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val courseEntities by container.aiCourses.observeAllCourseEntities().collectAsStateWithLifecycle(emptyList())
    val progressRows by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val bookmarks by container.progress.bookmarks.collectAsStateWithLifecycle(emptyList())

    val entityById = remember(courseEntities) { courseEntities.associateBy { it.id } }
    val completedIds = remember(progressRows) { progressRows.filter { it.completed }.map { it.lessonId }.toSet() }
    var filterMode by remember { mutableStateOf("ALL") }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    val filtered = remember(courses, filterMode, completedIds, entityById) {
        when (filterMode) {
            "BOOKMARKED" -> courses.filter { entityById[it.id]?.isBookmarked == true }
            "COMPLETED" -> courses.filter { c -> c.lessonCount > 0 && c.allLessons.all { it.id in completedIds } }
            else -> courses
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        if (onBack != null) {
            NexoraTopBar(title = "My Courses", subtitle = "${courses.size} AI-generated", onBack = onBack)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (isWide) 28.dp else 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("My Courses", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Text("${courses.size} saved offline on this device", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                NexoraTag("History", color = colors.accentSecondary, containerColor = colors.accentMuted, modifier = Modifier.clickable(onClick = onOpenHistory))
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "filters") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexoraFilterChip("All (${courses.size})", filterMode == "ALL", { filterMode = "ALL" })
                    NexoraFilterChip("Bookmarked", filterMode == "BOOKMARKED", { filterMode = "BOOKMARKED" })
                    NexoraFilterChip("Completed", filterMode == "COMPLETED", { filterMode = "COMPLETED" })
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    NexoraEmptyState(
                        icon = NexoraIcons.BookOpen,
                        title = if (courses.isEmpty()) "No courses generated yet" else "No courses in this filter",
                        message = if (courses.isEmpty()) {
                            "Head to AI Discovery to generate a complete personalized course on any topic."
                        } else {
                            "Switch filter tabs or generate a new AI course."
                        },
                        actionLabel = "Discover with AI",
                        onAction = onOpenExplore,
                    )
                }
            } else {
                items(filtered, key = { it.id }) { c ->
                    val done = c.allLessons.count { it.id in completedIds }
                    val ratio = if (c.lessonCount > 0) done.toFloat() / c.lessonCount else 0f
                    val meta = entityById[c.id]
                    NexoraCard(elevated = true, padding = 16.dp, onClick = { onOpenCourse(c.id) }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            NexoraCircularProgressRing(progress = ratio, size = 54.dp, strokeWidth = 5.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Icon(
                                        NexoraIcons.Delete,
                                        contentDescription = "Delete course",
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(18.dp).clickable { deleteTarget = c.id },
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "$done/${c.lessonCount} lessons · ${c.difficulty}" + (if (meta?.model?.isNotBlank() == true) " · ${meta.model}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(8.dp))
                                NexoraProgressBar(ratio, color = if (ratio >= 1f) colors.success else colors.accent, height = 5.dp)
                            }
                        }
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item(key = "bm_hdr") {
                    Spacer(Modifier.height(6.dp))
                    NexoraSectionHeader("Bookmarked Lessons", actionLabel = "All notes →", onAction = onOpenNotes)
                }
                items(bookmarks.take(5), key = { it.lessonId }) { bm ->
                    NexoraCard(elevated = true, padding = 13.dp, onClick = { onOpenLesson(bm.lessonId) }) {
                        Text(bm.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(bm.subjectTitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    deleteTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.surfaceElevated,
            title = { Text("Delete saved course?", color = colors.textPrimary) },
            text = { Text("Removes this AI-generated course and its lessons from this device. Your overall study stats remain safe.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.aiCourses.deleteCourse(id)
                        deleteTarget = null
                    }
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}
