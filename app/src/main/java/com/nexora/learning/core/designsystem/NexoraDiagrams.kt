package com.nexora.learning.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Renders structured technical and scientific visual diagrams natively via Canvas.
 * Keeps APK compact while ensuring sharp vector rendering on phones and tablets.
 */
@Composable
fun NexoraDiagramView(
    type: String,
    title: String,
    nodes: List<String>,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceInset)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            NexoraTag(
                text = type.uppercase(),
                color = colors.cyan,
                containerColor = colors.cyanMuted,
            )
        }
        Spacer(Modifier.height(12.dp))
        when (type.uppercase()) {
            "NETWORK" -> NeuralNetworkDiagram(nodes)
            "STACK" -> StackDiagram(nodes)
            "CYCLE" -> CycleDiagram(nodes)
            "CURVE" -> CurveDiagram(nodes.firstOrNull() ?: "sigmoid")
            "BARS" -> BarComparisonDiagram(nodes)
            else -> FlowDiagram(nodes)
        }
        if (caption.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun FlowDiagram(nodes: List<String>) {
    val colors = NexoraTheme.colors
    val items = if (nodes.isEmpty()) listOf("Input", "Process", "Output") else nodes.take(5)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { idx, label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (idx == items.lastIndex) colors.cyanMuted else colors.surface)
                    .border(
                        1.dp,
                        if (idx == 0) colors.accent else if (idx == items.lastIndex) colors.cyan else colors.border,
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (idx < items.lastIndex) {
                Canvas(modifier = Modifier.width(12.dp).height(14.dp)) {
                    val midY = size.height / 2f
                    drawLine(colors.textTertiary, Offset(0f, midY), Offset(size.width - 2f, midY), 2f)
                    drawLine(colors.textTertiary, Offset(size.width - 5f, midY - 3.5f), Offset(size.width - 1f, midY), 2f)
                    drawLine(colors.textTertiary, Offset(size.width - 5f, midY + 3.5f), Offset(size.width - 1f, midY), 2f)
                }
            }
        }
    }
}

