package com.nexora.learning.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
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
import kotlinx.serialization.json.Json

private enum class StatusTone { NEUTRAL, SUCCESS, ERROR, INFO }

/**
 * Screen 11 — AI Configuration with LIVE Gemini model discovery & probe verification.
 * Never displays fake success statuses or blindly hardcoded deprecated models.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val modelCfg by container.aiCourses.observeModelConfig().collectAsStateWithLifecycle(null)
    val isOnline by container.networkMonitor.observeOnline().collectAsStateWithLifecycle(container.networkMonitor.isOnline())

    var selectedMode by remember(prefs.geminiConnectionMode) {
        mutableStateOf(if (prefs.geminiConnectionMode == "gateway") "gateway" else "direct")
    }

    var savedMaskedPreview by remember { mutableStateOf(container.secureCredentials.getMaskedGeminiKeyPreview()) }
    var keyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    // Private Backend Proxy state
    var backendUrl by remember(prefs.aiBackendUrl) { mutableStateOf(prefs.aiBackendUrl) }
    var savedTokenPreview by remember { mutableStateOf(container.secureCredentials.getMaskedBackendAppTokenPreview()) }
    var tokenInput by remember { mutableStateOf("") }
    var showTokenText by remember { mutableStateOf(false) }

    var discovering by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusTone by remember { mutableStateOf(StatusTone.NEUTRAL) }
    var probeDetails by remember { mutableStateOf<List<String>>(emptyList()) }

    val json = remember { Json { ignoreUnknownKeys = true } }
    val verifiedModels = remember(modelCfg?.verifiedModelsJson) {
        runCatching { json.decodeFromString<List<String>>(modelCfg?.verifiedModelsJson.orEmpty()) }.getOrDefault(emptyList())
    }
    val hasSavedKey = !savedMaskedPreview.isNullOrBlank()
    val hasGatewayUrl = backendUrl.trim().isNotEmpty()
    val isVerified = modelCfg?.lastStatus == "VERIFIED" && !modelCfg?.fastModel.isNullOrBlank()

    Column(
        modifier = Modifier.fillMaxSize().background(colors.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NexoraTopBar(
            title = "AI Configuration",
            subtitle = "Gemini key, model discovery & proxy",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Honest Real-Time Status Card
            item(key = "status_card") {
                val statusCol = when {
                    isVerified -> colors.success
                    modelCfg?.lastStatus != null && modelCfg?.lastStatus != "UNCONFIGURED" -> colors.error
                    else -> colors.warning
                }
                NexoraCard(elevated = true, accentBorder = statusCol.copy(alpha = 0.45f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("VERIFICATION STATUS", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = when {
                                    isVerified -> "Verified & Ready"
                                    modelCfg?.lastStatus != null && modelCfg?.lastStatus != "UNCONFIGURED" -> "Error: ${modelCfg?.lastStatus?.replace('_', ' ')}"
                                    hasSavedKey || hasGatewayUrl -> "Saved — Not Verified Yet"
                                    else -> "Not Configured"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = when {
                                    isVerified -> "Fast: ${modelCfg!!.fastModel} · Strong: ${modelCfg!!.strongModel.ifBlank { modelCfg!!.fastModel }}"
                                    !modelCfg?.lastError.isNullOrBlank() -> modelCfg!!.lastError
                                    !isOnline -> "Offline — internet required to discover models."
                                    else -> "Tap Discover & Verify Models to probe your API key."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            when {
                                isVerified -> NexoraIcons.CheckCircle
                                statusCol == colors.error -> NexoraIcons.Warning
                                else -> NexoraIcons.Key
                            },
                            contentDescription = null,
                            tint = statusCol,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    if (verifiedModels.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        NexoraDivider()
                        Spacer(Modifier.height(8.dp))
                        Text("Verified working models (tap to set primary):", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            verifiedModels.forEach { mdl ->
                                NexoraFilterChip(
                                    label = mdl,
                                    selected = prefs.geminiModel == mdl,
                                    onClick = {
                                        scope.launch {
                                            container.preferences.setGeminiSettings(selectedMode, mdl)
                                            statusTone = StatusTone.INFO
                                            statusMessage = "Primary lesson model set to $mdl."
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Connection Mode Picker
            item(key = "mode_picker") {
                NexoraCard(elevated = true) {
                    Text("Connection mode", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexoraFilterChip("Direct Gemini Key", selectedMode == "direct", { selectedMode = "direct"; statusMessage = null })
                        NexoraFilterChip("Private Backend Proxy", selectedMode == "gateway", { selectedMode = "gateway"; statusMessage = null })
                    }
                }
            }

            if (selectedMode == "direct") {
                item(key = "direct_card") {
                    NexoraCard(elevated = true) {
                        Text(if (hasSavedKey) "Update Google Gemini API Key" else "Enter Google Gemini API Key", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Encrypted locally using Android Keystore (AES-256-GCM) inside private no-backup storage. Sent only in the x-goog-api-key HTTPS header — never in URLs or logs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it; statusMessage = null },
                            label = { Text(if (hasSavedKey) "New API key (blank keeps current)" else "Google Gemini API key") },
                            placeholder = { Text("Paste key from Google AI Studio…", color = colors.textTertiary) },
                            singleLine = true,
                            visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Icon(
                                    if (showKeyText) NexoraIcons.EyeOff else NexoraIcons.Eye,
                                    contentDescription = if (showKeyText) "Hide key" else "Show key",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(22.dp).clickable { showKeyText = !showKeyText },
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors(),
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexoraPrimaryButton(
                                text = if (discovering) "Discovering…" else "Save & Discover",
                                icon = NexoraIcons.Spark,
                                enabled = !discovering && (keyInput.isNotBlank() || hasSavedKey),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    statusMessage = null
                                    probeDetails = emptyList()
                                    val incoming = keyInput.trim()
                                    if (incoming.isNotEmpty()) {
                                        val err = CredentialFormat.validateGeminiKey(incoming)
                                        if (err != null) {
                                            statusTone = StatusTone.ERROR
                                            statusMessage = err
                                            return@NexoraPrimaryButton
                                        }
                                        val saved = if (hasSavedKey) container.secureCredentials.replaceGeminiApiKey(incoming)
                                        else container.secureCredentials.saveGeminiApiKey(incoming)
                                        if (saved.isFailure) {
                                            statusTone = StatusTone.ERROR
                                            statusMessage = saved.exceptionOrNull()?.message ?: "Unable to save key."
                                            return@NexoraPrimaryButton
                                        }
                                        savedMaskedPreview = container.secureCredentials.getMaskedGeminiKeyPreview()
                                        keyInput = ""
                                        showKeyText = false
                                    }
                                    discovering = true
                                    scope.launch {
                                        val res = container.aiCourses.discoverAndVerifyDirect()
                                        discovering = false
                                        statusTone = if (res.ok) StatusTone.SUCCESS else StatusTone.ERROR
                                        statusMessage = res.message
                                        probeDetails = res.probeFailures.map { "${it.modelId}: ${it.errorKind.label} — ${it.message}" }
                                    }
                                },
                            )
                        }
                        if (hasSavedKey) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Saved: $savedMaskedPreview", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = colors.textTertiary)
                                Text(
                                    "Remove key",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.error,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { showRemoveConfirm = true }.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "gateway_card") {
                    NexoraCard(elevated = true) {
                        Text("Private Backend API Proxy (Recommended)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Store AI_API_KEY strictly on your backend server (zero keys in the Android APK). Remote servers require https://.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = backendUrl,
                            onValueChange = { backendUrl = it; statusMessage = null },
                            label = { Text("Backend proxy URL") },
                            placeholder = { Text("https://api.yourdomain.com or http://10.0.2.2:8787", color = colors.textTertiary) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("App Auth Token (optional NEXORA_APP_TOKEN)") },
                            placeholder = { Text(savedTokenPreview ?: "Optional X-Nexora-Token", color = colors.textTertiary) },
                            singleLine = true,
                            visualTransformation = if (showTokenText) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Icon(
                                    if (showTokenText) NexoraIcons.EyeOff else NexoraIcons.Eye,
                                    null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp).clickable { showTokenText = !showTokenText },
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors(),
                        )
                        Spacer(Modifier.height(14.dp))
                        NexoraPrimaryButton(
                            text = if (discovering) "Testing Proxy…" else "Save & Verify Proxy",
                            enabled = !discovering && backendUrl.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                statusMessage = null
                                probeDetails = emptyList()
                                val cleanedToken = tokenInput.trim()
                                if (cleanedToken.isNotEmpty()) {
                                    container.secureCredentials.saveBackendAppToken(cleanedToken).onSuccess {
                                        savedTokenPreview = container.secureCredentials.getMaskedBackendAppTokenPreview()
                                        tokenInput = ""
                                    }.onFailure {
                                        statusTone = StatusTone.ERROR
                                        statusMessage = it.message
                                        return@NexoraPrimaryButton
                                    }
                                }
                                discovering = true
                                scope.launch {
                                    container.preferences.setAiConfig(backendUrl)
                                    val res = container.aiCourses.discoverAndVerifyGateway(backendUrl)
                                    discovering = false
                                    statusTone = if (res.ok) StatusTone.SUCCESS else StatusTone.ERROR
                                    statusMessage = res.message
                                }
                            },
                        )
                    }
                }
            }

            if (discovering || statusMessage != null) {
                item(key = "feedback") {
                    val col = when (statusTone) {
                        StatusTone.SUCCESS -> colors.success
                        StatusTone.ERROR -> colors.error
                        StatusTone.INFO -> colors.accentSecondary
                        StatusTone.NEUTRAL -> colors.border
                    }
                    NexoraCard(elevated = true, accentBorder = col.copy(alpha = 0.5f), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (discovering) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.accent)
                                Text("Listing Gemini models & running live generation probe…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            } else {
                                Icon(if (statusTone == StatusTone.SUCCESS) NexoraIcons.CheckCircle else NexoraIcons.Warning, null, tint = col, modifier = Modifier.size(20.dp))
                                Text(statusMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                        if (probeDetails.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            NexoraDivider()
                            Spacer(Modifier.height(6.dp))
                            probeDetails.forEach { d ->
                                Text("• $d", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                            }
                        }
                        if (statusTone == StatusTone.ERROR && !discovering) {
                            Spacer(Modifier.height(10.dp))
                            NexoraSecondaryButton("Retry Discovery", icon = NexoraIcons.Refresh, onClick = {
                                discovering = true
                                scope.launch {
                                    val res = if (selectedMode == "direct") container.aiCourses.discoverAndVerifyDirect()
                                    else container.aiCourses.discoverAndVerifyGateway(backendUrl)
                                    discovering = false
                                    statusTone = if (res.ok) StatusTone.SUCCESS else StatusTone.ERROR
                                    statusMessage = res.message
                                    probeDetails = res.probeFailures.map { "${it.modelId}: ${it.errorKind.label} — ${it.message}" }
                                }
                            })
                        }
                    }
                }
            }

            item(key = "hint_candidates") {
                NexoraCard(elevated = true) {
                    Text("Automatic Model Discovery", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "NEXORA never blindly trusts hardcoded model names. It calls GET /v1beta/models with your key, filters generateContent-capable models, tests candidates with a real generation request, and picks a fast model for lessons + a stronger model for complex doubts. Investigated hints (${GeminiApiClient.CANDIDATE_MODEL_HINTS.joinToString(", ")}) are only selected if actually available and verified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Remove Gemini API key?", color = colors.textPrimary) },
            text = { Text("Your encrypted key and saved model verification will be wiped from this device. Already-generated courses remain readable offline.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.secureCredentials.clearGeminiApiKey()
                        container.aiCourses.clearModelConfig()
                        savedMaskedPreview = null
                        keyInput = ""
                        showRemoveConfirm = false
                        statusTone = StatusTone.INFO
                        statusMessage = "API key removed."
                    }
                }) { Text("Remove", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel", color = colors.textSecondary) }
            },
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NexoraTheme.colors.surfaceInset,
    unfocusedContainerColor = NexoraTheme.colors.surfaceInset,
    focusedBorderColor = NexoraTheme.colors.accent,
    unfocusedBorderColor = NexoraTheme.colors.border,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
)
