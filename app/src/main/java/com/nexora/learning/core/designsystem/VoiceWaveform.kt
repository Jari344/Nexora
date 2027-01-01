package com.nexora.learning.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Amplitude-reactive waveform driven strictly by real microphone RMS or TTS playback state.
 * Remains calm and flat when idle (no wasteful constant background animation).
 */
@Composable
fun VoiceWaveform(
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
    barColor: Color = NexoraTheme.colors.cyan,
    idleColor: Color = NexoraTheme.colors.border,
    barCount: Int = 24,
) {
    val smoothed by animateFloatAsState(
        targetValue = if (active) amplitude.coerceIn(0.12f, 1f) else 0.06f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "voice_amp",
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val gap = size.width / barCount
        val barW = (gap * 0.48f).coerceAtLeast(3f)
        val centerY = size.height / 2f
        val maxHalf = (size.height * 0.44f)

        for (i in 0 until barCount) {
            val edgeTaper = sin(Math.PI * (i + 0.5) / barCount).toFloat()
            val harmonic = if (active) {
                (0.45f + 0.55f * abs(sin(i * 0.85 + smoothed * 7.5))).toFloat()
            } else 1f
            val h = (maxHalf * smoothed * edgeTaper * harmonic * 2f).coerceAtLeast(4f)
            val x = i * gap + (gap - barW) / 2f
            drawRoundRect(
                color = if (active) barColor else idleColor,
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