@Composable
private fun StackDiagram(nodes: List<String>) {
    val colors = NexoraTheme.colors
    val items = if (nodes.isEmpty()) listOf("Interface", "Application", "Core", "Data") else nodes.take(5)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { idx, label ->
            val accent = when (idx % 3) {
                0 -> colors.accent
                1 -> colors.cyan
                else -> colors.textSecondary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "L${items.size - idx}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun NeuralNetworkDiagram(nodes: List<String>) {
    val colors = NexoraTheme.colors
    val layers = listOf(3, 4, 4, 2)
    val labels = if (nodes.size >= 3) nodes.take(4) else listOf("Input", "Hidden 1", "Hidden 2", "Output")
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
        ) {
            val layerCount = layers.size
            val xStep = size.width / (layerCount + 0.4f)
            val positions = layers.mapIndexed { li, count ->
                val x = xStep * (li + 0.7f)
                val gap = size.height / (count + 1)
                List(count) { ni -> Offset(x, gap * (ni + 1)) }
            }
            for (li in 0 until positions.lastIndex) {
                for (a in positions[li]) {
                    for (b in positions[li + 1]) {
                        drawLine(
                            color = colors.border,
                            start = a,
                            end = b,
                            strokeWidth = 1.6f,
                        )
                    }
                }
            }
            positions.forEachIndexed { li, pts ->
                val fill = when (li) {
                    0 -> colors.accent
                    positions.lastIndex -> colors.cyan
                    else -> colors.surfaceElevated
                }
                val stroke = when (li) {
                    0 -> colors.accent
                    positions.lastIndex -> colors.cyan
                    else -> colors.accent.copy(alpha = 0.7f)
                }
                pts.forEach { p ->
                    drawCircle(color = fill, radius = 8.dp.toPx(), center = p)
                    drawCircle(color = stroke, radius = 8.dp.toPx(), center = p, style = Stroke(width = 1.8.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            labels.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CycleDiagram(nodes: List<String>) {
    val colors = NexoraTheme.colors
    val items = if (nodes.isEmpty()) listOf("Observe", "Model", "Act", "Evaluate") else nodes.take(4)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = minOf(size.width, size.height) * 0.36f
            drawCircle(
                color = colors.border,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
            )
            val count = items.size
            for (i in 0 until count) {
                val angle = -PI / 2.0 + (2.0 * PI * i / count)
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                val nodeColor = if (i % 2 == 0) colors.accent else colors.cyan
                drawCircle(color = colors.surface, radius = 10.dp.toPx(), center = Offset(x, y))
                drawCircle(color = nodeColor, radius = 10.dp.toPx(), center = Offset(x, y), style = Stroke(2.2.dp.toPx()))
                drawCircle(color = nodeColor, radius = 3.5.dp.toPx(), center = Offset(x, y))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEachIndexed { idx, label ->
                NexoraTag(
                    text = "${idx + 1}. $label",
                    color = if (idx % 2 == 0) colors.accent else colors.cyan,
                    containerColor = colors.surface,
                )
            }
        }
    }
}

@Composable
private fun CurveDiagram(kind: String) {
    val colors = NexoraTheme.colors
    val mode = kind.lowercase()
    Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
        val pad = 16.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        // Grid lines
        for (i in 0..4) {
            val gy = pad + h * i / 4f
            drawLine(colors.borderSubtle, Offset(pad, gy), Offset(pad + w, gy), 1f)
            val gx = pad + w * i / 4f
            drawLine(colors.borderSubtle, Offset(gx, pad), Offset(gx, pad + h), 1f)
        }
        // Axes
        drawLine(colors.textTertiary, Offset(pad, pad + h), Offset(pad + w, pad + h), 1.6f)
        drawLine(colors.textTertiary, Offset(pad, pad), Offset(pad, pad + h), 1.6f)

        val path = Path()
        val steps = 80
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = pad + t * w
            val yNorm = when {
                "quad" in mode || "parab" in mode -> {
                    val u = (t - 0.5f) * 2f
                    1f - (u * u)
                }
                "exp" in mode -> exp((t - 1f) * 3.2f)
                "sin" in mode || "wave" in mode -> 0.5f + 0.4f * sin(t * 2.0 * PI).toFloat()
                "bell" in mode || "normal" in mode || "gauss" in mode -> {
                    val u = (t - 0.5f) * 4.5f
                    exp(-u * u / 2f)
                }
                "decay" in mode || "log" in mode -> 1f - exp(-t * 4f)
                "linear" in mode -> t
                "supply" in mode || "econ" in mode -> t
                else -> 1f / (1f + exp(-(t - 0.5f) * 10f)) // sigmoid
            }
            val y = pad + h * (1f - yNorm.coerceIn(0f, 1f))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = colors.accent,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
        if ("supply" in mode || "econ" in mode) {
            val demand = Path().apply {
                moveTo(pad, pad)
                lineTo(pad + w, pad + h)
            }
            drawPath(demand, colors.cyan, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(colors.textPrimary, radius = 5.dp.toPx(), center = Offset(pad + w / 2f, pad + h / 2f))
        }
    }
}

@Composable
private fun BarComparisonDiagram(nodes: List<String>) {
    val colors = NexoraTheme.colors
    val parsed = if (nodes.isEmpty()) {
        listOf("O(1)" to 0.14f, "O(log n)" to 0.28f, "O(n)" to 0.56f, "O(n²)" to 0.92f)
    } else {
        nodes.take(5).mapIndexed { idx, raw ->
            val parts = raw.split(":")
            val label = parts[0].trim()
            val value = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.coerceIn(0.08f, 1f)
                ?: (0.25f + idx * 0.18f).coerceAtMost(0.95f)
            label to value
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parsed.forEachIndexed { idx, (label, ratio) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.width(84.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Canvas(modifier = Modifier.weight(1f).height(12.dp)) {
                    drawRoundRect(
                        color = colors.borderSubtle,
                        size = size,
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                    drawRoundRect(
                        color = if (idx % 2 == 0) colors.accent else colors.cyan,
                        size = Size(size.width * ratio, size.height),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                }
            }
        }
    }
}
