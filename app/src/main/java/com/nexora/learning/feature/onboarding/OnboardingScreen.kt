package com.nexora.learning.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    container: AppContainer,
    onFinished: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("Beginner") }
    var goalMinutes by remember { mutableIntStateOf(20) }
    var selectedInterests by remember { mutableStateOf(setOf("TECHNOLOGY", "AI")) }
    var themeMode by remember { mutableStateOf(ThemeMode.DARK) }

    val domains = listOf(
        "TECHNOLOGY" to "Technology & Code",
        "AI" to "AI & Machine Learning",
        "SCIENCE" to "Math & Physics",
        "OTHER" to "Law, Finance & Strategy",
    )
    val levels = listOf("Beginner", "Intermediate", "Advanced")
    val goalChoices = listOf(10, 20, 30, 45)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "N",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column {
                    Text(
                        text = "NEXORA",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Personal AI Learning Universe",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "Set up your study space",
                style = MaterialTheme.typography.displayLarge,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Everything saves locally on your device. No account or API key required to start learning.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
            )

            Spacer(Modifier.height(28.dp))
            Text("What should we call you?", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(36) },
                placeholder = { Text("Your name (optional)", color = colors.textTertiary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                ),
            )

            Spacer(Modifier.height(22.dp))
            Text("Focus areas", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                domains.forEach { (id, label) ->
                    val selected = id in selectedInterests
                    NexoraFilterChip(
                        label = label,
                        selected = selected,
                        onClick = {
                            selectedInterests = if (selected && selectedInterests.size > 1) {
                                selectedInterests - id
                            } else {
                                selectedInterests + id
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Current starting level", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                levels.forEach { item ->
                    NexoraFilterChip(
                        label = item,
                        selected = level == item,
                        onClick = { level = item },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Daily study target", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                goalChoices.forEach { mins ->
                    NexoraFilterChip(
                        label = "$mins min",
                        selected = goalMinutes == mins,
                        onClick = { goalMinutes = mins },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Appearance", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.SYSTEM to "System").forEach { (m, lbl) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (themeMode == m) colors.accentMuted else colors.surface)
                            .border(1.dp, if (themeMode == m) colors.accent else colors.border, RoundedCornerShape(8.dp))
                            .clickable {
                                themeMode = m
                                scope.launch { container.preferences.setThemeMode(m) }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(lbl, style = MaterialTheme.typography.labelLarge, color = if (themeMode == m) colors.accent else colors.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
            NexoraPrimaryButton(
                text = "Start learning",
                icon = NexoraIcons.ArrowRight,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        container.progress.saveProfile(
                            name = name.ifBlank { "Learner" },
                            bio = "",
                            level = level,
                            avatarHex = "#8B7CFF",
                            interests = selectedInterests.toList(),
                        )
                        container.preferences.setDailyGoals(goalMinutes, if (goalMinutes >= 30) 3 else 2)
                        container.preferences.setThemeMode(themeMode)
                        container.preferences.setTutorDefaults(level, false)
                        container.preferences.setOnboardingCompleted(true)
                        onFinished()
                    }
                },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
