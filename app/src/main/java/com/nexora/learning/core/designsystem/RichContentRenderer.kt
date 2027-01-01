package com.nexora.learning.core.designsystem

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class Bullet(val text: String) : MdBlock()
    data class Code(val language: String, val body: String) : MdBlock()
    data class DisplayMath(val latex: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
}

/**
 * Lightweight native Markdown + Syntax-Highlighted Code + Math Equation renderer.
 * Zero WebView overhead, smooth 60fps scrolling inside LazyColumn.
 */
@Composable
fun NexoraMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = NexoraTheme.colors.textPrimary,
) {
    val colors = NexoraTheme.colors
    val context = LocalContext.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    Text(
                        text = formatInlineRichText(block.text, colors.accent, colors.cyan),
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.labelLarge
                        },
                        color = textColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = formatInlineRichText(block.text, colors.accent, colors.cyan),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor,
                    )
                }

                is MdBlock.Bullet -> {
                    Row(verticalAlignment = Alignment.Top) {
                        Text("• ", color = colors.cyan, fontWeight = FontWeight.Bold)
                        Text(
                            text = formatInlineRichText(block.text, colors.accent, colors.cyan),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                        )
                    }
                }

                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(7.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = formatInlineRichText(block.text, colors.accent, colors.cyan),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = colors.textSecondary,
                        )
                    }
                }

                is MdBlock.DisplayMath -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.accentMuted.copy(alpha = 0.55f))
                            .border(1.dp, colors.accent.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = prettifyLatex(block.latex),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = 0.3.sp,
                            ),
                            color = colors.textPrimary,
                        )
                    }
                }

                is MdBlock.Code -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.codeBg)
                            .border(1.dp, colors.border, RoundedCornerShape(9.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF161B26))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.textSecondary,
                            )
                            Text(
                                text = "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.cyan,
                                modifier = Modifier.clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("code", block.body))
                                },
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = highlightGenericCode(block.body),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 19.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MdBlock>()
    val para = mutableListOf<String>()
    var i = 0

    fun flushPara() {
        if (para.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(para.joinToString("\n").trim()))
            para.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        when {
            trimmed.startsWith("```") -> {
                flushPara()
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(MdBlock.Code(lang, codeLines.joinToString("\n")))
            }
            trimmed.startsWith("$$") -> {
                flushPara()
                if (trimmed.endsWith("$$") && trimmed.length > 4) {
                    blocks.add(MdBlock.DisplayMath(trimmed.removePrefix("$$").removeSuffix("$$").trim()))
                } else {
                    val mathLines = mutableListOf<String>()
                    val first = trimmed.removePrefix("$$").trim()
                    if (first.isNotEmpty()) mathLines.add(first)
                    i++
                    while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                        mathLines.add(lines[i].trim())
                        i++
                    }
                    if (i < lines.size) {
                        val last = lines[i].trim().removeSuffix("$$").trim()
                        if (last.isNotEmpty()) mathLines.add(last)
                    }
                    blocks.add(MdBlock.DisplayMath(mathLines.joinToString(" ")))
                }
            }
            trimmed.startsWith("### ") -> { flushPara(); blocks.add(MdBlock.Heading(3, trimmed.removePrefix("### "))) }
            trimmed.startsWith("## ") -> { flushPara(); blocks.add(MdBlock.Heading(2, trimmed.removePrefix("## "))) }
            trimmed.startsWith("# ") -> { flushPara(); blocks.add(MdBlock.Heading(1, trimmed.removePrefix("# "))) }
            trimmed.startsWith("> ") -> { flushPara(); blocks.add(MdBlock.Quote(trimmed.removePrefix("> "))) }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                flushPara()
                blocks.add(MdBlock.Bullet(trimmed.drop(2).trim()))
            }
            trimmed.isEmpty() -> flushPara()
            else -> para.add(line)
        }
        i++
    }
    flushPara()
    return blocks
}

