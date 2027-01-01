package com.nexora.learning.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraIconBadge
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMetricCell
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.engine.ProgressAnalytics

@Composable
fun PracticeScreen(
    container: AppContainer,
    isWide: Boolean,
    onStartSession: (String, String) -> Unit,
    onOpenFlashcards: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val attempts by container.progress.practiceAttempts.collectAsStateWithLifecycle(emptyList())
    val cardProgress by container.progress.flashcardProgress.collectAsStateWithLifecycle(emptyList())
    val items = remember { container.curriculum.practiceItems() }
    val allCards = remember { container.curriculum.flashcards() }

    val total = attempts.size
    val correct = attempts.count { it.correct }
    val accuracy = ProgressAnalytics.accuracyPercent(correct, total)
    val missedIds = remember(attempts) {
        val latestByQ = attempts.groupBy { it.questionId }.mapValues { (_, list) -> list.maxByOrNull { it.timestampMs } }
        latestByQ.values.filterNotNull().filter { !it.correct }.map { it.questionId }.toSet()
    }
    val now = remember { System.currentTimeMillis() }
    val dueCards = remember(cardProgress, allCards) {
        val map = cardProgress.associateBy { it.cardId }
        allCards.count { card -> (map[card.id]?.dueAtMs ?: 0L) <= now }
    }

    val modes = remember(items) {
        listOf(
            Triple("SCENARIO", "Scenario Challenges", "Real-world engineering, ML, law & security judgment"),
            Triple("CODING", "Coding Lab", "Python challenges with editor, syntax colors & test cases"),
            Triple("MATH", "Mathematics", "Step-by-step calculus, algebra & linear algebra problems"),
            Triple("PHYSICS", "Physics Numericals", "Unit-checked mechanics, energy & circuit calculations"),
            Triple("MCQ", "Multiple Choice", "Targeted conceptual accuracy checks across subjects"),
            Triple("FILL_BLANK", "Fill in the Blank", "Active recall prompts for exact terminology"),
            Triple("TRUE_FALSE", "True or False", "Spot misconceptions and verify assumptions quickly"),
            Triple("SHORT_ANSWER", "Short Answer", "Explain reasoning checked against key concept rubrics"),
            Triple("PROBLEM_SOLVING", "Problem Solving", "Applied business, finance & quantitative scenarios"),
            Triple("CONCEPTUAL", "Conceptual", "Deep architectural, legal & scientific reasoning"),
        ).map { (type, title, desc) ->
            Triple(type, title, "$desc · ${items.count { it.type == type }} item(s)")
        }
    }

    val weakSubjects = remember(attempts) {
        attempts.groupBy { it.subjectId }
            .map { (sid, list) ->
                val acc = ProgressAnalytics.accuracyPercent(list.count { it.correct }, list.size)
                Triple(sid, container.curriculum.course(sid)?.title ?: sid, acc)
            }
            .filter { it.third < 70 }
            .sortedBy { it.third }
            .take(3)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hdr") {
            Column {
                Text("Practice Lab", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Active problem solving with AI-generated exercises & hints — never spoiling answers early.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textTertiary,
                )
            }
        }

        item(key = "stats") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NexoraMetricCell("Attempts", "$total", NexoraIcons.Practice, colors.accent, Modifier.weight(1f))
                NexoraMetricCell("Accuracy", if (total == 0) "—" else "$accuracy%", NexoraIcons.Target, colors.cyan, Modifier.weight(1f))
                NexoraMetricCell("Due cards", "$dueCards", NexoraIcons.Cards, colors.success, Modifier.weight(1f))
            }
        }

        item(key = "mixed_hero") {
            NexoraCard(accentBorder = colors.accent.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexoraTag("Mixed Session", color = colors.accent, containerColor = colors.accentMuted)
                    Text("${items.size} problems available", style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
                }
                Spacer(Modifier.height(8.dp))
                Text("Run a full cross-disciplinary drill", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Practice coding, mathematics, physics, security, law, business, and AI concepts in one session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraPrimaryButton(
                        text = "Start mixed lab",
                        icon = NexoraIcons.Play,
                        modifier = Modifier.weight(1f),
                        onClick = { onStartSession("all", "all") },
                    )
                    NexoraPrimaryButton(
                        text = "Flashcards",
                        icon = NexoraIcons.Cards,
                        containerColor = colors.cyan,
                        onClick = { onOpenFlashcards("all") },
                    )
                }
                Spacer(Modifier.height(8.dp))
                NexoraTag("Generate courses in Explore AI for tailored lesson practice", color = colors.accentSecondary, containerColor = colors.accentMuted)
            }
        }

        if (missedIds.isNotEmpty()) {
            item(key = "revision") {
                NexoraCard(
                    accentBorder = colors.warning.copy(alpha = 0.4f),
                    onClick = { onStartSession("revision", "all") },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexoraIconBadge(NexoraIcons.Refresh, colors.warning, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Revision Mode", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(
                                "Retry ${missedIds.size} question(s) you previously missed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        NexoraTag("Review", color = colors.warning, containerColor = colors.warningMuted)
                    }
                }
            }
        }

        item(key = "difficulty_row") {
            NexoraSectionHeader(title = "By difficulty")
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Beginner", "Intermediate", "Advanced").forEach { diff ->
                    item {
                        NexoraCard(
                            padding = 12.dp,
                            onClick = { onStartSession("difficulty", diff) },
                        ) {
                            Text(diff, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("${items.count { it.difficulty == diff }} items", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                    }
                }
            }
        }

        if (weakSubjects.isNotEmpty()) {
            item(key = "weak_topics") {
                NexoraCard(accentBorder = colors.error.copy(alpha = 0.35f)) {
                    NexoraSectionHeader(title = "Weak topics to strengthen", subtitle = "Identified from real attempt history")
                    Spacer(Modifier.height(8.dp))
                    weakSubjects.forEach { (sid, title, acc) ->
                        NexoraCard(padding = 10.dp, onClick = { onStartSession("subject", sid) }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                NexoraTag("$acc% accuracy", color = colors.error, containerColor = colors.errorMuted)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }

        item(key = "modes_hdr") {
            NexoraSectionHeader(title = "Practice modes", subtitle = "All 10 question formats · adaptive hints")
        }

        items(modes, key = { it.first }) { (type, title, desc) ->
            val icon = when (type) {
                "CODING" -> NexoraIcons.Code
                "MATH" -> NexoraIcons.Calculator
                "PHYSICS" -> NexoraIcons.Atom
                "PROBLEM_SOLVING" -> NexoraIcons.Briefcase
                "SHORT_ANSWER" -> NexoraIcons.Edit
                else -> NexoraIcons.Lightbulb
            }
            val tint = when (type) {
                "CODING" -> colors.cyan
                "MATH", "PHYSICS" -> colors.accent
                "PROBLEM_SOLVING" -> colors.warning
                else -> colors.success
            }
            NexoraCard(padding = 14.dp, onClick = { onStartSession("type", type) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexoraIconBadge(icon, tint, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
