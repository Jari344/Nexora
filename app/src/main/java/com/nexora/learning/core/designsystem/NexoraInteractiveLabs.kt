package com.nexora.learning.core.designsystem

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexora.learning.data.model.CodeTraceStep
import com.nexora.learning.data.model.DiagramSpec
import com.nexora.learning.data.model.SimulationSpec
import java.util.Locale
import kotlin.math.exp
import kotlin.math.pow

@Composable
fun InteractiveDiagramCard(
    diagram: DiagramSpec,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    var selectedNode by remember { mutableIntStateOf(if (diagram.nodeDetails.isNotEmpty()) 0 else -1) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .verticalGapSmall(),
    ) {
        NexoraDiagramView(
            type = diagram.type,
            title = diagram.title,
            nodes = diagram.nodes,
            caption = diagram.caption,
        )
        if (diagram.nodeDetails.isNotEmpty() && diagram.nodes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                diagram.nodes.take(diagram.nodeDetails.size).forEachIndexed { idx, node ->
                    val active = selectedNode == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) colors.accentMuted else colors.surface)
                            .border(1.dp, if (active) colors.accent else colors.border, RoundedCornerShape(7.dp))
                            .clickable { selectedNode = idx }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = node,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) colors.accent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (selectedNode in diagram.nodeDetails.indices) {
                Spacer(Modifier.height(6.dp))
                NexoraCard(padding = 12.dp, elevated = true) {
                    Text(diagram.nodes.getOrElse(selectedNode) { "" }, style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                    Spacer(Modifier.height(3.dp))
                    Text(diagram.nodeDetails[selectedNode], style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        }
    }
}

private fun Modifier.verticalGapSmall(): Modifier = this

@Composable
fun CodeExecutionTracer(
    steps: List<CodeTraceStep>,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    if (steps.isEmpty()) return
    var idx by remember { mutableIntStateOf(0) }
    val current = steps[idx.coerceIn(0, steps.lastIndex)]

    NexoraCard(modifier = modifier, elevated = true) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Interactive Execution Tracer", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            NexoraTag("Step ${idx + 1}/${steps.size}", color = colors.cyan, containerColor = colors.cyanMuted)
        }
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.codeBg)
                .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            steps.forEachIndexed { sIdx, st ->
                val active = sIdx == idx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) colors.accent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { idx = sIdx }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text("${st.line}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = if (active) colors.cyan else colors.textTertiary, modifier = Modifier.width(20.dp))
                    Text(st.code, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = if (active) Color.White else Color(0xFFA0A8BA))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceInset)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            Column {
                Text("Memory / State", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                Text(current.state, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(current.note, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NexoraSecondaryButton("Prev", enabled = idx > 0, modifier = Modifier.weight(1f), onClick = { idx -= 1 })
            NexoraPrimaryButton("Next step", enabled = idx < steps.lastIndex, modifier = Modifier.weight(1f), onClick = { idx += 1 })
        }
    }
}

@Composable
fun InteractiveSimulationCard(
    spec: SimulationSpec,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, accentBorder = colors.cyan.copy(alpha = 0.35f)) {
        NexoraTag("Interactive Lab", color = colors.cyan, containerColor = colors.cyanMuted)
        Spacer(Modifier.height(6.dp))
        Text(spec.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(2.dp))
        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(12.dp))

        when (spec.type.uppercase()) {
            "GRADIENT_DESCENT" -> GradientDescentSim()
            "QUADRATIC_DERIVATIVE" -> QuadraticTangentSim()
            "SOFTMAX_TEMP" -> SoftmaxTempSim()
            "COMPOUND_GROWTH" -> CompoundGrowthSim()
            "SUPPLY_DEMAND" -> SupplyDemandSim()
        }
    }
}

