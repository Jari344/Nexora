package com.nexora.learning.feature.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.CodingFileEntity
import com.nexora.learning.core.database.CodingProjectEntity
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.designsystem.highlightGenericCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun CodingStudioScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onAskAi: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val dao = container.database.ecosystemDao()

    val projects by dao.observeProjects().collectAsStateWithLifecycle(emptyList())
    var selectedProjectId by remember { mutableStateOf<String?>(null) }

    // Seed one starter Python project if workspace is completely empty
    LaunchedEffect(projects.isEmpty()) {
        if (projects.isEmpty()) {
            val pid = "proj_starter_py"
            val now = System.currentTimeMillis()
            dao.upsertProject(CodingProjectEntity(pid, "Starter Python Lab", "python", now))
            dao.upsertFile(
                CodingFileEntity(
                    id = "file_main_py",
                    projectId = pid,
                    fileName = "main.py",
                    language = "python",
                    content = "# NEXORA Coding Studio\ndef greet(name):\n    return \"Hello, \" + name\n\nprint(greet(\"Learner\"))\nnums = [2, 4, 6, 8]\nprint(\"Sum:\", sum(nums))\n",
                    updatedAtMs = now,
                ),
            )
            selectedProjectId = pid
        } else if (selectedProjectId == null || projects.none { it.id == selectedProjectId }) {
            selectedProjectId = projects.first().id
        }
    }

    val activeProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()
    val files by (activeProject?.let { dao.observeFiles(it.id) } ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsStateWithLifecycle(emptyList())

    var selectedFileId by remember(activeProject?.id) { mutableStateOf<String?>(null) }
    val activeFile = files.firstOrNull { it.id == selectedFileId } ?: files.firstOrNull()

    var editorText by remember(activeFile?.id) { mutableStateOf(activeFile?.content ?: "") }
    var consoleOutput by remember { mutableStateOf("Console ready. Save and tap Run to execute supported runtimes.") }
    var consoleError by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var showNewProject by remember { mutableStateOf(false) }

    val highlightTransform = remember {
        VisualTransformation { text: AnnotatedString ->
            TransformedText(highlightGenericCode(text.text), OffsetMapping.Identity)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(
            title = "Coding Studio",
            subtitle = activeProject?.name ?: "Multi-file workspace",
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                        .clickable { showNewProject = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(NexoraIcons.Folder, "New project", tint = colors.textSecondary, modifier = Modifier.size(17.dp)) }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.accentMuted)
                        .clickable { onAskAi("Explain and review this ${activeFile?.language ?: "code"} snippet:\n```${activeFile?.language ?: ""}\n$editorText\n```") },
                    contentAlignment = Alignment.Center,
                ) { Icon(NexoraIcons.Spark, "Explain with AI", tint = colors.accent, modifier = Modifier.size(17.dp)) }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Project Selector
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(projects, key = { it.id }) { proj ->
                    NexoraFilterChip(
                        label = proj.name,
                        selected = proj.id == activeProject?.id,
                        onClick = { selectedProjectId = proj.id },
                    )
                }
            }

            // File Explorer Strip
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(files, key = { it.id }) { f ->
                        NexoraFilterChip(
                            label = f.fileName,
                            selected = f.id == activeFile?.id,
                            onClick = { selectedFileId = f.id },
                        )
                    }
                }
                NexoraTag(
                    text = "+ File",
                    color = colors.cyan,
                    containerColor = colors.cyanMuted,
                    modifier = Modifier.clickable { if (activeProject != null) showNewFile = true },
                )
            }

            // Multi-language Code Editor
            if (activeFile != null) {
                val lineCount = editorText.split("\n").size.coerceAtLeast(8)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.codeBg)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141824))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${activeFile.fileName}  ·  ${activeFile.language.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.textSecondary,
                        )
                        Text(
                            "Save",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.success,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    dao.upsertFile(activeFile.copy(content = editorText, updatedAtMs = System.currentTimeMillis()))
                                    consoleOutput = "Saved ${activeFile.fileName} locally."
                                    consoleError = false
                                }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Column(modifier = Modifier.width(28.dp)) {
                            for (i in 1..lineCount) {
                                Text(
                                    "$i",
                                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp),
                                    color = Color(0xFF565E72),
                                )
                            }
                        }
                        BasicTextField(
                            value = editorText,
                            onValueChange = { editorText = it },
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = Color(0xFFE6EAF2),
                            ),
                            cursorBrush = SolidColor(colors.cyan),
                            visualTransformation = highlightTransform,
                            modifier = Modifier.width(520.dp),
                        )
                    }
                }

                // Run / Save / AI Actions
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexoraPrimaryButton(
                        text = if (running) "Running…" else "Run code",
                        icon = NexoraIcons.Play,
                        containerColor = colors.cyan,
                        enabled = !running,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            running = true
                            scope.launch {
                                dao.upsertFile(activeFile.copy(content = editorText, updatedAtMs = System.currentTimeMillis()))
                                if (activeFile.language.lowercase() != "python") {
                                    consoleOutput = "Runtime '${activeFile.language}' is unavailable in this environment.\nNEXORA never simulates fake execution. Configure an isolated container runner on the backend for ${activeFile.language} — or tap 'AI Explain' for static review."
                                    consoleError = true
                                } else {
                                    val (res, label) = withContext(Dispatchers.Default) {
                                        container.tutor.executeCode("python", editorText, "", emptyList())
                                    }
                                    consoleError = !res.ok
                                    consoleOutput = buildString {
                                        append("[$label · ${res.runtimeMs} ms]\n")
                                        if (res.stdout.isNotBlank()) append(res.stdout).append("\n")
                                        if (!res.error.isNullOrBlank()) append("ERROR: ").append(res.error)
                                        if (res.ok && res.stdout.isBlank()) append("(Exited cleanly with no stdout)")
                                    }
                                }
                                running = false
                            }
                        },
                    )
                    NexoraSecondaryButton(
                        text = "AI Explain",
                        icon = NexoraIcons.Spark,
                        onClick = {
                            onAskAi("Explain this ${activeFile.language} file and suggest improvements:\n```${activeFile.language}\n$editorText\n```")
                        },
                    )
                }

                // Console Output
                NexoraCard(
                    padding = 12.dp,
                    accentBorder = if (consoleError) colors.warning else colors.border,
                ) {
                    Text("Output Console", style = MaterialTheme.typography.labelLarge, color = if (consoleError) colors.warning else colors.cyan)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        consoleOutput,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (consoleError) colors.warning else colors.textPrimary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showNewFile && activeProject != null) {
        var nameDraft by remember { mutableStateOf("helper.py") }
        var langDraft by remember { mutableStateOf("python") }
        AlertDialog(
            onDismissRequest = { showNewFile = false },
            containerColor = colors.surface,
            title = { Text("New file", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it.take(40) }, label = { Text("File name") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("python", "javascript", "html", "css", "java", "cpp")) { lang ->
                            NexoraFilterChip(lang, langDraft == lang, { langDraft = lang })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val fid = "file_${UUID.randomUUID().toString().take(8)}"
                    scope.launch {
                        dao.upsertFile(
                            CodingFileEntity(
                                fid, activeProject.id, nameDraft.ifBlank { "script.py" }, langDraft,
                                starterFor(langDraft), System.currentTimeMillis(),
                            ),
                        )
                        selectedFileId = fid
                        showNewFile = false
                    }
                }) { Text("Create", color = colors.accent) }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Cancel", color = colors.textSecondary) } },
        )
    }

    if (showNewProject) {
        var pName by remember { mutableStateOf("") }
        var pLang by remember { mutableStateOf("python") }
        AlertDialog(
            onDismissRequest = { showNewProject = false },
            containerColor = colors.surface,
            title = { Text("New coding project", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pName, onValueChange = { pName = it.take(40) }, label = { Text("Project name") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("python", "javascript", "html", "css", "java", "cpp")) { lang ->
                            NexoraFilterChip(lang, pLang == lang, { pLang = lang })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = pName.isNotBlank(), onClick = {
                    val pid = "proj_${UUID.randomUUID().toString().take(8)}"
                    val fid = "file_${UUID.randomUUID().toString().take(8)}"
                    val ext = when (pLang) { "javascript" -> "js"; "python" -> "py"; else -> pLang }
                    scope.launch {
                        val now = System.currentTimeMillis()
                        dao.upsertProject(CodingProjectEntity(pid, pName.trim(), pLang, now))
                        dao.upsertFile(CodingFileEntity(fid, pid, "main.$ext", pLang, starterFor(pLang), now))
                        selectedProjectId = pid
                        selectedFileId = fid
                        showNewProject = false
                    }
                }) { Text("Create", color = colors.accent) }
            },
            dismissButton = { TextButton(onClick = { showNewProject = false }) { Text("Cancel", color = colors.textSecondary) } },
        )
    }
}

private fun starterFor(lang: String): String = when (lang) {
    "python" -> "def solve(x):\n    return x * 2\n\nprint(solve(21))\n"
    "javascript" -> "function greet(name) {\n  return `Hello, ${'$'}{name}`;\n}\nconsole.log(greet('NEXORA'));\n"
    "html" -> "<!doctype html>\n<html>\n<body>\n  <h1>NEXORA Lab</h1>\n</body>\n</html>\n"
    "css" -> "body {\n  background: #080A0F;\n  color: #F3F5FA;\n}\n"
    "java" -> "public class Main {\n  public static void main(String[] args) {\n    System.out.println(\"Hello NEXORA\");\n  }\n}\n"
    "cpp" -> "#include <iostream>\nint main() {\n  std::cout << \"Hello NEXORA\\n\";\n  return 0;\n}\n"
    else -> ""
}
