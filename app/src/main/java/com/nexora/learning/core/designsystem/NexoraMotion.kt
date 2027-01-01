package com.nexora.learning.core.designsystem

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shown strictly while AI generation or streaming is in flight (zero idle loops).
 */
@Composable
fun TypingIndicatorDots(modifier: Modifier = Modifier) {
    val colors = NexoraTheme.colors
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0..2) {
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(520, delayMillis = i * 140, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot_$i",
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = alpha)),
            )
        }
    }
}

/**
 * Shown strictly while loading curriculum/data asynchronously.
 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    height: Dp = 18.dp,
) {
    val colors = NexoraTheme.colors
    val transition = rememberInfiniteTransition(label = "skel")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skel_alpha",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceElevated.copy(alpha = pulse)),
    )
}

@Composable
fun ExpandableLessonSection(
    number: Int,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    accent: Color = NexoraTheme.colors.accent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NexoraTheme.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chevron_rot",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, if (expanded) accent.copy(alpha = 0.35f) else colors.border, RoundedCornerShape(12.dp))
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$number",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = NexoraIcons.ChevronDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp).rotate(rotation),
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                content = content,
            )
        }
    }
}

@Composable
fun AnimatedCompletionBadge(
    completed: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    val scale by animateFloatAsState(
        targetValue = if (completed) 1f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "complete_pop",
    )
    Box(
        modifier = modifier
            .size(28.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (completed) colors.successMuted else colors.surfaceElevated)
            .border(1.dp, if (completed) colors.success else colors.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (completed) {
            Icon(NexoraIcons.Check, contentDescription = "Completed", tint = colors.success, modifier = Modifier.size(15.dp))
        }
    }
}

/**
 * Crisp geometric course header artwork drawn on Canvas (unique per domain, zero bitmap bloat).
 */
@Composable
fun CourseArtworkStrip(
    categoryId: String,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    val primary = when (categoryId.uppercase()) {
        "AI" -> colors.accent
        "TECHNOLOGY" -> colors.cyan
        "SCIENCE" -> colors.success
        else -> colors.warning
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.surfaceInset),
    ) {
        // Subtle architectural grid lines
        val step = 22.dp.toPx()
        var x = step
        while (x < size.width) {
            drawLine(colors.borderSubtle, Offset(x, 0f), Offset(x, size.height), 1f)
            x += step
        }
        val cy = size.height / 2f
        val nodes = 6
        val gap = size.width / (nodes + 1)
        for (i in 1..nodes) {
            val px = gap * i
            val py = cy + if (i % 2 == 0) -10f else 10f
            if (i < nodes) {
                val nx = gap * (i + 1)
                val ny = cy + if ((i + 1) % 2 == 0) -10f else 10f
                drawLine(primary.copy(alpha = 0.35f), Offset(px, py), Offset(nx, ny), 1.6f)
            }
            drawCircle(primary.copy(alpha = 0.16f), 11f, Offset(px, py))
            drawCircle(primary.copy(alpha = 0.8f), 4f, Offset(px, py), style = Stroke(1.8f))
        }
    }
}
