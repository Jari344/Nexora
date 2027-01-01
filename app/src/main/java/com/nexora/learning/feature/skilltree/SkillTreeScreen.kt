package com.nexora.learning.feature.skilltree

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar

private data class SkillNode(
    val courseId: String,
    val title: String,
    val stage: Int,
    val prereqs: List<String>,
)

@Composable
fun SkillTreeScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val completedLessons = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }

    val tracks = remember {
        mapOf(
            "AI & CS" to listOf(
                SkillNode("python", "Python", 0, emptyList()),
                SkillNode("mathematics", "Mathematics", 0, emptyList()),
                SkillNode("dsa", "DSA", 1, listOf("python")),
                SkillNode("machine-learning", "Machine Learning", 1, listOf("python", "mathematics")),
                SkillNode("llms", "LLMs", 2, listOf("machine-learning")),
                SkillNode("transformers", "Transformers", 2, listOf("llms")),
                SkillNode("rag", "RAG", 3, listOf("llms")),
                SkillNode("ai-agents", "AI Agents", 3, listOf("rag", "transformers")),
            ),
            "Security & Systems" to listOf(
                SkillNode("web-dev", "Web Dev", 0, emptyList()),
                SkillNode("git", "Git & GitHub", 0, emptyList()),
                SkillNode("cybersecurity", "Cybersecurity", 1, listOf("web-dev")),
                SkillNode("cpp", "C++", 1, listOf("git")),
                SkillNode("ai-engineering", "AI Engineering", 2, listOf("cybersecurity")),
            ),
            "Law & Strategy" to listOf(
                SkillNode("law", "Law & IRAC", 0, emptyList()),
                SkillNode("economics", "Economics", 0, emptyList()),
                SkillNode("finance", "Finance", 1, listOf("economics")),
                SkillNode("business", "Business", 2, listOf("finance", "law")),
            ),
        )
    }

    var activeTrack by remember { mutableStateOf("AI & CS") }
    val nodes = tracks[activeTrack].orEmpty()
    val doneCourses = remember(completedLessons) {
        container.curriculum.courses()
            .filter { c -> c.lessonCount > 0 && c.allLessons.all { it.id in completedLessons } }
            .map { it.id }
            .toSet()
    }
    var selected by remember(activeTrack) { mutableStateOf(nodes.firstOrNull()) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "Skill Tree", subtitle = "Interactive prerequisites & milestones", onBack = onBack)

        Row(modifier = Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tracks.keys.forEach { t ->
                NexoraFilterChip(t, activeTrack == t, { activeTrack = t })
            }
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val stages = nodes.groupBy { it.stage }.toSortedMap()
            stages.forEach { (stageIdx, stageNodes) ->
                item(key = "stage_$stageIdx") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        NexoraTag(
                            text = when (stageIdx) { 0 -> "Foundation"; 1 -> "Core Mastery"; 2 -> "Specialization"; else -> "Frontier" },
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            stageNodes.forEach { node ->
                                val isDone = node.courseId in doneCourses
                                val isUnlocked = node.prereqs.all { it in doneCourses } || stageIdx == 0
                                val isSelected = selected?.courseId == node.courseId
                                val tint = when {
                                    isDone -> colors.success
                                    isUnlocked -> colors.accent
                                    else -> colors.textTertiary
                                }
                                NexoraCard(
                                    modifier = Modifier.weight(1f),
                                    accentBorder = if (isSelected) tint else null,
                                    padding = 12.dp,
                                    onClick = { selected = node },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(tint.copy(alpha = 0.16f))
                                                .border(1.dp, tint, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    isDone -> NexoraIcons.Check
                                                    isUnlocked -> NexoraIcons.Nodes
                                                    else -> NexoraIcons.Lock
                                                },
                                                contentDescription = null,
                                                tint = tint,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(node.title, style = MaterialTheme.typography.titleMedium, color = if (isUnlocked || isDone) colors.textPrimary else colors.textTertiary)
                                            Text(
                                                when { isDone -> "Completed"; isUnlocked -> "Unlocked"; else -> "Locked" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tint,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (stageIdx < stages.lastKey()) {
                            Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                                val cx = size.width / 2f
                                drawLine(colors.border, Offset(cx, 0f), Offset(cx, size.height), 2.dp.toPx())
                            }
                        }
                    }
                }
            }

            selected?.let { node ->
                item(key = "inspector") {
                    val isDone = node.courseId in doneCourses
                    val isUnlocked = node.prereqs.all { it in doneCourses } || node.stage == 0
                    val course = container.curriculum.course(node.courseId)
                    Spacer(Modifier.height(4.dp))
                    NexoraCard(elevated = true, accentBorder = colors.accent.copy(alpha = 0.4f)) {
                        Text(node.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        if (course != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(course.shortDescription, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                        if (node.prereqs.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Prerequisites: ${node.prereqs.joinToString(", ") { pid -> container.curriculum.course(pid)?.title ?: pid }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warning,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        NexoraPrimaryButton(
                            text = when {
                                isDone -> "Review ${node.title}"
                                isUnlocked -> "Open ${node.title}"
                                else -> "Preview locked course"
                            },
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenCourse(node.courseId) },
                        )
                    }
                }
            }
        }
    }
}
