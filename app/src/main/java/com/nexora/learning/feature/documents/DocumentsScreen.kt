package com.nexora.learning.feature.documents

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.DocumentEntity
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMarkdownText
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.DocumentAnalyzeRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun DocumentsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = container.database.ecosystemDao()
    val docs by dao.observeDocuments().collectAsStateWithLifecycle(emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var question by remember { mutableStateOf("Summarize key concepts and distinguish document facts from extra explanation.") }
    var analyzing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showAddNoteDoc by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (name, mime, text) = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var display = "Imported Document"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) display = c.getString(0) ?: display
                }
                val extracted = when {
                    mimeType.startsWith("text/") || display.endsWith(".md") || display.endsWith(".txt") || display.endsWith(".csv") || display.endsWith(".json") ->
                        resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(24_000) }.orEmpty()
                    mimeType == "application/pdf" ->
                        "[PDF attached: $display] Binary PDF OCR/layout extraction requires the server parser or pasting key text below. NEXORA never fabricates unread PDF content."
                    mimeType.startsWith("image/") ->
                        "[Image attached: $display] Add transcribed notes or connect a vision-capable backend endpoint to extract image text."
                    else ->
                        "[File attached: $display ($mimeType)] Unsupported direct text format on-device."
                }
                Triple(display, mimeType, extracted)
            }
            val entity = DocumentEntity(
                id = "doc_${UUID.randomUUID().toString().take(8)}",
                title = name,
                mimeType = mime,
                extractedText = text,
                sourceUri = uri.toString(),
                uploadedAtMs = System.currentTimeMillis(),
            )
            dao.upsertDocument(entity)
            selectedDoc = entity
            statusBanner = "Imported \"$name\" into local Document Intelligence."
        }
    }

    val filtered = remember(docs, searchQuery) {
        if (searchQuery.isBlank()) docs
        else docs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.extractedText.contains(searchQuery, ignoreCase = true) ||
                it.analysisSummary.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "Documents", subtitle = "Source-grounded study workspace", onBack = onBack)

        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexoraPrimaryButton(
                    text = "Upload PDF / Text / Image",
                    icon = NexoraIcons.Upload,
                    modifier = Modifier.weight(1f),
                    onClick = { picker.launch(arrayOf("text/*", "application/pdf", "image/*")) },
                )
                NexoraSecondaryButton(text = "Paste note", onClick = { showAddNoteDoc = true })
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search across your documents…", color = colors.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (statusBanner != null) {
                Text(statusBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.cyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            NexoraEmptyState(
                NexoraIcons.Document,
                "No documents yet",
                "Upload study notes, markdown/text handouts, PDFs, or images. Q&A distinguishes [From Document] facts from [AI Explanation].",
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { doc ->
                    NexoraCard(onClick = { selectedDoc = doc }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    "${doc.mimeType} · ${doc.extractedText.length} chars indexed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary,
                                )
                            }
                            Icon(
                                NexoraIcons.Delete,
                                "Delete document",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp).clickable {
                                    scope.launch { dao.deleteDocument(doc.id); if (selectedDoc?.id == doc.id) selectedDoc = null }
                                },
                            )
                        }
                        if (doc.analysisSummary.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            NexoraTag("Analyzed", color = colors.success, containerColor = colors.successMuted)
                        }
                    }
                }
            }
        }
    }

    selectedDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { selectedDoc = null },
            containerColor = colors.surface,
            title = { Text(doc.title, color = colors.textPrimary) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        NexoraTag("Source Excerpt (Local)", color = colors.cyan, containerColor = colors.cyanMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(doc.extractedText.take(1000), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    item {
                        OutlinedTextField(
                            value = question,
                            onValueChange = { question = it },
                            label = { Text("Ask about this document") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        NexoraPrimaryButton(
                            text = if (analyzing) "Analyzing…" else "Analyze with AI",
                            enabled = !analyzing,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                analyzing = true
                                scope.launch {
                                    val url = container.preferences.preferences.first().aiBackendUrl
                                    val api = if (url.isNotBlank()) ApiClientFactory.getApi(url) else null
                                    val reply = if (api != null) {
                                        runCatching {
                                            api.analyzeDocument(DocumentAnalyzeRequest(doc.title, doc.extractedText, question)).analysis
                                        }.getOrElse { err ->
                                            "**[Backend Error]** ${err.message ?: "Unable to reach AI backend."}\n\n**[From Document]** First excerpt:\n${doc.extractedText.take(400)}"
                                        }
                                    } else {
                                        "**[From Document]** Local keyword match (no AI backend configured):\n" +
                                            doc.extractedText.split(Regex("(?<=[.!?])\\s+")).filter { s ->
                                                question.lowercase().split(" ").any { w -> w.length > 3 && s.lowercase().contains(w) }
                                            }.take(3).joinToString("\n• ", prefix = "• ").ifBlank { doc.extractedText.take(350) } +
                                            "\n\n**[AI Explanation]** Connect your NEXORA backend (with `AI_API_KEY`) in Settings for full source-grounded summaries and quiz generation."
                                    }
                                    val updated = doc.copy(analysisSummary = reply)
                                    dao.upsertDocument(updated)
                                    selectedDoc = updated
                                    analyzing = false
                                }
                            },
                        )
                    }
                    if (doc.analysisSummary.isNotBlank()) {
                        item {
                            NexoraMarkdownText(doc.analysisSummary, textColor = colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedDoc = null }) { Text("Close", color = colors.textSecondary) } },
        )
    }

    if (showAddNoteDoc) {
        var titleDraft by remember { mutableStateOf("") }
        var textDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddNoteDoc = false },
            containerColor = colors.surface,
            title = { Text("Add educational note", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it.take(60) }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = textDraft, onValueChange = { textDraft = it.take(12_000) }, label = { Text("Paste study text") }, minLines = 4, maxLines = 8)
                }
            },
            confirmButton = {
                TextButton(enabled = textDraft.isNotBlank(), onClick = {
                    scope.launch {
                        val entity = DocumentEntity(
                            id = "doc_${UUID.randomUUID().toString().take(8)}",
                            title = titleDraft.ifBlank { "Study Note" },
                            mimeType = "text/plain",
                            extractedText = textDraft.trim(),
                            sourceUri = "local:note",
                            uploadedAtMs = System.currentTimeMillis(),
                        )
                        dao.upsertDocument(entity)
                        showAddNoteDoc = false
                    }
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = { TextButton(onClick = { showAddNoteDoc = false }) { Text("Cancel", color = colors.textSecondary) } },
        )
    }
}
