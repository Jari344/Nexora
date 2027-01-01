package com.nexora.learning.feature.profile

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraDivider
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.network.GeminiApiClient
import com.nexora.learning.core.security.CredentialFormat
import kotlinx.coroutines.launch

private enum class StatusTone { NEUTRAL, SUCCESS, ERROR, INFO }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())

    var selectedMode by remember(prefs.geminiConnectionMode) {
        mutableStateOf(
            when (prefs.geminiConnectionMode) {
                "gateway" -> "gateway"
                else -> "direct"
            },
        )
    }

    // Direct BYOK state (actual key is loaded securely from Android Keystore only when needed)
    var savedMaskedPreview by remember { mutableStateOf(container.secureCredentials.getMaskedGeminiKeyPreview()) }
    var keyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var modelInput by remember(prefs.geminiModel) { mutableStateOf(prefs.geminiModel) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    // Server Gateway state
    var backendUrl by remember(prefs.aiBackendUrl) { mutableStateOf(prefs.aiBackendUrl) }

    // Shared connection status banner
    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusTone by remember { mutableStateOf(StatusTone.NEUTRAL) }

    val hasSavedKey = !savedMaskedPreview.isNullOrBlank()
    val hasGatewayUrl = backendUrl.trim().isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NexoraTopBar(
            title = "Google Gemini API",
            subtitle = "Secure key & connection settings",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Current Connection Status Overview
            item(key = "status_overview") {
                val activeLabel = when {
                    selectedMode == "direct" && hasSavedKey -> "Direct Gemini Key Configured"
                    selectedMode == "gateway" && hasGatewayUrl -> "Server Gateway Configured"
                    else -> "Not Configured · Offline Curriculum"
                }
                val activeColor = when {
                    (selectedMode == "direct" && hasSavedKey) || (selectedMode == "gateway" && hasGatewayUrl) -> colors.success
                    else -> colors.warning
                }
                NexoraCard(accentBorder = activeColor.copy(alpha = 0.4f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CONNECTION STATUS", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                            Spacer(Modifier.height(3.dp))
                            Text(activeLabel, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (selectedMode == "direct") {
                                    "Model: ${GeminiApiClient.normalizeModel(modelInput)}" + (if (hasSavedKey) " · Stored securely ($savedMaskedPreview)" else "")
                                } else {
                                    if (hasGatewayUrl) "Gateway: ${backendUrl.trim()}" else "No server URL configured"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            if (activeColor == colors.success) NexoraIcons.CheckCircle else NexoraIcons.Key,
                            contentDescription = null,
                            tint = activeColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // Connection Mode Picker
            item(key = "mode_picker") {
                NexoraCard {
                    Text("Connection architecture", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Choose how NEXORA connects to Google Gemini. Never hardcode API keys into source code or Git.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraFilterChip(
                            label = "Direct API Key (BYOK)",
                            selected = selectedMode == "direct",
                            onClick = {
                                selectedMode = "direct"
                                statusMessage = null
                                scope.launch { container.preferences.setGeminiSettings("direct", GeminiApiClient.normalizeModel(modelInput)) }
                            },
                        )
                        NexoraFilterChip(
                            label = "Server Gateway",
                            selected = selectedMode == "gateway",
                            onClick = {
                                selectedMode = "gateway"
                                statusMessage = null
                                scope.launch { container.preferences.setGeminiSettings("gateway", GeminiApiClient.normalizeModel(modelInput)) }
                            },
                        )
                    }
                }
            }

            if (selectedMode == "direct") {
                item(key = "direct_key_card") {
                    NexoraCard {
                        Text(
                            if (hasSavedKey) "Replace Google Gemini API Key" else "Enter Google Gemini API Key",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Encrypted on this device with Android Keystore (AES-256-GCM) inside private no-backup storage. Sent exclusively in the x-goog-api-key HTTPS header — never in URLs, logs, or exports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it; statusMessage = null },
                            label = { Text(if (hasSavedKey) "New API key (leave blank to keep current)" else "Google Gemini API key") },
                            placeholder = { Text("Paste key from Google AI Studio…", color = colors.textTertiary) },
                            singleLine = true,
                            visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Icon(
                                    imageVector = if (showKeyText) NexoraIcons.EyeOff else NexoraIcons.Eye,
                                    contentDescription = if (showKeyText) "Hide API key" else "Show API key",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { showKeyText = !showKeyText },
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceInset,
                                unfocusedContainerColor = colors.surfaceInset,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                            ),
                        )

                        Spacer(Modifier.height(14.dp))
                        Text("Gemini Model", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GeminiApiClient.SUGGESTED_MODELS.forEach { mdl ->
                                NexoraFilterChip(
                                    label = mdl,
                                    selected = modelInput.trim() == mdl,
                                    onClick = {
                                        modelInput = mdl
                                        scope.launch { container.preferences.setGeminiSettings("direct", mdl) }
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it.take(64) },
                            label = { Text("Model ID") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceInset,
                                unfocusedContainerColor = colors.surfaceInset,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                            ),
                        )

                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton(
                                text = if (hasSavedKey && keyInput.isBlank()) "Save Model" else "Save Key",
                                icon = NexoraIcons.Lock,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val normalizedModel = GeminiApiClient.normalizeModel(modelInput)
                                    modelInput = normalizedModel
                                    if (keyInput.isNotBlank()) {
                                        val err = CredentialFormat.validateGeminiKey(keyInput)
                                        if (err != null) {
                                            statusTone = StatusTone.ERROR
                                            statusMessage = err
                                            return@NexoraPrimaryButton
                                        }
                                        val saved = container.secureCredentials.saveGeminiApiKey(keyInput)
                                        if (saved.isSuccess) {
                                            savedMaskedPreview = container.secureCredentials.getMaskedGeminiKeyPreview()
                                            keyInput = ""
                                            showKeyText = false
                                            scope.launch { container.preferences.setGeminiSettings("direct", normalizedModel) }
                                            statusTone = StatusTone.SUCCESS
                                            statusMessage = "Key encrypted & saved securely ($savedMaskedPreview). Tap Test Connection to verify."
                                        } else {
                                            statusTone = StatusTone.ERROR
                                            statusMessage = saved.exceptionOrNull()?.message ?: "Failed to store key securely."
                                        }
                                    } else {
                                        scope.launch { container.preferences.setGeminiSettings("direct", normalizedModel) }
                                        statusTone = StatusTone.INFO
                                        statusMessage = "Model updated to $normalizedModel."
                                    }
                                },
                            )
                            NexoraSecondaryButton(
                                text = if (testing) "Testing…" else "Test Connection",
                                enabled = !testing && (keyInput.isNotBlank() || hasSavedKey),
                                onClick = {
                                    testing = true
                                    statusMessage = null
                                    val model = GeminiApiClient.normalizeModel(modelInput)
                                    val overrideKey = keyInput.takeIf { it.isNotBlank() }
                                    scope.launch {
                                        val res = container.lessonAi.testDirectGemini(overrideKey, model)
                                        statusTone = if (res.ok) StatusTone.SUCCESS else StatusTone.ERROR
                                        statusMessage = res.message
                                        testing = false
                                    }
                                },
                            )
                        }

                        if (hasSavedKey) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Saved: $savedMaskedPreview",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.textTertiary,
                                )
                                Text(
                                    text = "Remove key",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.error,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showRemoveConfirm = true }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "gateway_card") {
                    NexoraCard {
                        Text("NEXORA Server Gateway (Recommended for Shared/Prod)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Keep GEMINI_API_KEY / AI_API_KEY strictly on your self-hosted backend server (zero keys stored on Android). Remote servers require https://.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = backendUrl,
                            onValueChange = { backendUrl = it; statusMessage = null },
                            placeholder = { Text("https://api.example.com or http://10.0.2.2:8787", color = colors.textTertiary) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceInset,
                                unfocusedContainerColor = colors.surfaceInset,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                            ),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton(
                                text = "Save URL",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        container.preferences.setAiConfig(backendUrl)
                                        container.preferences.setGeminiSettings("gateway", GeminiApiClient.normalizeModel(modelInput))
                                        statusTone = StatusTone.INFO
                                        statusMessage = if (backendUrl.isBlank()) "Gateway URL cleared." else "Gateway URL saved."
                                    }
                                },
                            )
                            NexoraSecondaryButton(
                                text = if (testing) "Testing…" else "Test Connection",
                                enabled = !testing && backendUrl.isNotBlank(),
                                onClick = {
                                    testing = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = container.lessonAi.testServerGateway(backendUrl)
                                        statusTone = if (res.ok) StatusTone.SUCCESS else StatusTone.ERROR
                                        statusMessage = res.message
                                        testing = false
                                    }
                                },
                            )
                        }
                        if (hasGatewayUrl) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Remove gateway URL",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.error,
                                modifier = Modifier
                                    .clickable {
                                        backendUrl = ""
                                        scope.launch {
                                            container.preferences.setAiConfig("")
                                            statusTone = StatusTone.INFO
                                            statusMessage = "Gateway URL removed."
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (testing || statusMessage != null) {
                item(key = "test_feedback") {
                    val accent = when (statusTone) {
                        StatusTone.SUCCESS -> colors.success
                        StatusTone.ERROR -> colors.error
                        StatusTone.INFO -> colors.cyan
                        StatusTone.NEUTRAL -> colors.border
                    }
                    NexoraCard(accentBorder = accent.copy(alpha = 0.5f), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (testing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
                                Text("Checking connection to Google Gemini…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            } else {
                                Icon(
                                    when (statusTone) {
                                        StatusTone.SUCCESS -> NexoraIcons.CheckCircle
                                        StatusTone.ERROR -> NexoraIcons.Warning
                                        else -> NexoraIcons.Info
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(statusMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }

            item(key = "security_notes") {
                NexoraCard {
                    Text("Security & Privacy Guarantees", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "No API keys are hardcoded in source code, APKs, assets, or Git.",
                        "Direct keys are encrypted with AES-256-GCM via Android Keystore inside no-backup storage.",
                        "Requests use the x-goog-api-key HTTP header — never query-string URLs or logs.",
                        "Generated lesson content is cached locally in SQLite to prevent duplicate API calls.",
                    ).forEach { note ->
                        Row(modifier = Modifier.padding(vertical = 3.dp)) {
                            Icon(NexoraIcons.Shield, null, tint = colors.success, modifier = Modifier.size(15.dp).padding(top = 2.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    NexoraDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "What Gemini powers in NEXORA: difficulty-adapted Learn explanations, progressive Practice exercises, multi-format Questions, contextual Doubt Solving (including textbook photos), short-answer evaluation, and personalized mistake explanations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = colors.surface,
            title = { Text("Remove Gemini API key?", color = colors.textPrimary) },
            text = {
                Text(
                    "Your encrypted key will be securely wiped from this device. NEXORA will continue working with built-in offline curriculum content.",
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    container.secureCredentials.clearGeminiApiKey()
                    savedMaskedPreview = null
                    keyInput = ""
                    showRemoveConfirm = false
                    statusTone = StatusTone.INFO
                    statusMessage = "API key removed. Built-in curriculum mode is active."
                }) { Text("Remove", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}
