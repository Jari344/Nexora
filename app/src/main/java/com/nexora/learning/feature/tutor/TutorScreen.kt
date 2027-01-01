package com.nexora.learning.feature.tutor

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.AiOrbState
import com.nexora.learning.core.designsystem.NexoraAiOrb3D
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraMarkdownText
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.designsystem.TypingIndicatorDots
import com.nexora.learning.core.designsystem.VoiceWaveform
import com.nexora.learning.core.voice.VoiceController
import com.nexora.learning.data.repository.TutorRepository
import kotlinx.coroutines.launch

@Composable
fun TutorScreen(
    lessonId: String?,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    initialPrompt: String? = null,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val lessonRef = remember(lessonId) { lessonId?.let { container.curriculum.lessonRef(it) } }
    var activeThreadId by remember(lessonId) {
        mutableStateOf(if (lessonId.isNullOrBlank()) "general" else "lesson:$lessonId")
    }
    val threads by container.tutor.observeThreads().collectAsStateWithLifecycle(emptyList())
    val messages by container.tutor.observeThread(activeThreadId).collectAsStateWithLifecycle(emptyList())

    val voice = remember { VoiceController(context) }
    val voiceState by voice.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        onDispose {
            container.tutor.cancelGeneration()
            voice.release()
        }
    }
    LaunchedEffect(prefs.ttsSpeed, prefs.ttsVoiceName) {
        voice.setSpeed(prefs.ttsSpeed)
        if (prefs.ttsVoiceName.isNotBlank()) voice.selectVoice(prefs.ttsVoiceName)
    }

    var mode by remember(prefs.defaultTutorMode) { mutableStateOf(prefs.defaultTutorMode) }
    var eli5 by remember(prefs.defaultEli5) { mutableStateOf(prefs.defaultEli5) }
    var draft by remember(initialPrompt) { mutableStateOf(initialPrompt.orEmpty()) }
    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) mode = "programming"
    }
    var generating by remember { mutableStateOf(false) }
    var streamingText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var followUps by remember { mutableStateOf<List<String>>(emptyList()) }
    var showHistory by remember { mutableStateOf(false) }
    var copiedBanner by remember { mutableStateOf(false) }
    var autoSpeakReplies by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingText.length) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (streamingText.isNotEmpty()) 1 else 0).coerceAtLeast(0))
        }
    }

    fun send(text: String, action: String = "ask", bypassCache: Boolean = false, saveUser: Boolean = true) {
        if (generating || text.isBlank()) return
        generating = true
        streamingText = ""
        notice = null
        followUps = emptyList()
        val snapshot = messages
        val title = lessonRef?.lesson?.title ?: text.take(40)
        scope.launch {
            val outcome = container.tutor.streamMessage(
                threadId = activeThreadId,
                threadTitle = title,
                userText = text,
                action = action,
                mode = mode,
                eli5 = eli5 || action == "eli5",
                course = lessonRef?.course,
                lesson = lessonRef?.lesson,
                recentHistory = snapshot,
                bypassCache = bypassCache,
                saveUserMessage = saveUser,
                onPartialText = { partial -> streamingText = partial },
            )
            streamingText = ""
            generating = false
            notice = outcome.notice
            followUps = outcome.followUps
            if (autoSpeakReplies && !outcome.cancelled) {
                val spokenText = messages.lastOrNull()?.content ?: ""
                if (spokenText.isNotBlank()) voice.speakText(spokenText)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            voice.startListening { spoken ->
                autoSpeakReplies = true
                send(spoken, "ask")
            }
        } else {
            notice = "Microphone permission is required for voice questions."
        }
    }

    fun toggleMic() {
        if (voiceState.isListening) {
            voice.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voice.startListening { spoken ->
                autoSpeakReplies = true
                send(spoken, "ask")
            }
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var liveMode by remember { mutableStateOf(com.nexora.learning.data.repository.AiConnectionMode.UNCONFIGURED) }
    LaunchedEffect(prefs.aiBackendUrl, prefs.geminiConnectionMode, prefs.geminiModel) {
        liveMode = container.tutor.resolveLiveAiMode()
    }
    val liveConfigured = liveMode != com.nexora.learning.data.repository.AiConnectionMode.UNCONFIGURED
    val quickActions = listOf(
        Triple("eli5", "ELI5", "Explain this like I'm 5 years old."),
        Triple("example", "Worked Examples", "Give two clear worked examples explaining why each step works."),
        Triple("quiz", "Check Me", "Ask me 1 diagnostic question without revealing the answer."),
        Triple("hint", "Hint Only", "Give me one Socratic hint without spoiling the answer."),
        Triple("mistake", "Fix Mistake", "What misconceptions are most common here and why do they fail?"),
        Triple("summary", "Revision Sheet", "Create a structured Markdown revision summary."),
        Triple("next", "What Next?", "Recommend what I should study next based on my progress."),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
    ) {
        NexoraTopBar(
            title = "AI Personal Teacher",
            subtitle = if (lessonRef != null) "Context: ${lessonRef.lesson.title}" else TutorRepository.modeLabel(mode),
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                        .clickable { showHistory = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.History, contentDescription = "History", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Settings, contentDescription = "Settings", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                }
            },
        )

        // Status + 7 Teaching Modes
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexoraTag(
                        text = when (liveMode) {
                            com.nexora.learning.data.repository.AiConnectionMode.DIRECT_BYOK -> "Gemini AI Ready"
                            com.nexora.learning.data.repository.AiConnectionMode.SERVER_GATEWAY -> "Server AI Ready"
                            com.nexora.learning.data.repository.AiConnectionMode.UNCONFIGURED -> "Setup Gemini · Local Coach"
                        },
                        color = if (liveConfigured) colors.success else colors.warning,
                        containerColor = if (liveConfigured) colors.successMuted else colors.warningMuted,
                        modifier = Modifier.clickable { onOpenSettings() },
                    )
                    if (prefs.learningMemoryEnabled) {
                        NexoraTag("Memory On", color = colors.cyan, containerColor = colors.cyanMuted)
                    }
                }
                if (messages.isNotEmpty()) {
                    Text(
                        "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textTertiary,
                        modifier = Modifier.clickable {
                            voice.stopSpeaking()
                            scope.launch { container.tutor.clearThread(activeThreadId) }
                        },
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TutorRepository.TEACHING_MODES, key = { it.first }) { (id, label) ->
                    NexoraFilterChip(
                        label = label,
                        selected = mode == id && !eli5,
                        onClick = {
                            eli5 = false
                            mode = id
                            scope.launch { container.preferences.setTutorDefaults(id, false) }
                        },
                    )
                }
                item {
                    NexoraFilterChip(
                        label = "ELI5",
                        selected = eli5,
                        onClick = {
                            eli5 = !eli5
                            scope.launch { container.preferences.setTutorDefaults(mode, eli5) }
                        },
                    )
                }
            }

            // Live Voice Waveform Banner (visible when listening or speaking!)
            AnimatedVisibility(visible = voiceState.isListening || voiceState.isSpeaking || voiceState.isPaused) {
                NexoraCard(
                    padding = 10.dp,
                    accentBorder = if (voiceState.isListening) colors.cyan else colors.accent,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = when {
                                voiceState.isListening -> voiceState.partialTranscript.ifBlank { "Listening…" }
                                voiceState.isPaused -> "Voice paused"
                                else -> "Speaking (${String.format("%.2fx", voiceState.speed)})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp),
                        )
                        VoiceWaveform(
                            amplitude = voiceState.amplitude,
                            active = voiceState.isListening || voiceState.isSpeaking,
                            barColor = if (voiceState.isListening) colors.cyan else colors.accent,
                            height = 24.dp,
                            modifier = Modifier.weight(1f),
                        )
                        if (voiceState.isSpeaking) {
                            Icon(NexoraIcons.Pause, "Pause voice", tint = colors.textPrimary, modifier = Modifier.size(18.dp).clickable { voice.pause() })
                        } else if (voiceState.isPaused) {
                            Icon(NexoraIcons.Play, "Resume voice", tint = colors.cyan, modifier = Modifier.size(18.dp).clickable { voice.resume() })
                        }
                        Icon(NexoraIcons.Stop, "Stop voice", tint = colors.error, modifier = Modifier.size(16.dp).clickable {
                            voice.stopListening(); voice.stopSpeaking()
                        })
                    }
                }
            }

            if (notice != null || voiceState.error != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.warningMuted)
                        .border(1.dp, colors.warning.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(NexoraIcons.Warning, null, tint = colors.warning, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(notice ?: voiceState.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text("×", color = colors.textSecondary, modifier = Modifier.clickable { notice = null; voice.clearError() }.padding(horizontal = 4.dp))
                }
            }
        }

        // Central 3D AI Entity header (reacts cleanly to Idle / Listening / Thinking / Responding)
        val orbState = when {
            voiceState.isListening -> AiOrbState.LISTENING
            generating && streamingText.isEmpty() -> AiOrbState.THINKING
            generating || voiceState.isSpeaking -> AiOrbState.RESPONDING
            else -> AiOrbState.IDLE
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NexoraAiOrb3D(
                state = orbState,
                amplitude = voiceState.amplitude,
                reducedMotion = prefs.reducedMotion,
                size = 64.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (orbState) {
                        AiOrbState.LISTENING -> "Listening to your voice…"
                        AiOrbState.THINKING -> "Reasoning through your question…"
                        AiOrbState.RESPONDING -> "Responding live"
                        AiOrbState.IDLE -> "Ready · ${TutorRepository.modeLabel(mode)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = when (liveMode) {
                        com.nexora.learning.data.repository.AiConnectionMode.DIRECT_BYOK -> "Google Gemini · ${prefs.geminiModel}"
                        com.nexora.learning.data.repository.AiConnectionMode.SERVER_GATEWAY -> "Streaming Server Gateway"
                        com.nexora.learning.data.repository.AiConnectionMode.UNCONFIGURED -> "Local Coach · Configure Gemini in Settings"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Conversation Messages
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (messages.isEmpty() && streamingText.isEmpty()) {
                item(key = "welcome") {
                    NexoraCard {
                        Text(
                            if (lessonRef != null) "Teaching: ${lessonRef.lesson.title}" else "Pick a teaching mode and ask anything",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Switch between Beginner Teacher, Interactive Teacher, University Professor, Interview Coach, Practical Mentor, Exam Prep, and Research Assistant. Supports streaming Markdown, syntax-highlighted code, math equations, and voice playback.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                val isLastAssistant = !isUser && messages.lastOrNull()?.id == msg.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (isUser) 290.dp else 360.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (isUser) colors.accentMuted else colors.surface)
                            .border(1.dp, if (isUser) colors.accent.copy(alpha = 0.35f) else colors.border, RoundedCornerShape(13.dp))
                            .padding(13.dp),
                    ) {
                        if (!isUser) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (msg.source == "offline") "Local Lesson Coach" else "${msg.source.uppercase()} · ${TutorRepository.modeLabel(msg.mode)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.source == "offline") colors.warning else colors.cyan,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        NexoraIcons.Volume,
                                        contentDescription = "Read aloud",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp).clickable { voice.speakText(msg.content) },
                                    )
                                    Icon(
                                        NexoraIcons.Copy,
                                        contentDescription = "Copy",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(15.dp).clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("NEXORA Reply", msg.content))
                                            copiedBanner = true
                                        },
                                    )
                                    if (isLastAssistant && !generating) {
                                        Icon(
                                            NexoraIcons.Refresh,
                                            contentDescription = "Regenerate",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(15.dp).clickable {
                                                val prevUser = messages.dropLast(1).lastOrNull { it.role == "user" }
                                                if (prevUser != null) {
                                                    scope.launch {
                                                        container.tutor.removeLastAssistantIfPresent(activeThreadId, msg)
                                                        send(prevUser.content, "ask", bypassCache = true, saveUser = false)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            NexoraMarkdownText(markdown = msg.content, textColor = colors.textPrimary)
                        } else {
                            Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        }
                    }
                }
            }

            if (generating) {
                item(key = "streaming") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(13.dp))
                            .padding(13.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TypingIndicatorDots()
                            Text(
                                if (streamingText.isEmpty()) "Thinking…" else "Streaming…",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent,
                            )
                        }
                        if (streamingText.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            NexoraMarkdownText(markdown = streamingText, textColor = colors.textPrimary)
                        }
                    }
                }
            }
        }

        if (copiedBanner) {
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(1400); copiedBanner = false }
            Text("Copied to clipboard", style = MaterialTheme.typography.labelSmall, color = colors.success, modifier = Modifier.padding(horizontal = 16.dp))
        }

        // Follow-up prompts (or default action chips)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (followUps.isNotEmpty()) {
                items(followUps, key = { "fu_$it" }) { f ->
                    NexoraFilterChip(label = f, selected = false, onClick = { send(f, "ask") })
                }
            }
            items(quickActions, key = { it.first }) { (action, label, prompt) ->
                NexoraFilterChip(label = label, selected = false, onClick = { send(prompt, action) })
            }
        }

        // Composer with real Mic + Send / Stop Generation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.navBarBg)
                .border(1.dp, colors.borderSubtle)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (voiceState.isListening) colors.cyanMuted else colors.surfaceElevated)
                    .border(1.dp, if (voiceState.isListening) colors.cyan else colors.border, RoundedCornerShape(10.dp))
                    .clickable { toggleMic() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    NexoraIcons.Mic,
                    contentDescription = "Speak question",
                    tint = if (voiceState.isListening) colors.cyan else colors.textSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(2400) },
                placeholder = { Text(if (voiceState.isListening) "Listening…" else "Ask your teacher…", color = colors.textTertiary) },
                maxLines = 4,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                ),
            )

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            generating -> colors.errorMuted
                            draft.isNotBlank() -> colors.accent
                            else -> colors.surfaceElevated
                        },
                    )
                    .border(1.dp, if (generating) colors.error.copy(alpha = 0.5f) else colors.borderSubtle, RoundedCornerShape(10.dp))
                    .clickable {
                        if (generating) {
                            container.tutor.cancelGeneration()
                        } else if (draft.isNotBlank()) {
                            val text = draft
                            draft = ""
                            send(text, "ask")
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (generating) NexoraIcons.Stop else NexoraIcons.Send,
                    contentDescription = if (generating) "Stop generation" else "Send message",
                    tint = when {
                        generating -> colors.error
                        draft.isNotBlank() -> colors.onAccent
                        else -> colors.textTertiary
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            containerColor = colors.surface,
            title = { Text("Conversation history", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexoraCard(padding = 10.dp, onClick = {
                        activeThreadId = "session_${System.currentTimeMillis()}"
                        showHistory = false
                    }) {
                        Text("+ New conversation", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                    }
                    threads.take(8).forEach { th ->
                        NexoraCard(padding = 10.dp, onClick = {
                            activeThreadId = th.threadId
                            showHistory = false
                        }) {
                            Text(th.title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(TutorRepository.modeLabel(th.mode), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("Close", color = colors.textSecondary) }
            },
        )
    }
}
