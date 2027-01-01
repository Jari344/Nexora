package com.nexora.learning.feature.profile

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.NoteEntity
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import kotlinx.coroutines.launch

@Composable
fun NotesBookmarksScreen(
    initialTab: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(if (initialTab == "bookmarks") "bookmarks" else "notes") }
    var search by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var showComposer by remember { mutableStateOf(false) }

    val notes by container.progress.notes.collectAsStateWithLifecycle(emptyList())
    val bookmarks by container.progress.bookmarks.collectAsStateWithLifecycle(emptyList())

    val filteredNotes = remember(notes, search) {
        if (search.isBlank()) notes else notes.filter {
            it.title.contains(search, ignoreCase = true) || it.content.contains(search, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "Library", onBack = onBack)

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NexoraFilterChip("Notes (${notes.size})", activeTab == "notes", { activeTab = "notes" })
            NexoraFilterChip("Bookmarks (${bookmarks.size})", activeTab == "bookmarks", { activeTab = "bookmarks" })
        }
        Spacer(Modifier.height(12.dp))

        if (activeTab == "notes") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Filter notes…", color = colors.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                )
                NexoraPrimaryButton(
                    text = "New",
                    icon = NexoraIcons.Plus,
                    onClick = { editingNote = null; showComposer = true },
                )
            }
            Spacer(Modifier.height(10.dp))
            if (filteredNotes.isEmpty()) {
                NexoraEmptyState(
                    NexoraIcons.Note,
                    "No notes yet",
                    "Capture summaries directly inside lessons or create a standalone study note.",
                    actionLabel = "Create note",
                    onAction = { editingNote = null; showComposer = true },
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        NexoraCard(onClick = { editingNote = note; showComposer = true }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(note.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                Icon(
                                    NexoraIcons.Delete,
                                    contentDescription = "Delete note",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(18.dp).clickable {
                                        scope.launch { container.progress.deleteNote(note.id) }
                                    },
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(note.content, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            if (!note.lessonId.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Open linked lesson →",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent,
                                    modifier = Modifier.clickable { onOpenLesson(note.lessonId) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (bookmarks.isEmpty()) {
                NexoraEmptyState(
                    NexoraIcons.Bookmark,
                    "No saved lessons",
                    "Tap the bookmark icon inside any lesson to keep it handy for revision.",
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(bookmarks, key = { it.lessonId }) { bm ->
                        NexoraCard(onClick = { onOpenLesson(bm.lessonId) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(bm.subjectTitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                                }
                                Icon(
                                    NexoraIcons.BookmarkFilled,
                                    contentDescription = "Remove bookmark",
                                    tint = colors.accent,
                                    modifier = Modifier.size(19.dp).clickable {
                                        scope.launch {
                                            container.progress.toggleBookmark(bm.lessonId, bm.courseId, bm.title, bm.subjectTitle, true)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showComposer) {
        var titleDraft by remember(editingNote) { mutableStateOf(editingNote?.title ?: "") }
        var bodyDraft by remember(editingNote) { mutableStateOf(editingNote?.content ?: "") }
        AlertDialog(
            onDismissRequest = { showComposer = false },
            containerColor = colors.surface,
            title = { Text(if (editingNote == null) "New note" else "Edit note", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it.take(80) }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = bodyDraft, onValueChange = { bodyDraft = it.take(2000) }, label = { Text("Content") }, minLines = 4, maxLines = 8)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = bodyDraft.isNotBlank(),
                    onClick = {
                        scope.launch {
                            container.progress.saveNote(
                                existingId = editingNote?.id,
                                lessonId = editingNote?.lessonId,
                                courseId = editingNote?.courseId,
                                title = titleDraft,
                                content = bodyDraft,
                            )
                            showComposer = false
                        }
                    },
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showComposer = false }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}
