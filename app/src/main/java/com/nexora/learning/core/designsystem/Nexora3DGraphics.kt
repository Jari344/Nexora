package com.nexora.learning.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * Harmonized obsidian + amber/ember Bento palette matching nex.png.
 */
object NexoraBentoPalette {
    val Violet = Color(0xFF1D1814)
    val VioletDark = Color(0xFF171310)
    val Teal = Color(0xFF1A1512)
    val TealDark = Color(0xFF14110F)
    val Emerald = Color(0xFF151916)
    val Amber = Color(0xFF28190B)
    val Crimson = Color(0xFF241414)
    val Indigo = Color(0xFF17191D)
    val Slate = Color(0xFF17191D)
}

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
        shadowElevation = 4.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Signature stylized glowing orange ribbon 'N' logo mark matching nex.png.
 */
@Composable
fun NexoraLogo3D(
    size: Dp = 48.dp,
    animated: Boolean = false,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val glow = if (animated && !reducedMotion) {
        val tr = rememberInfiniteTransition(label = "logo_glow")
        val p by tr.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "logo_phase",
        )
        p
    } else 0.3f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        // Subtle warm orange aura behind emblem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF7900).copy(alpha = glow), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.62f,
            ),
            radius = w * 0.62f,
            center = Offset(cx, cy),
        )

        val ribbon = Path().apply {
            moveTo(w * 0.19f, h * 0.78f)
            cubicTo(w * 0.22f, h * 0.48f, w * 0.30f, h * 0.22f, w * 0.42f, h * 0.20f)
            cubicTo(w * 0.48f, h * 0.19f, w * 0.52f, h * 0.30f, w * 0.57f, h * 0.46f)
            cubicTo(w * 0.61f, h * 0.59f, w * 0.65f, h * 0.58f, w * 0.70f, h * 0.38f)
            lineTo(w * 0.75f, h * 0.21f)
            lineTo(w * 0.84f, h * 0.21f)
            cubicTo(w * 0.80f, h * 0.50f, w * 0.72f, h * 0.78f, w * 0.60f, h * 0.80f)
            cubicTo(w * 0.52f, h * 0.81f, w * 0.48f, h * 0.68f, w * 0.43f, h * 0.52f)
            cubicTo(w * 0.39f, h * 0.39f, w * 0.35f, h * 0.41f, w * 0.30f, h * 0.60f)
            lineTo(w * 0.26f, h * 0.78f)
            close()
        }
        drawPath(
            ribbon,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFB142), Color(0xFFFF7900), Color(0xFFE05500)),
                start = Offset(w * 0.2f, h * 0.15f),
                end = Offset(w * 0.85f, h * 0.85f),
            ),
        )
        // Specular edge stroke
        drawPath(
            ribbon,
            color = Color(0xFFFFE0B2).copy(alpha = 0.28f),
            style = Stroke(width = w * 0.025f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Wide futuristic NEXORA wordmark matching nex.png.
 */
@Composable
fun NexoraBrandWordmark(
    logoSize: Dp = 32.dp,
    animated: Boolean = false,
    reducedMotion: Boolean = false,
    showLogo: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showLogo) {
            NexoraLogo3D(size = logoSize, animated = animated, reducedMotion = reducedMotion)
        }
        Text(
            text = "NEXORA",
            style = MaterialTheme.typography.titleLarge.copy(
                letterSpacing = 3.2.sp,
                fontWeight = FontWeight.ExtraBold,
                brush = Brush.horizontalGradient(listOf(Color(0xFFFF7900), Color(0xFFFFA53B))),
            ),
        )
    }
}

/**
 * Cosmic obsidian backdrop with glowing orange planetary horizon arc & subtle particles
 * matching Screen 1 (Splash & Onboarding) of nex.png.
 */
@Composable
fun NexoraCosmicBackdrop(
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val drift = if (!reducedMotion) {
        val tr = rememberInfiniteTransition(label = "cosmic_drift")
        val p by tr.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "drift",
        )
        p
    } else 0.5f

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Pure obsidian background
            drawRect(Color(0xFF08090B))

            // Warm subtle upper ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF7900).copy(alpha = 0.14f + 0.04f * drift), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.25f),
                    radius = w * 0.85f,
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.5f, h * 0.25f),
            )

            // Bottom-left orange rim bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF6600).copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(w * 0.12f, h * 0.78f),
                    radius = w * 0.65f,
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.12f, h * 0.78f),
            )

            // Dramatic glowing orange planetary horizon arc across lower-middle
            val arcPath = Path().apply {
                moveTo(-w * 0.1f, h * 0.68f)
                quadraticTo(w * 0.42f, h * 0.52f, w * 1.15f, h * 0.66f)
            }
            drawPath(
                path = arcPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFFFF7900).copy(alpha = 0.9f), Color(0xFFFFB866), Color(0xFFFF6200).copy(alpha = 0.15f)),
                ),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                path = arcPath,
                color = Color(0xFFFF7900).copy(alpha = 0.22f),
                style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round),
            )

            // Subtle floating warm star particles (deterministic positions)
            val stars = listOf(
                Triple(0.14f, 0.18f, 1.8f), Triple(0.82f, 0.14f, 2.2f), Triple(0.28f, 0.34f, 1.4f),
                Triple(0.76f, 0.32f, 1.6f), Triple(0.62f, 0.12f, 1.2f), Triple(0.18f, 0.50f, 1.5f),
                Triple(0.88f, 0.48f, 2.0f), Triple(0.45f, 0.08f, 1.3f), Triple(0.72f, 0.60f, 1.5f),
                Triple(0.22f, 0.62f, 1.8f),
            )
            stars.forEachIndexed { idx, (fx, fy, rad) ->
                val yOffset = if (idx % 2 == 0) drift * 6f else -drift * 6f
                drawCircle(
                    color = if (idx % 3 == 0) Color(0xFFFF9D32).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.28f),
                    radius = rad.dp.toPx(),
                    center = Offset(w * fx, h * fy + yOffset),
                )
            }
        }
        content()
    }
}