@Composable
private fun GradientDescentSim() {
    val colors = NexoraTheme.colors
    var lr by remember { mutableFloatStateOf(0.25f) }
    val trajectory = remember(lr) {
        val pts = mutableListOf<Float>()
        var w = 4.2f
        pts.add(w)
        repeat(8) {
            val grad = 2f * w // L(w) = w^2
            w = (w - lr * grad).coerceIn(-6f, 6f)
            pts.add(w)
        }
        pts
    }
    val status = when {
        lr < 0.08f -> "Too slow — tiny steps crawl toward w* = 0."
        lr <= 0.85f -> "Converging cleanly toward the global minimum (w* = 0)."
        lr < 1.0f -> "Oscillating across the valley walls."
        else -> "Diverging! Learning rate overshoots the parabola."
    }

    Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
        val pad = 16.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        fun mapX(v: Float) = pad + ((v + 5f) / 10f) * w
        fun mapY(v: Float) = pad + h * (1f - (v * v / 25f).coerceIn(0f, 1f))

        val curve = Path()
        for (i in 0..80) {
            val xVal = -5f + 10f * i / 80f
            val px = mapX(xVal); val py = mapY(xVal)
            if (i == 0) curve.moveTo(px, py) else curve.lineTo(px, py)
        }
        drawPath(curve, colors.border, style = Stroke(2.dp.toPx()))

        val stepPath = Path()
        trajectory.forEachIndexed { idx, v ->
            val p = Offset(mapX(v.coerceIn(-5f, 5f)), mapY(v.coerceIn(-5f, 5f)))
            if (idx == 0) stepPath.moveTo(p.x, p.y) else stepPath.lineTo(p.x, p.y)
            drawCircle(if (idx == trajectory.lastIndex) colors.success else colors.accent, 5.dp.toPx(), p)
        }
        drawPath(stepPath, colors.cyan, style = Stroke(1.8.dp.toPx()))
    }
    Text(
        "Learning rate η = ${String.format(Locale.US, "%.2f", lr)}  ·  final w = ${String.format(Locale.US, "%.2f", trajectory.last())}",
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
    )
    Slider(
        value = lr,
        onValueChange = { lr = it },
        valueRange = 0.02f..1.15f,
        colors = SliderDefaults.colors(thumbColor = colors.cyan, activeTrackColor = colors.cyan),
    )
    Text(status, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
}

@Composable
private fun QuadraticTangentSim() {
    val colors = NexoraTheme.colors
    var x by remember { mutableFloatStateOf(1.2f) }
    val fx = x * x - 6f * x + 11f
    val slope = 2f * x - 6f

    Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
        val pad = 16.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        fun mapX(v: Float) = pad + (v / 6f) * w
        fun mapY(v: Float) = pad + h * (1f - (v / 14f).coerceIn(0f, 1f))

        val curve = Path()
        for (i in 0..80) {
            val xv = 6f * i / 80f
            val yv = xv * xv - 6f * xv + 11f
            if (i == 0) curve.moveTo(mapX(xv), mapY(yv)) else curve.lineTo(mapX(xv), mapY(yv))
        }
        drawPath(curve, colors.accent, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))

        val x1 = (x - 1.1f).coerceIn(0f, 6f)
        val x2 = (x + 1.1f).coerceIn(0f, 6f)
        drawLine(
            colors.cyan,
            Offset(mapX(x1), mapY(fx + slope * (x1 - x))),
            Offset(mapX(x2), mapY(fx + slope * (x2 - x))),
            2.4.dp.toPx(),
        )
        drawCircle(colors.warning, 6.dp.toPx(), Offset(mapX(x), mapY(fx)))
    }
    Text(
        "x = ${String.format(Locale.US, "%.2f", x)}  ·  f(x) = ${String.format(Locale.US, "%.2f", fx)}  ·  f'(x) = ${String.format(Locale.US, "%.2f", slope)}",
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
    )
    Slider(
        value = x,
        onValueChange = { x = it },
        valueRange = 0.2f..5.8f,
        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
    )
    Text(
        when {
            kotlin.math.abs(slope) < 0.25f -> "Flat tangent! You are right at the global minimum x = 3."
            slope < 0f -> "Negative slope — moving right decreases f(x)."
            else -> "Positive slope — moving left decreases f(x)."
        },
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
}

