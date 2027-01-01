package com.nexora.learning.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCosmicBackdrop
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraLogo3D
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTheme
import kotlinx.coroutines.launch

/**
 * Screen 1 — Matches nex.png Onboarding composition:
 * Cosmic obsidian canvas, glowing orange horizon arc, ribbon 'N' logo mark,
 * wide NEXORA wordmark, "Learn Smarter. Grow Faster.", glowing orange pill CTA, and Sign In link.
 */
@Composable
fun OnboardingScreen(
    container: AppContainer,
    reducedMotion: Boolean = false,
    onFinished: () -> Unit,
    onOpenSignIn: () -> Unit = {},
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("Beginner") }
    var goalMinutes by remember { mutableIntStateOf(20) }

    NexoraCosmicBackdrop(modifier = Modifier.fillMaxSize(), reducedMotion = reducedMotion) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboard_step",
        ) { currentStep ->
            if (currentStep == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 28.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxSize()
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Spacer(Modifier.height(24.dp))

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            NexoraLogo3D(size = 110.dp, animated = true, reducedMotion = reducedMotion)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "NEXORA",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 36.sp,
                                    letterSpacing = 6.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    brush = Brush.horizontalGradient(listOf(Color.White, Color(0xFFFFD8A8))),
                                ),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Learn Smarter.\nGrow Faster.",
                                style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 32.sp),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                text = "Your AI-powered learning companion.\nEvery course generated live for you.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            NexoraPrimaryButton(
                                text = "Get Started",
                                icon = NexoraIcons.ArrowRight,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { step = 1 },
                            )
                            Text(
                                text = "Sign In",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onOpenSignIn)
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NexoraLogo3D(size = 40.dp, reducedMotion = reducedMotion)
                            Text("Personalize NEXORA", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Tell us how you learn best. Connect your Gemini API key anytime from Profile → AI Configuration.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(26.dp))

                        Text("What should we call you?", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(36) },
                            placeholder = { Text("Your name", color = colors.textTertiary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceElevated,
                                unfocusedContainerColor = colors.surface,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                            ),
                        )

                        Spacer(Modifier.height(22.dp))
                        Text("Starting level", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Beginner", "Intermediate", "Advanced").forEach { item ->
                                NexoraFilterChip(label = item, selected = level == item, onClick = { level = item })
                            }
                        }

                        Spacer(Modifier.height(22.dp))
                        Text("Daily target", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(10, 20, 30, 45).forEach { mins ->
                                NexoraFilterChip(label = "${mins}m", selected = goalMinutes == mins, onClick = { goalMinutes = mins })
                            }
                        }

                        Spacer(Modifier.height(34.dp))
                        NexoraPrimaryButton(
                            text = "Enter NEXORA",
                            icon = NexoraIcons.ArrowRight,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    container.progress.saveProfile(
                                        name = name.ifBlank { "Learner" },
                                        bio = "",
                                        level = level,
                                        avatarHex = "#FF7900",
                                        interests = emptyList(),
                                    )
                                    container.preferences.setDailyGoals(goalMinutes, if (goalMinutes >= 30) 3 else 2)
                                    container.preferences.setPreferredDifficulty(level)
                                    container.preferences.setOnboardingCompleted(true)
                                    onFinished()
                                }
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Have an account? Sign in or register",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenSignIn)
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
