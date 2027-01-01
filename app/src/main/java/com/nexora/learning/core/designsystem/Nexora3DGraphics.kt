package com.nexora.learning.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AiOrbState { IDLE, LISTENING, THINKING, RESPONDING }

/**
 * Controlled multicolour Bento palette tokens for solid jewel-toned cards
 * with high legibility and restrained saturation (no neon gradients or glass spam).
 */
object NexoraBentoPalette {
    val Violet = Color(0xFF5344C7)
    val VioletDark = Color(0xFF3A2F91)
    val Teal = Color(0xFF107885)
    val TealDark = Color(0xFF0B535D)
    val Emerald = Color(0xFF147251)
    val Amber = Color(0xFF9C6615)
    val Crimson = Color(0xFF963847)
    val Indigo = Color(0xFF283A6E)
    val Slate = Color(0xFF1D2230)
}

/**
 * Solid colourful Bento card with crisp depth and tactile shape hierarchy.
 */
@Composable
fun NexoraBentoCard(
    containerColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Original 3D faceted NEXORA logo emblem drawn natively on Canvas.
 * Respects reducedMotion accessibility preference.
 */
@Composable
fun NexoraLogo3D(
    size: Dp = 44.dp,
    animated: Boolean = false,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val phase = if (animated && !reducedMotion) {
        val tr = rememberInfiniteTransition(label = "logo_3d")
        val p by tr.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "logo_phase",
        )
        p
    } else 0.4f

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = this.size.minDimension * 0.44f
        val lift = r * (0.06f * phase)

        // Isometric hexagonal prism facets (top, left, right)
        val top = Offset(cx, cy - r - lift * 0.4f)
        val topR = Offset(cx + r * 0.88f, cy - r * 0.42f)
        val botR = Offset(cx + r * 0.88f, cy + r * 0.46f)
        val bot = Offset(cx, cy + r)
        val botL = Offset(cx - r * 0.88f, cy + r * 0.46f)
        val topL = Offset(cx - r * 0.88f, cy - r * 0.42f)

        val topFace = Path().apply { moveTo(top.x, top.y); lineTo(topR.x, topR.y); lineTo(cx, cy + r * 0.04f); lineTo(topL.x, topL.y); close() }
        val leftFace = Path().apply { moveTo(topL.x, topL.y); lineTo(cx, cy + r * 0.04f); lineTo(bot.x, bot.y); lineTo(botL.x, botL.y); close() }
        val rightFace = Path().apply { moveTo(topR.x, topR.y); lineTo(botR.x, botR.y); lineTo(bot.x, bot.y); lineTo(cx, cy + r * 0.04f); close() }

        drawPath(topFace, Brush.linearGradient(listOf(Color(0xFFA799FF), Color(0xFF7D6DF5))))
        drawPath(leftFace, Color(0xFF4235A8))
        drawPath(rightFace, Brush.linearGradient(listOf(Color(0xFF32C5D2), Color(0xFF157E8B))))

        // Sculpted precision N-node stroke spanning the prism
        val nPath = Path().apply {
            moveTo(cx - r * 0.36f, cy + r * 0.30f)
            lineTo(cx - r * 0.36f, cy - r * 0.32f)
            lineTo(cx + r * 0.36f, cy + r * 0.30f)
            lineTo(cx + r * 0.36f, cy - r * 0.32f)
        }
        drawPath(nPath, Color.White, style = Stroke(width = r * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color(0xFF32C5D2), radius = r * 0.11f, center = Offset(cx + r * 0.36f, cy - r * 0.32f))
    }
}