fun formatInlineRichText(raw: String, accent: Color, cyan: Color): AnnotatedString {
    val withMath = Regex("\\$([^$]+)\\$").replace(raw) { m -> prettifyLatex(m.groupValues[1]) }
    return buildAnnotatedString {
        var i = 0
        while (i < withMath.length) {
            when {
                withMath.startsWith("**", i) -> {
                    val end = withMath.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val content = withMath.substring(i + 2, end)
                        val start = length
                        append(content)
                        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
                        i = end + 2
                    } else { append("*"); i++ }
                }
                withMath[i] == '`' -> {
                    val end = withMath.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val content = withMath.substring(i + 1, end)
                        val start = length
                        append(content)
                        addStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = cyan, fontSize = 13.sp), start, length)
                        i = end + 1
                    } else { append("`"); i++ }
                }
                withMath[i] == '*' && (i + 1 < withMath.length && withMath[i + 1] != ' ') -> {
                    val end = withMath.indexOf('*', i + 1)
                    if (end > i + 1) {
                        val content = withMath.substring(i + 1, end)
                        val start = length
                        append(content)
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic, color = accent.copy(alpha = 0.92f)), start, length)
                        i = end + 1
                    } else { append("*"); i++ }
                }
                else -> { append(withMath[i]); i++ }
            }
        }
    }
}

fun prettifyLatex(latex: String): String =
    latex
        .replace(Regex("\\\\frac\\{([^}]+)\\}\\{([^}]+)\\}"), "($1) / ($2)")
        .replace(Regex("\\\\sqrt\\{([^}]+)\\}"), "√($1)")
        .replace(Regex("\\\\text\\{([^}]+)\\}"), "$1")
        .replace(Regex("\\\\mathbb\\{R\\}"), "ℝ")
        .replace(Regex("\\\\mathcal\\{L\\}"), "ℒ")
        .replace("\\nabla", "∇")
        .replace("\\partial", "∂")
        .replace("\\lim", "lim")
        .replace("\\to", "→")
        .replace("\\xrightarrow", "→")
        .replace("\\implies", "⇒")
        .replace("\\approx", "≈")
        .replace("\\neq", "≠")
        .replace("\\leq", "≤")
        .replace("\\geq", "≥")
        .replace("\\cdot", "·")
        .replace("\\times", "×")
        .replace("\\top", "ᵀ")
        .replace("\\eta", "η")
        .replace("\\theta", "θ")
        .replace("\\alpha", "α")
        .replace("\\beta", "β")
        .replace("\\sigma", "σ")
        .replace("\\Delta", "Δ")
        .replace("\\in", "∈")
        .replace("\\hat{y}", "ŷ")
        .replace("\\left", "")
        .replace("\\right", "")
        .replace("^2", "²")
        .replace("^3", "³")
        .replace("^n", "ⁿ")
        .replace("{,}", ",")
        .replace(Regex("\\\\([a-zA-Z]+)"), "$1")
        .replace(Regex("[{}]"), "")
        .trim()

fun highlightGenericCode(source: String): AnnotatedString = buildAnnotatedString {
    val keywords = setOf(
        "def", "return", "for", "in", "if", "elif", "else", "while", "and", "or", "not",
        "True", "False", "None", "val", "var", "fun", "class", "const", "let", "async",
        "await", "function", "import", "from", "try", "catch", "except", "SELECT", "FROM", "WHERE",
    )
    val builtins = setOf("len", "sum", "min", "max", "range", "abs", "int", "str", "float", "sorted", "print", "float", "list", "dict", "set")
    append(source)
    addStyle(SpanStyle(color = Color(0xFFE6EAF2)), 0, source.length)
    Regex("\\b\\d+(\\.\\d+)?\\b").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFFE5B567)), it.range.first, it.range.last + 1)
    }
    Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(source).forEach { m ->
        when (m.value) {
            in keywords -> addStyle(SpanStyle(color = Color(0xFFFF9D32), fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            in builtins -> addStyle(SpanStyle(color = Color(0xFF4FB0E8)), m.range.first, m.range.last + 1)
        }
    }
    Regex("\"[^\"]*\"|'[^']*'").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFF7CD992)), it.range.first, it.range.last + 1)
    }
    Regex("(#|//)[^\\n]*").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFF6B7385)), it.range.first, it.range.last + 1)
    }
}
