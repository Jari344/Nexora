package com.nexora.learning.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenCareer: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val results = remember(query) { container.curriculum.search(query) }
    val suggestions = remember {
        listOf("Python", "Transformers", "RAG", "Cybersecurity", "Mathematics", "Law", "Physics", "Bayes", "IRAC", "Business")
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        NexoraTopBar(title = "Search", onBack = onBack)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("What do you want to learn today?", color = colors.textTertiary) },
            leadingIcon = { Icon(NexoraIcons.Search, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(19.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .focusRequester(focusRequester),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
            ),
        )

        Spacer(Modifier.height(14.dp))

        if (query.isBlank()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Popular topics", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestions.forEach { term ->
                        NexoraFilterChip(label = term, selected = false, onClick = { query = term })
                    }
                }
            }
        } else if (results.isEmpty()) {
            NexoraEmptyState(
                icon = NexoraIcons.Search,
                title = "No matches for \"$query\"",
                message = "Try broader terms like AI, Python, math, law, finance, or security.",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(results, key = { it.id }) { hit ->
                    val badgeColor = when (hit.kind) {
                        "Course" -> colors.accent
                        "Career" -> colors.warning
                        else -> colors.cyan
                    }
                    NexoraCard(
                        padding = 14.dp,
                        onClick = {
                            when (hit.kind) {
                                "Course" -> hit.courseId?.let(onOpenCourse)
                                "Lesson" -> hit.lessonId?.let(onOpenLesson)
                                "Career" -> hit.careerId?.let(onOpenCareer)
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                NexoraTag(hit.kind, color = badgeColor, containerColor = badgeColor.copy(alpha = 0.14f))
                                Spacer(Modifier.height(6.dp))
                                Text(hit.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(NexoraIcons.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