/**
 * Glowing 3D isometric AI microchip hero artwork matching Screen 2 of nex.png.
 */
@Composable
fun NexoraAiChipArtwork(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = minOf(w, h) * 0.36f

        // Warm radial underglow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF7900).copy(alpha = 0.42f), Color.Transparent),
                center = Offset(cx, cy + r * 0.1f),
                radius = r * 1.65f,
            ),
            radius = r * 1.65f,
            center = Offset(cx, cy + r * 0.1f),
        )

        // Circuit traces radiating out
        val traceCol = Color(0xFFFF881C).copy(alpha = 0.72f)
        for (i in -2..2) {
            val offset = i * r * 0.24f
            // Bottom-left pins
            drawLine(traceCol, Offset(cx - r * 0.85f + offset * 0.5f, cy + r * 0.32f + offset * 0.25f), Offset(cx - r * 1.28f + offset * 0.5f, cy + r * 0.54f + offset * 0.25f), 2.dp.toPx(), StrokeCap.Round)
            // Bottom-right pins
            drawLine(traceCol, Offset(cx + r * 0.85f - offset * 0.5f, cy + r * 0.32f + offset * 0.25f), Offset(cx + r * 1.28f - offset * 0.5f, cy + r * 0.54f + offset * 0.25f), 2.dp.toPx(), StrokeCap.Round)
        }

        // Isometric chip body
        val top = Offset(cx, cy - r * 0.55f)
        val right = Offset(cx + r * 0.95f, cy)
        val bottom = Offset(cx, cy + r * 0.55f)
        val left = Offset(cx - r * 0.95f, cy)
        val depth = r * 0.26f

        val leftSide = Path().apply {
            moveTo(left.x, left.y); lineTo(bottom.x, bottom.y); lineTo(bottom.x, bottom.y + depth); lineTo(left.x, left.y + depth); close()
        }
        val rightSide = Path().apply {
            moveTo(bottom.x, bottom.y); lineTo(right.x, right.y); lineTo(right.x, right.y + depth); lineTo(bottom.x, bottom.y + depth); close()
        }
        val topFace = Path().apply {
            moveTo(top.x, top.y); lineTo(right.x, right.y); lineTo(bottom.x, bottom.y); lineTo(left.x, left.y); close()
        }
        drawPath(leftSide, Color(0xFF151210))
        drawPath(rightSide, Color(0xFF1E1712))
        drawPath(topFace, Brush.linearGradient(listOf(Color(0xFF28201B), Color(0xFF14110F))))
        drawPath(topFace, Color(0xFFFF7900).copy(alpha = 0.85f), style = Stroke(width = 1.6.dp.toPx()))

        // Glowing N etched on top face
        val nPath = Path().apply {
            moveTo(cx - r * 0.26f, cy + r * 0.16f)
            lineTo(cx - r * 0.18f, cy - r * 0.20f)
            lineTo(cx + r * 0.18f, cy + r * 0.16f)
            lineTo(cx + r * 0.26f, cy - r * 0.20f)
        }
        drawPath(nPath, Color(0xFFFF9D32), style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Animated circular orange progress ring matching Screen 2 ("72%") of nex.png.
 */
@Composable
fun NexoraCircularProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    strokeWidth: Dp = 6.dp,
    label: String? = null,
) {
    val colors = NexoraTheme.colors
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 180f),
        label = "ring_sweep",
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            drawArc(
                color = colors.border,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (animated > 0.01f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(colors.accent, colors.accentSecondary, colors.accent)),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(this.size.width - stroke, this.size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = label ?: "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Dramatic 3D orbital hero illustration for Course Details matching Screen 3 of nex.png.
 */
@Composable
fun NexoraOrbitalCourseHero(
    categoryId: String,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    reducedMotion: Boolean = false,
) {
    val spin = if (!reducedMotion) {
        val tr = rememberInfiniteTransition(label = "course_orbit")
        val a by tr.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart),
            label = "orbit_angle",
        )
        a
    } else 40f

    val coreAccent = when (categoryId.uppercase()) {
        "AI" -> Color(0xFFFF7900)
        "TECHNOLOGY" -> Color(0xFF4FB0E8)
        "SCIENCE" -> Color(0xFF2FD17C)
        "MATHEMATICS" -> Color(0xFFFFB648)
        else -> Color(0xFFFF9D32)
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.34f

            // Ambient orange glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF7900).copy(alpha = 0.28f), coreAccent.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = w * 0.50f,
                ),
                radius = w * 0.50f,
                center = Offset(cx, cy),
            )

            // Inclined luminous orange orbital ring
            val rx = w * 0.44f
            val ry = h * 0.19f
            drawOval(
                color = Color(0xFFFF7900).copy(alpha = 0.72f),
                topLeft = Offset(cx - rx, cy - ry + h * 0.08f),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 2.2.dp.toPx()),
            )
            // Orbiting bright spark
            val rad = spin * (PI / 180.0)
            val bx = cx + (rx * cos(rad)).toFloat()
            val by = cy + h * 0.08f + (ry * sin(rad)).toFloat()
            drawCircle(Color(0xFFFFD08A), radius = 4.dp.toPx(), center = Offset(bx, by))
            drawCircle(Color(0xFFFF7900).copy(alpha = 0.4f), radius = 9.dp.toPx(), center = Offset(bx, by))

            // Elevated obsidian 3D badge disc behind subject icon
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF23262E), Color(0xFF121316))),
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                cornerRadius = CornerRadius(r * 0.48f, r * 0.48f),
            )
            drawRoundRect(
                color = coreAccent.copy(alpha = 0.55f),
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                cornerRadius = CornerRadius(r * 0.48f, r * 0.48f),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
        Icon(
            imageVector = NexoraIcons.forCategory(categoryId),
            contentDescription = null,
            tint = coreAccent,
            modifier = Modifier.size(size * 0.30f),
        )
    }
}

