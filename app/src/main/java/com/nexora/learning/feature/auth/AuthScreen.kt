package com.nexora.learning.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraCosmicBackdrop
import com.nexora.learning.core.designsystem.NexoraFilterChip
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraLogo3D
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraTheme
import kotlinx.coroutines.launch

/**
 * Screen 2 — Login & Registration matching nex.png obsidian + luminous orange aesthetic.
 * Backed by salted PBKDF2-HMAC-SHA256 hashes stored in Room user_accounts.
 */
@Composable
fun AuthScreen(
    initialTab: String = "signin",
    container: AppContainer,
    reducedMotion: Boolean = false,
    onAuthenticated: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()

    var isRegister by remember { mutableStateOf(initialTab == "register") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf("Beginner") }
    var goal by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    NexoraCosmicBackdrop(modifier = Modifier.fillMaxSize(), reducedMotion = reducedMotion) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated.copy(alpha = 0.85f))
                        .border(1.dp, colors.border, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Back, "Back", tint = Color.White, modifier = Modifier.size(19.dp))
                }

                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NexoraLogo3D(size = 44.dp, reducedMotion = reducedMotion)
                    Column {
                        Text(
                            if (isRegister) "Create Account" else "Welcome Back",
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                        )
                        Text(
                            "Stored securely on this device with PBKDF2",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                        .padding(4.dp),
                ) {
                    listOf(false to "Sign In", true to "Register").forEach { (reg, label) ->
                        val active = isRegister == reg
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) colors.accent else Color.Transparent)
                                .clickable { isRegister = reg; errorMessage = null }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) colors.onAccent else colors.textSecondary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                NexoraCard(elevated = true, padding = 20.dp) {
                    if (isRegister) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(40); errorMessage = null },
                            label = { Text("Full name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = authFieldColors(),
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.take(100); errorMessage = null },
                        label = { Text("Email address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = authFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(128); errorMessage = null },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Icon(
                                if (showPassword) NexoraIcons.EyeOff else NexoraIcons.Eye,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp).clickable { showPassword = !showPassword },
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = authFieldColors(),
                    )

                    if (isRegister) {
                        Spacer(Modifier.height(14.dp))
                        Text("Learning level", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Beginner", "Intermediate", "Advanced").forEach { item ->
                                NexoraFilterChip(label = item, selected = level == item, onClick = { level = item })
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = goal,
                            onValueChange = { goal = it.take(140) },
                            label = { Text("Primary goal (optional)") },
                            placeholder = { Text("e.g., Master Python & AI", color = colors.textTertiary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = authFieldColors(),
                        )
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.error)
                    }

                    Spacer(Modifier.height(18.dp))
                    NexoraPrimaryButton(
                        text = if (busy) "Please wait…" else if (isRegister) "Create Account" else "Sign In",
                        icon = if (busy) null else NexoraIcons.ArrowRight,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true
                            errorMessage = null
                            scope.launch {
                                val res = if (isRegister) {
                                    container.auth.register(name, email, password, level, goal)
                                } else {
                                    container.auth.signIn(email, password)
                                }
                                busy = false
                                res.fold(
                                    onSuccess = { onAuthenticated() },
                                    onFailure = { errorMessage = it.message ?: "Authentication failed." },
                                )
                            }
                        },
                    )
                    if (busy) {
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NexoraTheme.colors.surfaceInset,
    unfocusedContainerColor = NexoraTheme.colors.surfaceInset,
    focusedBorderColor = NexoraTheme.colors.accent,
    unfocusedBorderColor = NexoraTheme.colors.border,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = NexoraTheme.colors.accentSecondary,
    unfocusedLabelColor = NexoraTheme.colors.textTertiary,
)