@Composable
fun NexoraBrandWordmark(
    logoSize: Dp = 34.dp,
    animated: Boolean = false,
    reducedMotion: Boolean = false,
) {
    val colors = NexoraTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NexoraLogo3D(size = logoSize, animated = animated, reducedMotion = reducedMotion)
        Column {
            Text(
                text = "NEXORA",
                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            Text(
                text = "AI Learning Ecosystem",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
        }
    }
}

/**
 * Central shaded 3D geodesic AI entity for AI Workspace & Voice AI.
 * Reacts smoothly to IDLE, LISTENING (mic RMS), THINKING (rotation), and RESPONDING (pulse).
 * Respects reducedMotion accessibility setting.
 */
@Composable
fun NexoraAiOrb3D(
    state: AiOrbState,
    amplitude: Float = 0f,
    reducedMotion: Boolean = false,
    size: Dp = 128.dp,
    modifier: Modifier = Modifier,
) {
    val spinActive = !reducedMotion && (state == AiOrbState.THINKING || state == AiOrbState.LISTENING || state == AiOrbState.RESPONDING)
    val spin = if (spinActive) {
        val tr = rememberInfiniteTransition(label = "orb_spin")
        val a by tr.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (state == AiOrbState.THINKING) 2600 else 5600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orb_angle",
        )
        a
    } else 24f

    val coreColor = when (state) {
        AiOrbState.IDLE -> Color(0xFF7D6DF5)
        AiOrbState.LISTENING -> Color(0xFF32C5D2)
        AiOrbState.THINKING -> Color(0xFFE0A33A)
        AiOrbState.RESPONDING -> Color(0xFF2DB87E)
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseR = this.size.minDimension * 0.30f
        val scaleBoost = if (reducedMotion) 0f else (amplitude.coerceIn(0f, 1f) * baseR * 0.24f)
        val r = baseR + scaleBoost

        // Soft volumetric depth halo (single restrained radial)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.9f,
            ),
            radius = r * 1.9f,
            center = Offset(cx, cy),
        )

        // Outer orbital rings (3D latitude/longitude ellipses)
        val ringR = baseR * 1.48f
        for (i in 0..2) {
            val angle = (spin + i * 58f) * (PI / 180.0)
            val tilt = 0.32f + 0.16f * i
            val rx = ringR * (0.94f + 0.06f * i)
            val ry = rx * tilt
            drawOval(
                color = if (i == 0) coreColor.copy(alpha = 0.65f) else Color(0xFF8E7FFF).copy(alpha = 0.32f),
                topLeft = Offset(cx - rx, cy - ry),
                size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f),
                style = Stroke(width = if (i == 0) 2.2.dp.toPx() else 1.3.dp.toPx()),
            )
            // Orbiting node bead
            val bx = cx + (rx * cos(angle)).toFloat()
            val by = cy + (ry * sin(angle)).toFloat()
            drawCircle(color = if (i == 0) Color.White else coreColor, radius = if (i == 0) 4.dp.toPx() else 2.8.dp.toPx(), center = Offset(bx, by))
        }

        // Shaded 3D core sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF3F5FA), coreColor, Color(0xFF1A1E30)),
                center = Offset(cx - r * 0.32f, cy - r * 0.32f),
                radius = r * 1.35f,
            ),
            radius = r,
            center = Offset(cx, cy),
        )
        // Precision specular ring
        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = r * 0.72f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/**
 * Subject-specific shaded 3D isometric object illustration (zero bitmap bloat).
 */
@Composable
fun Subject3DObject(
    categoryId: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val (topCol, leftCol, rightCol) = when (categoryId.uppercase()) {
        "AI" -> Triple(Color(0xFFA799FF), Color(0xFF4C3EB8), Color(0xFF32C5D2))
        "TECHNOLOGY" -> Triple(Color(0xFF56DAE6), Color(0xFF0E6873), Color(0xFF5344C7))
        "SCIENCE" -> Triple(Color(0xFF57D4A3), Color(0xFF116344), Color(0xFF107885))
        "MATHEMATICS" -> Triple(Color(0xFFF0BE66), Color(0xFF8C5B10), Color(0xFF5344C7))
        else -> Triple(Color(0xFFE88C96), Color(0xFF7E2B39), Color(0xFF9C6615))
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = this.size.minDimension * 0.42f

        val pTop = Path().apply {
            moveTo(cx, cy - r); lineTo(cx + r * 0.86f, cy - r * 0.45f)
            lineTo(cx, cy + r * 0.1f); lineTo(cx - r * 0.86f, cy - r * 0.45f); close()
        }
        val pLeft = Path().apply {
            moveTo(cx - r * 0.86f, cy - r * 0.45f); lineTo(cx, cy + r * 0.1f)
            lineTo(cx, cy + r); lineTo(cx - r * 0.86f, cy + r * 0.45f); close()
        }
        val pRight = Path().apply {
            moveTo(cx + r * 0.86f, cy - r * 0.45f); lineTo(cx + r * 0.86f, cy + r * 0.45f)
            lineTo(cx, cy + r); lineTo(cx, cy + r * 0.1f); close()
        }
        drawPath(pTop, topCol)
        drawPath(pLeft, leftCol)
        drawPath(pRight, rightCol)
        drawLine(Color.White.copy(alpha = 0.45f), Offset(cx, cy + r * 0.1f), Offset(cx, cy + r), 1.2.dp.toPx())
    }
}