/**
 * Animated 3D geodesic AI Orb styled in warm obsidian & luminous orange for Doubt Solving / Tutor.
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
                animation = tween(if (state == AiOrbState.THINKING) 2400 else 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orb_angle",
        )
        a
    } else 24f

    val coreColor = when (state) {
        AiOrbState.IDLE -> Color(0xFFFF7900)
        AiOrbState.LISTENING -> Color(0xFFFFA93A)
        AiOrbState.THINKING -> Color(0xFFFFC15C)
        AiOrbState.RESPONDING -> Color(0xFF2FD17C)
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseR = this.size.minDimension * 0.30f
        val scaleBoost = if (reducedMotion) 0f else (amplitude.coerceIn(0f, 1f) * baseR * 0.22f)
        val r = baseR + scaleBoost

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.34f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.9f,
            ),
            radius = r * 1.9f,
            center = Offset(cx, cy),
        )

        val ringR = baseR * 1.48f
        for (i in 0..2) {
            val angle = (spin + i * 58f) * (PI / 180.0)
            val tilt = 0.32f + 0.16f * i
            val rx = ringR * (0.94f + 0.06f * i)
            val ry = rx * tilt
            drawOval(
                color = if (i == 0) coreColor.copy(alpha = 0.72f) else Color(0xFFFF9D32).copy(alpha = 0.32f),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = if (i == 0) 2.2.dp.toPx() else 1.3.dp.toPx()),
            )
            val bx = cx + (rx * cos(angle)).toFloat()
            val by = cy + (ry * sin(angle)).toFloat()
            drawCircle(color = if (i == 0) Color.White else coreColor, radius = if (i == 0) 4.dp.toPx() else 2.8.dp.toPx(), center = Offset(bx, by))
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF0DC), coreColor, Color(0xFF1F1208)),
                center = Offset(cx - r * 0.32f, cy - r * 0.32f),
                radius = r * 1.35f,
            ),
            radius = r,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = r * 0.72f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
fun Subject3DObject(
    categoryId: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val (topCol, leftCol, rightCol) = when (categoryId.uppercase()) {
        "AI" -> Triple(Color(0xFFFFB057), Color(0xFFB34C00), Color(0xFFFF7900))
        "TECHNOLOGY" -> Triple(Color(0xFF7AD0FA), Color(0xFF1C5F88), Color(0xFF4FB0E8))
        "SCIENCE" -> Triple(Color(0xFF6AE8A6), Color(0xFF126B3F), Color(0xFF2FD17C))
        "MATHEMATICS" -> Triple(Color(0xFFFFD07B), Color(0xFF9C5E08), Color(0xFFFF9D32))
        else -> Triple(Color(0xFFFFA563), Color(0xFF7E3A12), Color(0xFFFF7900))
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
        drawLine(Color.White.copy(alpha = 0.4f), Offset(cx, cy + r * 0.1f), Offset(cx, cy + r), 1.2.dp.toPx())
    }
}