@Composable
private fun SoftmaxTempSim() {
    val colors = NexoraTheme.colors
    var temp by remember { mutableFloatStateOf(0.8f) }
    val tokens = listOf("\"Paris\"" to 4.2f, "\"Lyon\"" to 2.7f, "\"Mars\"" to 1.4f, "\"banana\"" to 0.5f)
    val exps = tokens.map { exp((it.second / temp).toDouble()).toFloat() }
    val total = exps.sum().coerceAtLeast(0.0001f)
    val probs = tokens.mapIndexed { idx, (lbl, _) -> lbl to (exps[idx] / total) }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        probs.forEachIndexed { idx, (lbl, p) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = colors.textSecondary, modifier = Modifier.width(74.dp))
                Canvas(modifier = Modifier.weight(1f).height(11.dp)) {
                    drawRoundRect(colors.borderSubtle, size = size, cornerRadius = CornerRadius(5f, 5f))
                    drawRoundRect(if (idx == 0) colors.accent else colors.cyan, size = Size(size.width * p, size.height), cornerRadius = CornerRadius(5f, 5f))
                }
                Text("${(p * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary, modifier = Modifier.width(38.dp).padding(start = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("Temperature T = ${String.format(Locale.US, "%.2f", temp)}", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
    Slider(
        value = temp,
        onValueChange = { temp = it },
        valueRange = 0.15f..2.2f,
        colors = SliderDefaults.colors(thumbColor = colors.cyan, activeTrackColor = colors.cyan),
    )
    Text(
        if (temp < 0.45f) "Low temperature: sharp peak — ideal for code, math, and JSON."
        else if (temp > 1.35f) "High temperature: flat distribution — creative but higher risk of errors."
        else "Balanced sampling: fluent phrasing with restrained surprise.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
}

@Composable
private fun CompoundGrowthSim() {
    val colors = NexoraTheme.colors
    var rate by remember { mutableFloatStateOf(0.08f) }
    var years by remember { mutableFloatStateOf(20f) }
    val principal = 1000.0
    val compound = principal * (1.0 + rate).pow(years.toDouble())
    val simple = principal * (1.0 + rate * years)

    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        val pad = 12.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val maxVal = compound.coerceAtLeast(simple).coerceAtLeast(1500.0).toFloat()
        val cPath = Path(); val sPath = Path()
        val steps = 30
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val yr = t * years
            val cv = (principal * (1.0 + rate).pow(yr.toDouble())).toFloat()
            val sv = (principal * (1.0 + rate * yr)).toFloat()
            val x = pad + t * w
            val cy = pad + h * (1f - cv / maxVal)
            val sy = pad + h * (1f - sv / maxVal)
            if (i == 0) { cPath.moveTo(x, cy); sPath.moveTo(x, sy) }
            else { cPath.lineTo(x, cy); sPath.lineTo(x, sy) }
        }
        drawPath(sPath, colors.textTertiary, style = Stroke(1.8.dp.toPx()))
        drawPath(cPath, colors.accent, style = Stroke(2.6.dp.toPx()))
    }
    Text(
        "$1,000 at ${(rate * 100).toInt()}% for ${years.toInt()}y → Compound: $${compound.toInt()} vs Simple: $${simple.toInt()}",
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
    )
    Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.02f..0.15f)
    Slider(value = years, onValueChange = { years = it }, valueRange = 5f..35f)
}

@Composable
private fun SupplyDemandSim() {
    val colors = NexoraTheme.colors
    var demandShift by remember { mutableFloatStateOf(0f) }
    var supplyShift by remember { mutableFloatStateOf(0f) }
    // Equilibrium Q* where 10 + d - Q = 2 + Q - s => Q* = (8 + d + s)/2
    val eqQ = (8f + demandShift + supplyShift) / 2f
    val eqP = (10f + demandShift - eqQ).coerceIn(1f, 12f)

    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        val pad = 16.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        drawLine(colors.border, Offset(pad, pad + h), Offset(pad + w, pad + h), 1.5f)
        drawLine(colors.border, Offset(pad, pad), Offset(pad, pad + h), 1.5f)
        fun mx(q: Float) = pad + (q / 10f).coerceIn(0f, 1f) * w
        fun my(p: Float) = pad + h * (1f - (p / 12f).coerceIn(0f, 1f))
        drawLine(colors.cyan, Offset(mx(0f), my(10f + demandShift)), Offset(mx(10f), my(demandShift)), 2.4.dp.toPx())
        drawLine(colors.accent, Offset(mx(0f), my(2f - supplyShift)), Offset(mx(10f), my(12f - supplyShift)), 2.4.dp.toPx())
        drawCircle(colors.textPrimary, 6.dp.toPx(), Offset(mx(eqQ), my(eqP)))
    }
    Text(
        "Equilibrium Price P* = $${String.format(Locale.US, "%.1f", eqP)}  ·  Quantity Q* = ${String.format(Locale.US, "%.1f", eqQ)}",
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
    )
    Text("Demand shift", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
    Slider(value = demandShift, onValueChange = { demandShift = it }, valueRange = -2.5f..2.5f)
    Text("Supply shift", style = MaterialTheme.typography.labelSmall, color = colors.accent)
    Slider(value = supplyShift, onValueChange = { supplyShift = it }, valueRange = -2.5f..2.5f)
}
