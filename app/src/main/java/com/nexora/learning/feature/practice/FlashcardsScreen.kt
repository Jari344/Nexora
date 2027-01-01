package com.nexora.learning.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraDivider
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import kotlinx.coroutines.launch

@Composable
fun FlashcardsScreen(
    subjectId: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val progress by container.progress.flashcardProgress.collectAsStateWithLifecycle(emptyList())
    val allCards = remember(subjectId) {
        val list = container.curriculum.flashcards()
        if (subjectId == "all") list else list.filter { it.subjectId == subjectId }.ifEmpty { list }
    }
    val progressMap = remember(progress) { progress.associateBy { it.cardId } }
    val orderedDeck = remember(allCards, progressMap.isEmpty()) {
        allCards.sortedBy { progressMap[it.id]?.dueAtMs ?: 0L }
    }

    var idx by remember { mutableIntStateOf(0) }
    var reviewed by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(
            title = "Flashcards",
            subtitle = "Spaced repetition · $reviewed reviewed",
            onBack = onBack,
        )

        if (orderedDeck.isEmpty() || idx >= orderedDeck.size) {
            NexoraEmptyState(
                icon = NexoraIcons.CheckCircle,
                title = "Deck complete",
                message = "You reviewed $reviewed card(s). Intervals have been scheduled in your local database.",
                actionLabel = "Review again",
                onAction = { idx = 0; revealed = false; showHint = false },
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        val card = orderedDeck[idx]
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NexoraTag(card.subjectTitle, color = colors.cyan, containerColor = colors.cyanMuted)
                    Text("${idx + 1} / ${orderedDeck.size}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                }

                NexoraCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = if (revealed) colors.accent.copy(alpha = 0.45f) else colors.border,
                    onClick = { revealed = !revealed },
                    padding = 26.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (revealed) "ANSWER" else "PROMPT",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (revealed) colors.accent else colors.textTertiary,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (revealed) card.back else card.front,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        if (!revealed && card.hint.isNotBlank()) {
                            Spacer(Modifier.height(20.dp))
                            NexoraDivider()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (showHint) "Hint: ${card.hint}" else "Tap here for a hint",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warning,
                                modifier = Modifier.clickable { showHint = true },
                            )
                        }
                    }
                }
            }

            if (!revealed) {
                NexoraPrimaryButton(
                    text = "Reveal answer",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { revealed = true },
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("How well did you recall this?", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ratings = listOf(
                            Triple(1, "Again", colors.error),
                            Triple(3, "Hard", colors.warning),
                            Triple(4, "Good", colors.cyan),
                            Triple(5, "Easy", colors.success),
                        )
                        ratings.forEach { (q, lbl, tint) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tint.copy(alpha = 0.14f))
                                    .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        scope.launch {
                                            container.progress.reviewFlashcard(card.id, card.subjectId, q)
                                        }
                                        reviewed += 1
                                        idx += 1
                                        revealed = false
                                        showHint = false
                                    }
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelLarge, color = tint, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
