package com.nexora.learning.feature.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.designsystem.ThemeMode
import com.nexora.learning.core.reminders.ReminderScheduler
import com.nexora.learning.data.repository.ConnectionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    prefs: UserPreferences,
    onBack: () -> Unit,
    onResetCompleted: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var backendUrl by remember(prefs.aiBackendUrl) { mutableStateOf(prefs.aiBackendUrl) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var reminderHour by remember(prefs.reminderHour) { mutableIntStateOf(prefs.reminderHour) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            scope.launch {
                container.preferences.setReminder(true, reminderHour, 0)
                ReminderScheduler.scheduleDaily(context, reminderHour, 0)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(title = "Settings", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Theme & Motion Accessibility
            item(key = "theme") {
                NexoraCard {
                    Text("Appearance & Motion", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.SYSTEM to "System").forEach { (m, label) ->
                            NexoraFilterChip(
                                label = label,
                                selected = prefs.themeMode == m,
                                onClick = { scope.launch { container.preferences.setThemeMode(m) } },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reduced motion", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            Text("Calms 3D orb rotation, transitions, and shimmer effects.", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                        Switch(
                            checked = prefs.reducedMotion,
                            onCheckedChange = { on -> scope.launch { container.preferences.setReducedMotion(on) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accent),
                        )
                    }
                }
            }

            // Anonymous Cloud Progress Sync
            item(key = "cloud_sync") {
                var syncStatus by remember { mutableStateOf<String?>(null) }
                NexoraCard {
                    Text("Anonymous Cloud Sync", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "No login required. Sync uses a random anonymous installation ID. If you uninstall without exporting, cloud snapshots cannot be recovered by email until optional accounts are added.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraPrimaryButton(
                            text = "Backup now",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val url = prefs.aiBackendUrl
                                    val api = com.nexora.learning.core.network.ApiClientFactory.getApi(url)
                                    if (api == null) {
                                        syncStatus = "Configure your NEXORA backend URL above to enable cloud sync."
                                    } else {
                                        val installId = container.preferences.ensureInstallationId()
                                        val done = container.progress.lessonProgress.first().count { it.completed }
                                        val attempts = container.progress.practiceAttempts.first()
                                        val notesCnt = container.progress.notes.first().size
                                        val xp = com.nexora.learning.core.engine.ProgressAnalytics.computeXp(done, attempts.count { it.correct }, 0, 0, 0)
                                        syncStatus = runCatching {
                                            val resp = api.syncPush(
                                                com.nexora.learning.core.network.SyncPushRequest(
                                                    installationId = installId,
                                                    snapshot = com.nexora.learning.core.network.SyncSnapshotDto(
                                                        completedLessons = done,
                                                        practiceAttempts = attempts.size,
                                                        notesCount = notesCnt,
                                                        xp = xp,
                                                        level = com.nexora.learning.core.engine.ProgressAnalytics.computeLevel(xp),
                                                    ),
                                                ),
                                            )
                                            container.preferences.setLastSyncMs(resp.updatedAtMs)
                                            "Synced anonymously (ID: ${installId.take(10)}…) · $xp XP"
                                        }.getOrElse { err -> "Sync failed: ${err.message}" }
                                    }
                                }
                            },
                        )
                        NexoraSecondaryButton("Check", onClick = {
                            scope.launch {
                                val api = com.nexora.learning.core.network.ApiClientFactory.getApi(prefs.aiBackendUrl)
                                if (api == null) syncStatus = "Backend URL not configured."
                                else {
                                    val installId = container.preferences.ensureInstallationId()
                                    syncStatus = runCatching {
                                        val pulled = api.syncPull(installId).snapshot
                                        if (pulled == null) "No cloud snapshot saved yet."
                                        else "Cloud snapshot: ${pulled.completedLessons} lessons · ${pulled.xp} XP · Lv.${pulled.level}"
                                    }.getOrElse { "Pull failed: ${it.message}" }
                                }
                            }
                        })
                    }
                    if (syncStatus != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(syncStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.cyan)
                    }
                }
            }

            // Daily Goal
            item(key = "goal") {
                NexoraCard {
                    Text("Daily learning goal", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text("Currently ${prefs.dailyGoalMinutes} minutes / day", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30, 45, 60).forEach { mins ->
                            NexoraFilterChip(
                                label = "${mins}m",
                                selected = prefs.dailyGoalMinutes == mins,
                                onClick = { scope.launch { container.preferences.setDailyGoals(mins, if (mins >= 30) 3 else 2) } },
                            )
                        }
                    }
                }
            }

            // Daily Reminder
            item(key = "reminders") {
                NexoraCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Learning reminders", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Daily local notification (${String.format("%02d:00", reminderHour)})", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                        Switch(
                            checked = prefs.reminderEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        scope.launch {
                                            container.preferences.setReminder(true, reminderHour, 0)
                                            ReminderScheduler.scheduleDaily(context, reminderHour, 0)
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        container.preferences.setReminder(false, reminderHour, 0)
                                        ReminderScheduler.cancel(context)
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accent),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(8 to "8 AM", 13 to "1 PM", 19 to "7 PM", 21 to "9 PM").forEach { (h, lbl) ->
                            NexoraFilterChip(
                                label = lbl,
                                selected = reminderHour == h,
                                onClick = {
                                    reminderHour = h
                                    scope.launch {
                                        container.preferences.setReminder(prefs.reminderEnabled, h, 0)
                                        if (prefs.reminderEnabled) ReminderScheduler.scheduleDaily(context, h, 0)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // AI Backend Gateway
            item(key = "ai_backend") {
                NexoraCard {
                    Text("AI Backend Gateway (AI_API_KEY)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Connect your self-hosted NEXORA 2.0 backend configured with env var AI_API_KEY on the server (never put API keys in Android source, APK, or Git). Leave blank to use Local Lesson Coach offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it; testStatus = null },
                        placeholder = { Text("https://api.example.com or http://10.0.2.2:8787", color = colors.textTertiary) },
                        singleLine = true,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraPrimaryButton(
                            text = "Save URL",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    container.preferences.setAiConfig(backendUrl)
                                    testStatus = if (backendUrl.isBlank()) "Cleared — Local Lesson Coach active." else "Backend URL saved."
                                }
                            },
                        )
                        NexoraSecondaryButton(
                            text = if (testing) "Checking…" else "Test",
                            enabled = !testing,
                            onClick = {
                                testing = true
                                scope.launch {
                                    testStatus = when (val res = container.tutor.checkBackend(backendUrl)) {
                                        is ConnectionStatus.Unconfigured -> "Unconfigured — Local Lesson Coach active."
                                        is ConnectionStatus.Connected -> "Connected · v${res.health.version} · provider=${res.health.provider} · stream=${res.health.streamingEnabled}"
                                        is ConnectionStatus.Error -> "Error: ${res.message}"
                                    }
                                    testing = false
                                }
                            },
                        )
                    }
                    if (testStatus != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(testStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.cyan)
                    }
                }
            }

            // Learning Memory & Privacy Controls
            item(key = "memory_privacy") {
                var memoryPreview by remember { mutableStateOf<String?>(null) }
                NexoraCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Learning Memory", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Shares compact goals, accuracy & weak topics with your AI Tutor.", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                        Switch(
                            checked = prefs.learningMemoryEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.preferences.setLearningMemoryEnabled(enabled) }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accent),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraSecondaryButton(
                            text = "Inspect memory",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val m = container.tutor.buildCurrentLearningMemory()
                                    memoryPreview = if (m == null) {
                                        "Learning Memory is turned off."
                                    } else {
                                        "Level: ${m.level}\nEnrolled: ${m.enrolledCourses.joinToString(", ").ifBlank { "None" }}\nCompleted: ${m.completedLessons.size} lesson(s)\nQuiz Accuracy: ${m.quizAccuracy?.let { "$it%" } ?: "N/A"}\nWeak Topics: ${m.weakTopics.joinToString(", ").ifBlank { "None yet" }}"
                                    }
                                }
                            },
                        )
                        NexoraSecondaryButton(
                            text = "Clear AI chats",
                            onClick = {
                                scope.launch {
                                    container.tutor.clearAllConversations()
                                    memoryPreview = "All AI conversation history deleted."
                                }
                            },
                        )
                    }
                    if (memoryPreview != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(memoryPreview.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.cyan)
                    }
                }
            }

            // Voice & Practice Preferences
            item(key = "voice_prefs") {
                NexoraCard {
                    Text("Voice narration speed", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f).forEach { spd ->
                            NexoraFilterChip(
                                label = "${spd}x",
                                selected = kotlin.math.abs(prefs.ttsSpeed - spd) < 0.05f,
                                onClick = { scope.launch { container.preferences.setVoicePrefs(spd, prefs.ttsVoiceName) } },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Practice feedback timing", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraFilterChip("Immediate", prefs.feedbackMode == "immediate", { scope.launch { container.preferences.setFeedbackMode("immediate") } })
                        NexoraFilterChip("End of session", prefs.feedbackMode == "end", { scope.launch { container.preferences.setFeedbackMode("end") } })
                    }
                }
            }

            // Data Export & Reset
            item(key = "data") {
                NexoraCard {
                    Text("Local data & privacy", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("Your progress, notes, bookmarks, and chat threads live strictly in SQLite on this device.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraSecondaryButton(
                            text = "Export summary",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val lessonsDone = container.progress.lessonProgress.first().count { it.completed }
                                    val attempts = container.progress.practiceAttempts.first().size
                                    val notesCount = container.progress.notes.first().size
                                    val totalSecs = container.progress.totalSeconds.first()
                                    val summary = "NEXORA Progress Export\nCompleted lessons: $lessonsDone\nPractice attempts: $attempts\nSaved notes: $notesCount\nTotal study minutes: ${totalSecs / 60}"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Export NEXORA Progress"))
                                }
                            },
                        )
                        NexoraSecondaryButton(
                            text = "Reset data",
                            onClick = { showResetConfirm = true },
                        )
                    }
                }
            }

            item(key = "about") {
                NexoraCard {
                    Text("NEXORA v1.0.0", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                    Text("Application ID: com.nexora.learning", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = colors.surface,
            title = { Text("Reset all local data?", color = colors.textPrimary) },
            text = { Text("This permanently clears progress, notes, bookmarks, career tracking, and settings on this device.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        ReminderScheduler.cancel(context)
                        container.progress.resetAllUserData()
                        container.preferences.resetAll()
                        showResetConfirm = false
                        onResetCompleted()
                    }
                }) { Text("Reset", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}
