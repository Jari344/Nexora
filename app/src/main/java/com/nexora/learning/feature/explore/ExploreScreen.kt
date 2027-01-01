package com.nexora.learning.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.database.AiCourseEntity
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIconBadge
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.network.CourseSuggestionDto
import com.nexora.learning.data.repository.AiConnectionMode
import kotlinx.coroutines.launch

/**
 * Screen 4 — 100% AI-Powered Course Discovery & Personalized Course Generator.
 * ZERO hardcoded course catalogue or preloaded demo courses.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenCourse: (String) -> Unit,
    onOpenGeminiSettings: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val savedCourses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val isOnline by container.networkMonitor.observeOnline().collectAsStateWithLifecycle(container.networkMonitor.isOnline())

    var aiMode by remember { mutableStateOf(AiConnectionMode.UNCONFIGURED) }
    LaunchedEffect(prefs.geminiConnectionMode, prefs.aiBackendUrl, prefs.geminiModel) {
        aiMode = container.aiCourses.resolveActiveMode()
    }

    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<List<CourseSuggestionDto>>(emptyList()) }

    // Custom Course Creator Modal state
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftTopic by remember { mutableStateOf("") }
    var draftLevel by remember { mutableStateOf(prefs.preferredDifficulty.ifBlank { "Beginner" }) }
    var draftGoal by remember { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var generateError by remember { mutableStateOf<String?>(null) }
    var duplicateCourse by remember { mutableStateOf<AiCourseEntity?>(null) }

    fun runDiscovery(raw: String) {
        val term = raw.trim()
        if (term.length < 2) return
        query = term
        searching = true
        searchError = null
        scope.launch {
            container.aiCourses.discoverCourses(term, draftLevel, draftGoal).fold(
                onSuccess = { suggestions = it },
                onFailure = {
                    suggestions = emptyList()
                    searchError = it.message ?: "Unable to discover courses."
                },
            )
            searching = false
        }
    }

    fun openCreator(topic: String, level: String = draftLevel) {
        draftTopic = topic
        draftLevel = level
        generateError = null
        duplicateCourse = null
        showCreateDialog = true
    }

    fun startGeneration(forceNew: Boolean) {
        if (draftTopic.trim().length < 2 || generating) return
        generating = true
        generateError = null
        scope.launch {
            if (!forceNew) {
                val dup = container.aiCourses.findDuplicateCourse(draftTopic, draftLevel)
                if (dup != null) {
                    duplicateCourse = dup
                    generating = false
                    return@launch
                }
            }
            duplicateCourse = null
            container.aiCourses.generateCourse(draftTopic, draftLevel, draftGoal, forceNew).fold(
                onSuccess = { course ->
                    generating = false
                    showCreateDialog = false
                    onOpenCourse(course.id)
                },
                onFailure = {
                    generating = false
                    generateError = it.message ?: "Failed to generate course."
                },
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hdr") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI Discovery", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Search any topic — Gemini builds a custom course live.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
                NexoraTag(
                    text = if (!isOnline) "Offline" else if (aiMode == AiConnectionMode.UNCONFIGURED) "No API Key" else "AI Live",
                    color = if (!isOnline || aiMode == AiConnectionMode.UNCONFIGURED) colors.warning else colors.success,
                    containerColor = if (!isOnline || aiMode == AiConnectionMode.UNCONFIGURED) colors.warningMuted else colors.successMuted,
                    modifier = Modifier.clickable { onOpenGeminiSettings() },
                )
            }
        }

        // Dynamic search bar
        item(key = "search_bar") {
            NexoraCard(elevated = true, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(120); searchError = null },
                        placeholder = { Text("Python, Quantum Physics, Law, SQL…", color = colors.textTertiary) },
                        leadingIcon = { Icon(NexoraIcons.Search, null, tint = colors.accentSecondary, modifier = Modifier.size(19.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceInset,
                            unfocusedContainerColor = colors.surfaceInset,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(if (query.trim().length >= 2 && !searching) colors.accent else colors.surfaceInset)
                            .clickable(enabled = query.trim().length >= 2 && !searching) { runDiscovery(query) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (searching) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.onAccent)
                        } else {
                            Icon(NexoraIcons.ArrowRight, "Discover with AI", tint = if (query.trim().length >= 2) colors.onAccent else colors.textTertiary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexoraPrimaryButton(
                        text = if (searching) "Searching AI…" else "Discover Courses",
                        icon = NexoraIcons.Spark,
                        enabled = !searching && query.trim().length >= 2,
                        modifier = Modifier.weight(1f),
                        onClick = { runDiscovery(query) },
                    )
                    NexoraSecondaryButton(
                        text = "Build Custom",
                        accentOutline = true,
                        onClick = { openCreator(query.trim()) },
                    )
                }
            }
        }

        // Empty-input prompt shortcuts (NOT preloaded courses — clicking queries Gemini live)
        if (suggestions.isEmpty() && !searching) {
            item(key = "prompt_starters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ask Gemini to design a course on:", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Python Programming", "Mathematics", "Artificial Intelligence", "Web Development", "Data Science", "Physics", "English Grammar").forEach { topic ->
                            NexoraFilterChip(label = topic, selected = query == topic, onClick = { runDiscovery(topic) })
                        }
                    }
                }
            }
        }

        if (searchError != null) {
            item(key = "search_err") {
                NexoraCard(accentBorder = colors.error.copy(alpha = 0.45f), elevated = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(NexoraIcons.Warning, null, tint = colors.error, modifier = Modifier.size(20.dp))
                        Text(searchError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraSecondaryButton("Retry", icon = NexoraIcons.Refresh, onClick = { runDiscovery(query) })
                        if (aiMode == AiConnectionMode.UNCONFIGURED) {
                            NexoraPrimaryButton("AI Configuration", onClick = onOpenGeminiSettings)
                        }
                    }
                }
            }
        }

        if (searching) {
            item(key = "loading_cards") {
                NexoraCard(elevated = true, padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = colors.accent)
                        Column {
                            Text("Asking Gemini for \"$query\"…", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Generating fresh personalized course options live.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item(key = "results_hdr") {
                NexoraSectionHeader(
                    title = "AI-Suggested Courses",
                    subtitle = "Generated live by Gemini for \"$query\"",
                )
            }
            if (isWide) {
                items(suggestions.chunked(2), key = { row -> row.joinToString("|") { it.title } }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { s ->
                            SuggestionCard(s, Modifier.weight(1f)) {
                                openCreator(s.topic.ifBlank { s.title }, s.difficulty.ifBlank { "Beginner" })
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(suggestions, key = { "${it.title}_${it.difficulty}" }) { s ->
                    SuggestionCard(s) {
                        openCreator(s.topic.ifBlank { s.title }, s.difficulty.ifBlank { "Beginner" })
                    }
                }
            }
        }

        // Saved courses remain browsable offline (clearly marked)
        if (savedCourses.isNotEmpty()) {
            item(key = "saved_hdr") {
                NexoraSectionHeader(
                    title = "Saved Offline (${savedCourses.size})",
                    subtitle = "Previously generated courses stored on this device",
                )
            }
            items(savedCourses.take(6), key = { it.id }) { c ->
                NexoraCard(elevated = true, padding = 14.dp, onClick = { onOpenCourse(c.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexoraIconBadge(NexoraIcons.forCategory(c.categoryId), colors.accent, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${c.difficulty} · ${c.lessonCount} lessons · Saved offline", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                        Icon(NexoraIcons.ChevronRight, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else if (suggestions.isEmpty() && !searching && searchError == null) {
            item(key = "empty_hint") {
                NexoraEmptyState(
                    icon = NexoraIcons.Spark,
                    title = "No preloaded courses by design",
                    message = "Search any subject above or tap Build Custom to generate a complete course, chapters, lessons, practice exercises, and quizzes live with Gemini.",
                    actionLabel = "Build First Course",
                    onAction = { openCreator("") },
                )
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { if (!generating) showCreateDialog = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Create AI Course", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftTopic,
                        onValueChange = { draftTopic = it.take(120); duplicateCourse = null; generateError = null },
                        label = { Text("Course topic") },
                        placeholder = { Text("e.g., Python Programming", color = colors.textTertiary) },
                        singleLine = true,
                        enabled = !generating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Learning level", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Beginner", "Intermediate", "Advanced").forEach { lvl ->
                            NexoraFilterChip(label = lvl, selected = draftLevel == lvl, onClick = { if (!generating) { draftLevel = lvl; duplicateCourse = null } })
                        }
                    }
                    OutlinedTextField(
                        value = draftGoal,
                        onValueChange = { draftGoal = it.take(160) },
                        label = { Text("Learning goal") },
                        placeholder = { Text("e.g., Build real projects & pass interviews", color = colors.textTertiary) },
                        maxLines = 2,
                        enabled = !generating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (duplicateCourse != null) {
                        NexoraCard(accentBorder = colors.accent.copy(alpha = 0.5f), padding = 12.dp) {
                            Text("Similar course already saved!", style = MaterialTheme.typography.labelLarge, color = colors.accentSecondary)
                            Text("\"${duplicateCourse!!.title}\" (${duplicateCourse!!.difficulty}) is already stored offline. Open it to save API quota or generate a brand-new course.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexoraPrimaryButton("Open Saved", modifier = Modifier.weight(1f), onClick = {
                                    val id = duplicateCourse!!.id
                                    showCreateDialog = false
                                    onOpenCourse(id)
                                })
                                NexoraSecondaryButton("Generate New", onClick = { startGeneration(forceNew = true) })
                            }
                        }
                    }

                    if (generating) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
                            Text("Generating syllabus, chapters & roadmap with Gemini…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }

                    if (!generateError.isNullOrBlank()) {
                        Text(generateError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.error)
                    }
                }
            },
            confirmButton = {
                if (duplicateCourse == null) {
                    TextButton(enabled = !generating && draftTopic.trim().length >= 2, onClick = { startGeneration(forceNew = false) }) {
                        Text(if (generating) "Generating…" else "Generate Course", color = colors.accent, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !generating, onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    s: CourseSuggestionDto,
    modifier: Modifier = Modifier,
    onCreate: () -> Unit,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, elevated = true, padding = 16.dp, onClick = onCreate) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            NexoraTag(s.category.ifBlank { "AI Course" }, color = colors.accentSecondary, containerColor = colors.accentMuted)
            NexoraTag("${s.difficulty} · ~${s.estimatedHours}h", color = colors.success, containerColor = colors.successMuted)
        }
        Spacer(Modifier.height(10.dp))
        Text(s.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(s.shortDescription, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (s.keyTopics.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.keyTopics.take(4).forEach { NexoraTag(it) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.whyLearn.ifBlank { "Tailored dynamically by Gemini" }, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text("Generate →", style = MaterialTheme.typography.labelLarge, color = colors.accent, fontWeight = FontWeight.Bold)
        }
    }
}
