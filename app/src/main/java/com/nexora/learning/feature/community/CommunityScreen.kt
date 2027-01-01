package com.nexora.learning.feature.community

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.CommunityPostEntity
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun CommunityScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val dao = container.database.ecosystemDao()
    val profile by container.progress.profile.collectAsStateWithLifecycle(null)

    val rooms = remember {
        listOf(
            "all" to "All Rooms",
            "ai-ml" to "AI & ML",
            "programming" to "Programming",
            "math-science" to "Math & Physics",
            "law-business" to "Law & Strategy",
            "cybersecurity" to "Cybersecurity",
        )
    }
    var activeRoom by remember { mutableStateOf("all") }
    val posts by dao.observePosts(activeRoom).collectAsStateWithLifecycle(emptyList())
    var showComposer by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // Non-invasive safety note: seed nothing fake pretending live users replied
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "Community", subtitle = "Moderated subject study rooms", onBack = onBack)

        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NexoraCard(padding = 11.dp, accentBorder = colors.cyan.copy(alpha = 0.3f)) {
                Text(
                    "Safe Study Guidelines · Local Room Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.cyan,
                )
                Text(
                    "No private messaging or unmoderated contact. Posts stay local until you connect a live moderated NEXORA backend. Tap the flag icon to report and hide content.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(rooms, key = { it.first }) { (id, label) ->
                    NexoraFilterChip(label, activeRoom == id, { activeRoom = id })
                }
            }
            NexoraPrimaryButton(
                text = "Start discussion",
                icon = NexoraIcons.Plus,
                modifier = Modifier.fillMaxWidth(),
                onClick = { showComposer = true },
            )
            if (feedback != null) {
                Text(feedback.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.success)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (posts.isEmpty()) {
            NexoraEmptyState(
                NexoraIcons.Users,
                "No discussions in this room yet",
                "Post a study question or insight to start a moderated topic thread.",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(posts, key = { it.id }) { post ->
                    NexoraCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            NexoraTag(rooms.firstOrNull { it.first == post.roomId }?.second ?: post.roomId, color = colors.accent, containerColor = colors.accentMuted)
                            Icon(
                                NexoraIcons.Flag,
                                "Report post",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(16.dp).clickable {
                                    scope.launch {
                                        dao.markPostReported(post.id)
                                        feedback = "Post reported and hidden locally."
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(post.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(post.content, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        Spacer(Modifier.height(8.dp))
                        Text("By ${post.authorName}", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    }
                }
            }
        }
    }

    if (showComposer) {
        var titleDraft by remember { mutableStateOf("") }
        var bodyDraft by remember { mutableStateOf("") }
        val roomDraft = if (activeRoom == "all") "ai-ml" else activeRoom
        AlertDialog(
            onDismissRequest = { showComposer = false },
            containerColor = colors.surface,
            title = { Text("New study discussion", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it.take(100) }, label = { Text("Question or topic title") }, singleLine = true)
                    OutlinedTextField(value = bodyDraft, onValueChange = { bodyDraft = it.take(1200) }, label = { Text("Details (no personal contact info)") }, minLines = 3, maxLines = 6)
                }
            },
            confirmButton = {
                TextButton(enabled = titleDraft.isNotBlank() && bodyDraft.isNotBlank(), onClick = {
                    val lower = "$titleDraft $bodyDraft".lowercase()
                    if (listOf("password", "credit card", "doxx").any { it in lower }) {
                        feedback = "Blocked by safety filter: remove sensitive info."
                        showComposer = false
                    } else {
                        scope.launch {
                            dao.upsertPost(
                                CommunityPostEntity(
                                    id = "post_${UUID.randomUUID().toString().take(8)}",
                                    roomId = roomDraft,
                                    authorName = profile?.name?.ifBlank { "Learner" } ?: "Learner",
                                    title = titleDraft.trim(),
                                    content = bodyDraft.trim(),
                                    createdAtMs = System.currentTimeMillis(),
                                ),
                            )
                            feedback = "Discussion posted."
                            showComposer = false
                        }
                    }
                }) { Text("Post", color = colors.accent) }
            },
            dismissButton = { TextButton(onClick = { showComposer = false }) { Text("Cancel", color = colors.textSecondary) } },
        )
    }
}
