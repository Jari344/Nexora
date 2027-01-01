package com.nexora.learning.feature.practice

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraEmptyState
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraPrimaryButton
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSecondaryButton
import com.nexora.learning.core.designsystem.NexoraTag
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.designsystem.NexoraTopBar
import com.nexora.learning.core.engine.CodeExecutionResult
import com.nexora.learning.core.engine.GradeResult
import com.nexora.learning.core.engine.PracticeGrader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PracticeSessionScreen(
    mode: String,
    filter: String,
    container: AppContainer,
    onBack: () -> Unit,
    onAskTutor: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val scope = rememberCoroutineScope()
    val attempts by container.progress.practiceAttempts.collectAsStateWithLifecycle(emptyList())
    val allItems = remember { container.curriculum.practiceItems() }

    val sessionItems = remember(mode, filter, allItems, attempts.isNotEmpty()) {
        when (mode.lowercase()) {
            "type" -> allItems.filter { it.type.equals(filter, ignoreCase = true) }
            "difficulty" -> allItems.filter { it.difficulty.equals(filter, ignoreCase = true) }
            "subject" -> allItems.filter { it.subjectId == filter }.ifEmpty { allItems.take(6) }
            "revision" -> {
                val latest = attempts.groupBy { it.questionId }.mapValues { (_, list) -> list.maxByOrNull { it.timestampMs } }
                val missed = latest.values.filterNotNull().filter { !it.correct }.map { it.questionId }.toSet()
                allItems.filter { it.id in missed }
            }
            else -> allItems
        }
    }

    var currentIdx by remember { mutableIntStateOf(0) }
    var sessionCorrect by remember { mutableIntStateOf(0) }
    var sessionAnswered by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NexoraTopBar(
            title = if (mode == "revision") "Revision Mode" else "Practice Session",
            subtitle = if (sessionItems.isEmpty()) "" else "Item ${(currentIdx + 1).coerceAtMost(sessionItems.size)} of ${sessionItems.size}",
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.accentMuted)
                        .clickable { onAskTutor() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.Spark, contentDescription = "AI Tutor", tint = colors.accent, modifier = Modifier.size(18.dp))
                }
            },
        )

        if (sessionItems.isEmpty()) {
            NexoraEmptyState(
                icon = NexoraIcons.CheckCircle,
                title = "Nothing queued right now",
                message = "Try a mixed lab session or explore another subject mode.",
                actionLabel = "Back to Lab",
                onAction = onBack,
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        if (finished) {
            val pct = if (sessionAnswered == 0) 0 else (sessionCorrect * 100) / sessionAnswered
            Column(modifier = Modifier.padding(16.dp)) {
                NexoraCard(accentBorder = colors.success.copy(alpha = 0.4f)) {
                    Text("Session complete", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text("You solved $sessionCorrect of $sessionAnswered correctly ($pct%).", style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    NexoraProgressBar(if (sessionAnswered == 0) 0f else sessionCorrect.toFloat() / sessionAnswered, color = colors.success)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexoraPrimaryButton("Practice again", modifier = Modifier.weight(1f), onClick = {
                            currentIdx = 0; sessionCorrect = 0; sessionAnswered = 0; finished = false
                        })
                        NexoraSecondaryButton("Done", onClick = onBack)
                    }
                }
            }
            return@Column
        }

        val item = sessionItems[currentIdx.coerceIn(0, sessionItems.lastIndex)]
        var selectedOption by remember(item.id) { mutableIntStateOf(-1) }
        var textInput by remember(item.id) { mutableStateOf(if (item.type == "CODING") item.starterCode else "") }
        var hintsShown by remember(item.id) { mutableIntStateOf(0) }
        var gradeResult by remember(item.id) { mutableStateOf<GradeResult?>(null) }
        var codeResult by remember(item.id) { mutableStateOf<CodeExecutionResult?>(null) }
        var runnerLabel by remember(item.id) { mutableStateOf("") }
        var runningCode by remember(item.id) { mutableStateOf(false) }
        var showSolution by remember(item.id) { mutableStateOf(false) }

        NexoraProgressBar(
            progress = (currentIdx + 1).toFloat() / sessionItems.size,
            color = colors.accent,
            height = 3.dp,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NexoraTag(item.subjectTitle, color = colors.accent, containerColor = colors.accentMuted)
                NexoraTag(item.type.replace("_", " "), color = colors.cyan, containerColor = colors.cyanMuted)
                NexoraTag(item.difficulty)
            }

            NexoraCard {
                Text(item.prompt, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                if (item.unit.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Expected unit: ${item.unit}", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
            }

            when (item.type.uppercase()) {
                "CODING" -> {
                    CodeEditorCard(
                        code = textInput,
                        language = item.language,
                        onCodeChange = { textInput = it },
                        onReset = { textInput = item.starterCode; codeResult = null },
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexoraPrimaryButton(
                            text = if (runningCode) "Running…" else "Run tests",
                            icon = NexoraIcons.Play,
                            enabled = !runningCode && textInput.isNotBlank(),
                            containerColor = colors.cyan,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                runningCode = true
                                scope.launch {
                                    val (res, label) = withContext(Dispatchers.Default) {
                                        container.tutor.executeCode(item.language, textInput, item.functionName, item.testCases)
                                    }
                                    codeResult = res
                                    runnerLabel = label
                                    runningCode = false
                                    if (gradeResult == null || !gradeResult!!.correct) {
                                        val g = GradeResult(
                                            correct = res.ok,
                                            scorePercent = if (res.ok) 100 else (res.results.count { it.passed } * 100 / res.results.size.coerceAtLeast(1)),
                                            feedback = if (res.ok) "All tests passed! ${item.explanation}" else (res.error ?: "Some test cases failed. Check the outputs below."),
                                        )
                                        gradeResult = g
                                        sessionAnswered += 1
                                        if (res.ok) sessionCorrect += 1
                                        container.progress.recordPracticeAttempt(
                                            item.id, item.subjectId, item.type, item.difficulty,
                                            res.ok, hintsShown, textInput.take(300),
                                        )
                                    }
                                }
                            },
                        )
                        if (runningCode) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp).align(Alignment.CenterVertically), color = colors.cyan, strokeWidth = 2.dp)
                        }
                    }

                    codeResult?.let { cr ->
                        NexoraCard(accentBorder = if (cr.ok) colors.success else colors.error) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    if (cr.ok) "All tests passed (${cr.runtimeMs} ms)" else "Tests failed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (cr.ok) colors.success else colors.error,
                                )
                                if (runnerLabel.isNotBlank()) NexoraTag(runnerLabel)
                            }
                            if (!cr.error.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(cr.error, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = colors.error)
                            }
                            if (cr.stdout.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("stdout:\n${cr.stdout}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = colors.textSecondary)
                            }
                            cr.results.forEach { tc ->
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (tc.passed) colors.successMuted else colors.errorMuted)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(tc.label, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (tc.passed) "✓ ${tc.actual}" else "Got ${tc.actual} · Exp ${tc.expected}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (tc.passed) colors.success else colors.error,
                                    )
                                }
                            }
                        }
                    }
                }

                "MCQ", "TRUE_FALSE", "CONCEPTUAL", "SCENARIO" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.options.forEachIndexed { idx, opt ->
                            val isChosen = selectedOption == idx
                            val isRight = idx == item.correctIndex
                            val answered = gradeResult != null
                            val border = when {
                                answered && isRight -> colors.success
                                answered && isChosen && !isRight -> colors.error
                                isChosen -> colors.accent
                                else -> colors.border
                            }
                            val bg = when {
                                answered && isRight -> colors.successMuted
                                answered && isChosen && !isRight -> colors.errorMuted
                                isChosen -> colors.accentMuted
                                else -> colors.surface
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .border(1.dp, border, RoundedCornerShape(10.dp))
                                    .clickable(enabled = !answered) { selectedOption = idx }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${'A' + idx}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(12.dp))
                                Text(opt, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                            }
                        }
                    }
                }

                else -> {
                    val label = when (item.type.uppercase()) {
                        "MATH", "PHYSICS" -> "Numeric answer${if (item.unit.isNotBlank()) " (${item.unit})" else ""}"
                        "FILL_BLANK" -> "Missing term"
                        else -> "Your answer"
                    }
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text(label) },
                        minLines = if (item.type == "SHORT_ANSWER") 3 else 1,
                        maxLines = 6,
                        enabled = gradeResult == null,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                    )
                }
            }

            // Progressive Hints (never reveal answer immediately!)
            if (item.hints.isNotEmpty() && gradeResult == null) {
                if (hintsShown > 0) {
                    NexoraCard(elevated = true) {
                        Text("Hints (${hintsShown}/${item.hints.size})", style = MaterialTheme.typography.labelLarge, color = colors.warning)
                        Spacer(Modifier.height(4.dp))
                        item.hints.take(hintsShown).forEachIndexed { idx, h ->
                            Text("${idx + 1}. $h", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                    }
                }
                if (hintsShown < item.hints.size) {
                    NexoraSecondaryButton(
                        text = if (hintsShown == 0) "Show hint (1/${item.hints.size})" else "Next hint (${hintsShown + 1}/${item.hints.size})",
                        icon = NexoraIcons.Lightbulb,
                        onClick = { hintsShown += 1 },
                    )
                }
            }

            // Check Answer button for non-coding items
            if (item.type.uppercase() != "CODING" && gradeResult == null) {
                val canSubmit = if (item.options.isNotEmpty()) selectedOption >= 0 else textInput.isNotBlank()
                NexoraPrimaryButton(
                    text = "Check answer",
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val res = PracticeGrader.gradeItem(item, textInput, selectedOption)
                        gradeResult = res
                        sessionAnswered += 1
                        if (res.correct) sessionCorrect += 1
                        scope.launch {
                            container.progress.recordPracticeAttempt(
                                item.id, item.subjectId, item.type, item.difficulty,
                                res.correct, hintsShown,
                                if (item.options.isNotEmpty()) item.options.getOrElse(selectedOption) { "" } else textInput,
                            )
                        }
                    },
                )
            }

            // Result Feedback + Step-by-Step Solution
            gradeResult?.let { res ->
                NexoraCard(accentBorder = if (res.correct) colors.success else colors.warning) {
                    Text(
                        text = if (res.correct) "Correct · ${res.scorePercent}%" else "Review & try again next time",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (res.correct) colors.success else colors.warning,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(res.feedback, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)

                    if (item.solutionSteps.isNotEmpty() || item.solutionCode.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        NexoraSecondaryButton(
                            text = if (showSolution) "Hide step-by-step solution" else "Show step-by-step solution",
                            onClick = { showSolution = !showSolution },
                        )
                        if (showSolution) {
                            Spacer(Modifier.height(10.dp))
                            item.solutionSteps.forEachIndexed { idx, s ->
                                Text("${idx + 1}. $s", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                            }
                            if (item.solutionCode.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.codeBg)
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = highlightPython(item.solutionCode),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    )
                                }
                            }
                        }
                    }
                }

                NexoraPrimaryButton(
                    text = if (currentIdx < sessionItems.lastIndex) "Next problem" else "Finish session",
                    icon = NexoraIcons.ArrowRight,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (currentIdx < sessionItems.lastIndex) currentIdx += 1 else finished = true
                    },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CodeEditorCard(
    code: String,
    language: String,
    onCodeChange: (String) -> Unit,
    onReset: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val lines = code.split("\n").size.coerceAtLeast(4)
    val transform = remember { PythonSyntaxTransformation() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(colors.codeBg)
            .border(1.dp, colors.border, RoundedCornerShape(11.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF151923))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "editor.${if (language == "python") "py" else "txt"}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = colors.textSecondary,
            )
            Text(
                text = "Reset",
                style = MaterialTheme.typography.labelMedium,
                color = colors.cyan,
                modifier = Modifier.clickable(onClick = onReset),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Column(modifier = Modifier.width(26.dp)) {
                for (i in 1..lines) {
                    Text(
                        text = "$i",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp),
                        color = Color(0xFF565E72),
                    )
                }
            }
            BasicTextField(
                value = code,
                onValueChange = onCodeChange,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = Color(0xFFE6EAF2),
                ),
                cursorBrush = SolidColor(colors.cyan),
                visualTransformation = transform,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private class PythonSyntaxTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlightPython(text.text), OffsetMapping.Identity)
}

private fun highlightPython(source: String): AnnotatedString = buildAnnotatedString {
    val keywords = setOf("def", "return", "for", "in", "if", "elif", "else", "while", "and", "or", "not", "True", "False", "None")
    val builtins = setOf("len", "sum", "min", "max", "range", "abs", "int", "str", "float", "sorted", "print")
    append(source)
    addStyle(SpanStyle(color = Color(0xFFE6EAF2)), 0, source.length)

    // Numbers
    Regex("\\b\\d+(\\.\\d+)?\\b").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFFE5B567)), it.range.first, it.range.last + 1)
    }
    // Keywords & builtins
    Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(source).forEach { m ->
        when (m.value) {
            in keywords -> addStyle(SpanStyle(color = Color(0xFFA799FF), fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            in builtins -> addStyle(SpanStyle(color = Color(0xFF4CD3DF)), m.range.first, m.range.last + 1)
        }
    }
    // Strings
    Regex("\"[^\"]*\"|'[^']*'").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFF7CD992)), it.range.first, it.range.last + 1)
    }
    // Comments
    Regex("#[^\\n]*").findAll(source).forEach {
        addStyle(SpanStyle(color = Color(0xFF6B7385)), it.range.first, it.range.last + 1)
    }
}
