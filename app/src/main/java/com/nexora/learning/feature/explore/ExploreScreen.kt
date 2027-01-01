package com.nexora.learning.feature.explore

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIconBadge
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSearchTrigger
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.data.model.Course

@Composable
fun ExploreScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenSearch: () -> Unit,
    onOpenCourse: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val allCourses = remember { container.curriculum.courses() }
    val progressRows by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val enrollments by container.progress.enrollments.collectAsStateWithLifecycle(emptyList())
    val downloads by container.progress.observeDownloadedCourses().collectAsStateWithLifecycle(emptyList())

    val completedIds = remember(progressRows) { progressRows.filter { it.completed }.map { it.lessonId }.toSet() }
    val enrolledIds = remember(enrollments) { enrollments.map { it.courseId }.toSet() }
    val downloadedIds = remember(downloads) { downloads.map { it.courseId }.toSet() }

    val categories = remember {
        listOf(
            "ALL" to "All",
            "OFFLINE" to "Offline Saved",
            "TECHNOLOGY" to "Technology",
            "AI" to "Artificial Intelligence",
            "SCIENCE" to "Science",
            "OTHER" to "Other Fields",
        )
    }
    var selectedCategory by remember { mutableStateOf("ALL") }

    val grouped = remember(allCourses, selectedCategory, downloadedIds) {
        val filtered = when (selectedCategory) {
            "ALL" -> allCourses
            "OFFLINE" -> allCourses.filter { it.id in downloadedIds }
            else -> allCourses.filter { it.categoryId == selectedCategory }
        }
        val order = listOf("TECHNOLOGY", "AI", "SCIENCE", "OTHER")
        filtered.groupBy { it.categoryId }.entries.sortedBy { order.indexOf(it.key).let { idx -> if (idx < 0) 99 else idx } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title") {
            Column {
                Text("Explore", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    "${allCourses.size} structured subjects across technology, AI, science, and humanities.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textTertiary,
                )
            }
        }

        item(key = "search") {
            NexoraSearchTrigger(placeholder = "Search subjects, lessons, or concepts", onClick = onOpenSearch)
        }

        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories, key = { it.first }) { (id, label) ->
                    NexoraFilterChip(
                        label = label,
                        selected = selectedCategory == id,
                        onClick = { selectedCategory = id },
                    )
                }
            }
        }

        grouped.forEach { (catId, list) ->
            item(key = "cat_hdr_$catId") {
                val title = list.firstOrNull()?.categoryTitle ?: catId
                NexoraSectionHeader(title = title, subtitle = "${list.size} learning paths")
            }

            if (isWide) {
                val rows = list.chunked(2)
                items(rows, key = { row -> row.joinToString("-") { it.id } }) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { course ->
                            ExploreCourseCard(
                                course = course,
                                enrolled = course.id in enrolledIds,
                                completedCount = course.allLessons.count { it.id in completedIds },
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenCourse(course.id) },
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(list, key = { it.id }) { course ->
                    ExploreCourseCard(
                        course = course,
                        enrolled = course.id in enrolledIds,
                        completedCount = course.allLessons.count { it.id in completedIds },
                        onClick = { onOpenCourse(course.id) },
                    )
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ExploreCourseCard(
    course: Course,
    enrolled: Boolean,
    completedCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val tint = when (course.categoryId) {
        "AI" -> colors.accent
        "TECHNOLOGY" -> colors.cyan
        "SCIENCE" -> colors.success
        else -> colors.warning
    }
    val ratio = if (course.lessonCount > 0) completedCount.toFloat() / course.lessonCount else 0f

    NexoraCard(modifier = modifier, padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            NexoraIconBadge(
                icon = NexoraIcons.forSubject(course.id),
                tint = tint,
                size = 40.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (enrolled) {
                        Spacer(Modifier.width(6.dp))
                        NexoraTag(
                            text = if (ratio >= 1f) "Done" else "Enrolled",
                            color = if (ratio >= 1f) colors.success else colors.accent,
                            containerColor = if (ratio >= 1f) colors.successMuted else colors.accentMuted,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = course.shortDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexoraTag(course.difficulty)
                    NexoraTag("${course.lessonCount} lessons")
                    NexoraTag("${course.estimatedHours}h")
                }
                if (enrolled && completedCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    NexoraProgressBar(progress = ratio, color = tint, height = 4.dp)
                }
            }
        }
    }
}
