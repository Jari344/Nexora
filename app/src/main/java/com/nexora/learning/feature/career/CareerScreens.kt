package com.nexora.learning.feature.career

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraDivider
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIconBadge
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.data.model.CareerRoadmap
import kotlinx.coroutines.launch

@Composable
fun CareerScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenCareer: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val roadmaps = remember { container.curriculum.careers() }
    val enrollments by container.careers.enrollments.collectAsStateWithLifecycle(emptyList())
    val milestones by container.careers.milestones.collectAsStateWithLifecycle(emptyList())
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())

    val enrolledIds = remember(enrollments) { enrollments.map { it.careerId }.toSet() }
    val doneMilestones = remember(milestones) { milestones.filter { it.completed }.map { it.milestoneId }.toSet() }
    val completedLessons = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }

    val following = remember(roadmaps, enrolledIds) { roadmaps.filter { it.id in enrolledIds } }
    val allOthers = remember(roadmaps, enrolledIds) { roadmaps.filterNot { it.id in enrolledIds } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hdr") {
            Column {
                Text("Career Roadmaps", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Follow multiple paths simultaneously with structured stages, projects, and checkpoints.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textTertiary,
                )
            }
        }

        if (following.isNotEmpty()) {
            item(key = "active_hdr") {
                NexoraSectionHeader(title = "Your active tracks", subtitle = "${following.size} followed")
            }
            items(following, key = { "active_${it.id}" }) { cr ->
                val pct = computeCareerProgress(container, cr, completedLessons, doneMilestones)
                CareerCard(cr, enrolled = true, progress = pct, onClick = { onOpenCareer(cr.id) })
            }
        }

        item(key = "all_hdr") {
            NexoraSectionHeader(
                title = if (following.isEmpty()) "All career paths" else "Explore more paths",
                subtitle = "${roadmaps.size} specialist roadmaps",
            )
        }

        if (isWide) {
            val rows = allOthers.chunked(2)
            items(rows, key = { row -> row.joinToString("-") { it.id } }) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { cr ->
                        val pct = computeCareerProgress(container, cr, completedLessons, doneMilestones)
                        CareerCard(cr, enrolled = false, progress = pct, modifier = Modifier.weight(1f), onClick = { onOpenCareer(cr.id) })
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(allOthers, key = { it.id }) { cr ->
                val pct = computeCareerProgress(container, cr, completedLessons, doneMilestones)
                CareerCard(cr, enrolled = false, progress = pct, onClick = { onOpenCareer(cr.id) })
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

private fun computeCareerProgress(
    container: AppContainer,
    cr: CareerRoadmap,
    completedLessons: Set<String>,
    doneMilestones: Set<String>,
): Float {
    val subjectIds = cr.stages.flatMap { it.subjectIds }.distinct()
    val totalUnits = subjectIds.size + cr.projects.size + cr.stages.size
    if (totalUnits == 0) return 0f
    val doneSubjects = subjectIds.count { sid ->
        val course = container.curriculum.course(sid)
        course != null && course.lessonCount > 0 && course.allLessons.all { it.id in completedLessons }
    }
    val doneProjects = cr.projects.count { it.id in doneMilestones }
    val doneCheckpoints = cr.stages.indices.count { "${cr.id}_cp_$it" in doneMilestones }
    return (doneSubjects + doneProjects + doneCheckpoints).toFloat() / totalUnits
}

@Composable
private fun CareerCard(
    career: CareerRoadmap,
    enrolled: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val icon = when (career.id) {
        "cybersecurity-engineer" -> NexoraIcons.Shield
        "lawyer" -> NexoraIcons.Scale
        "physicist" -> NexoraIcons.Atom
        "mathematician" -> NexoraIcons.Calculator
        "business-analyst" -> NexoraIcons.Briefcase
        "ai-engineer", "ml-engineer", "robotics-engineer" -> NexoraIcons.Cpu
        else -> NexoraIcons.Code
    }
    val tint = if (enrolled) colors.accent else colors.cyan

    NexoraCard(modifier = modifier, padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            NexoraIconBadge(icon, tint, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(career.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    if (enrolled) NexoraTag("${(progress * 100).toInt()}%", color = colors.accent, containerColor = colors.accentMuted)
                }
                Spacer(Modifier.height(4.dp))
                Text(career.tagline, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexoraTag("${career.stages.size} stages")
                    NexoraTag("${career.projects.size} projects")
                }
                if (enrolled) {
                    Spacer(Modifier.height(10.dp))
                    NexoraProgressBar(progress = progress, color = colors.accent, height = 4.dp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CareerDetailScreen(
    careerId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val career = remember(careerId) { container.curriculum.career(careerId) }
    if (career == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            NexoraTopBar("Roadmap", onBack = onBack)
            NexoraEmptyState(NexoraIcons.Info, "Roadmap not found", "Choose a path from Career.", modifier = Modifier.padding(16.dp))
        }
        return
    }

    val enrollments by container.careers.enrollments.collectAsStateWithLifecycle(emptyList())
    val milestones by container.careers.milestones.collectAsStateWithLifecycle(emptyList())
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())

    val enrolled = enrollments.any { it.careerId == career.id }
    val doneMilestones = remember(milestones) { milestones.filter { it.completed }.map { it.milestoneId }.toSet() }
    val completedLessons = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val progress = computeCareerProgress(container, career, completedLessons, doneMilestones)

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = career.title, subtitle = "${(progress * 100).toInt()}% roadmap progress", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "overview") {
                NexoraCard {
                    Text(career.overview, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    NexoraProgressBar(progress, color = colors.accent, height = 6.dp)
                    Spacer(Modifier.height(14.dp))
                    if (enrolled) {
                        NexoraSecondaryButton(
                            text = "Following this roadmap ✓",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { scope.launch { container.careers.setEnrolled(career.id, false) } },
                        )
                    } else {
                        NexoraPrimaryButton(
                            text = "Follow this career path",
                            icon = NexoraIcons.Plus,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { scope.launch { container.careers.setEnrolled(career.id, true) } },
                        )
                    }
                }
            }

            item(key = "knowledge_skills") {
                NexoraCard {
                    Text("Required knowledge", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    career.requiredKnowledge.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
                    Spacer(Modifier.height(12.dp))
                    NexoraDivider()
                    Spacer(Modifier.height(12.dp))
                    Text("Core skills", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        career.skills.forEach { NexoraTag(it, color = colors.cyan, containerColor = colors.cyanMuted) }
                    }
                }
            }

            item(key = "stages_hdr") {
                NexoraSectionHeader(title = "Learning sequence", subtitle = "Beginner → Intermediate → Advanced")
            }

            items(career.stages.indices.toList(), key = { "stage_$it" }) { idx ->
                val stage = career.stages[idx]
                val cpId = "${career.id}_cp_$idx"
                val cpDone = cpId in doneMilestones
                NexoraCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        NexoraTag(stage.name, color = colors.accent, containerColor = colors.accentMuted)
                        Text("Stage ${idx + 1}", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stage.summary, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    stage.subjectIds.forEach { sid ->
                        val course = container.curriculum.course(sid) ?: return@forEach
                        val doneCount = course.allLessons.count { it.id in completedLessons }
                        val allDone = course.lessonCount > 0 && doneCount == course.lessonCount
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceInset)
                                .border(1.dp, if (allDone) colors.success.copy(alpha = 0.3f) else colors.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable { onOpenCourse(course.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (allDone) NexoraIcons.CheckCircle else NexoraIcons.BookOpen,
                                contentDescription = null,
                                tint = if (allDone) colors.success else colors.cyan,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(course.title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Text("$doneCount/${course.lessonCount}", style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (cpDone) colors.successMuted else colors.surfaceElevated)
                            .border(1.dp, if (cpDone) colors.success.copy(alpha = 0.35f) else colors.border, RoundedCornerShape(8.dp))
                            .clickable {
                                scope.launch {
                                    container.careers.setMilestoneCompleted(career.id, cpId, !cpDone)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (cpDone) NexoraIcons.CheckCircle else NexoraIcons.Target,
                            contentDescription = null,
                            tint = if (cpDone) colors.success else colors.textTertiary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checkpoint: ${stage.checkpointTitle}", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }
            }

            item(key = "projects") {
                NexoraCard {
                    Text("Practical projects", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    career.projects.forEach { proj ->
                        val done = proj.id in doneMilestones
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (done) colors.successMuted else colors.surfaceInset)
                                .border(1.dp, if (done) colors.success.copy(alpha = 0.35f) else colors.borderSubtle, RoundedCornerShape(9.dp))
                                .clickable {
                                    scope.launch { container.careers.setMilestoneCompleted(career.id, proj.id, !done) }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                if (done) NexoraIcons.CheckCircle else NexoraIcons.Code,
                                contentDescription = null,
                                tint = if (done) colors.success else colors.accent,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(proj.description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                Spacer(Modifier.height(4.dp))
                                NexoraTag(proj.stage)
                            }
                        }
                    }
                }
            }

            item(key = "portfolio") {
                NexoraCard {
                    Text("Portfolio recommendations", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    career.portfolioTips.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}
