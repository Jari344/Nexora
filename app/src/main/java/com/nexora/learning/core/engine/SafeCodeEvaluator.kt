package com.nexora.learning.core.engine

import com.nexora.learning.data.model.CodeTestCase

data class CodeCaseResult(
    val label: String,
    val passed: Boolean,
    val actual: String,
    val expected: String,
    val error: String? = null,
)

data class CodeExecutionResult(
    val ok: Boolean,
    val stdout: String = "",
    val error: String? = null,
    val results: List<CodeCaseResult> = emptyList(),
    val runtimeMs: Long = 0L,
)

/**
 * Safe offline evaluator for educational Python-subset coding challenges.
 * Executes purely in memory with a hard step cap (no shell, reflection, I/O, or infinite loops).
 * Supports: def, return, if/elif/else, for/in, while, assignments, lists, arithmetic, comparisons,
 * boolean ops, indexing, slicing, len, sum, min, max, abs, range, int, float, str, bool, sorted,
 * reversed, print, append/lower/upper/strip/split/join.
 */
object SafeCodeEvaluator {

    private const val MAX_STEPS = 12_000
    private const val MAX_CALL_DEPTH = 48

    fun runPythonTests(
        code: String,
        functionName: String,
        testCases: List<CodeTestCase>,
    ): CodeExecutionResult {
        val start = System.currentTimeMillis()
        if (code.length > 12_000) {
            return CodeExecutionResult(ok = false, error = "Code exceeds 12,000 character limit.")
        }
        val forbidden = listOf("import ", "__import__", "open(", "exec(", "eval(", "os.", "sys.", "subprocess")
        val hit = forbidden.firstOrNull { code.contains(it) }
        if (hit != null) {
            return CodeExecutionResult(
                ok = false,
                error = "'$hit' is blocked in the offline sandbox. Configure the backend runner for full runtime support.",
            )
        }

        val interp = MiniPythonInterpreter()
        val stdout = StringBuilder()
        return try {
            interp.loadModule(code, stdout)
            if (functionName.isBlank()) {
                return CodeExecutionResult(
                    ok = true,
                    stdout = stdout.toString().trimEnd(),
                    runtimeMs = System.currentTimeMillis() - start,
                )
            }
            val results = testCases.map { tc ->
                try {
                    val argVals = tc.args.map { interp.evalLiteral(it) }
                    val actual = interp.callFunction(functionName, argVals, stdout)
                    val expectedVal = interp.evalLiteral(tc.expected)
                    val passed = valuesEqual(actual, expectedVal)
                    CodeCaseResult(
                        label = tc.label,
                        passed = passed,
                        actual = formatValue(actual),
                        expected = formatValue(expectedVal),
                    )
                } catch (e: Exception) {
                    CodeCaseResult(
                        label = tc.label,
                        passed = false,
                        actual = "Error",
                        expected = tc.expected,
                        error = e.message ?: "Execution error",
                    )
                }
            }
            CodeExecutionResult(
                ok = results.all { it.passed },
                stdout = stdout.toString().trimEnd(),
                results = results,
                runtimeMs = System.currentTimeMillis() - start,
            )
        } catch (e: Exception) {
            CodeExecutionResult(
                ok = false,
                stdout = stdout.toString().trimEnd(),
                error = e.message ?: "Syntax or runtime error",
                runtimeMs = System.currentTimeMillis() - start,
            )
        }
    }

    private fun valuesEqual(a: Any?, b: Any?): Boolean {
        if (a == null && b == null) return true
        if (a is Number && b is Number) {
            return kotlin.math.abs(a.toDouble() - b.toDouble()) < 1e-6
        }
        if (a is List<*> && b is List<*>) {
            return a.size == b.size && a.indices.all { valuesEqual(a[it], b[it]) }
        }
        return a == b
    }

    fun formatValue(v: Any?): String = when (v) {
        null -> "None"
        is Boolean -> if (v) "True" else "False"
        is String -> v
        is Double -> if (kotlin.math.abs(v - v.toLong()) < 1e-9) v.toLong().toString() else v.toString()
        is List<*> -> "[" + v.joinToString(", ") {
            if (it is String) "\"$it\"" else formatValue(it)
        } + "]"
        else -> v.toString()
    }

    private data class Line(val indent: Int, val text: String, val lineNo: Int)
    private data class PyFunc(val params: List<String>, val body: List<Line>)
    private class ReturnSignal(val value: Any?) : RuntimeException()

    private class MiniPythonInterpreter {
        private val funcs = mutableMapOf<String, PyFunc>()
        private val globals = mutableMapOf<String, Any?>()
        private var steps = 0
        private var depth = 0

        private fun tick() {
            steps += 1
            if (steps > MAX_STEPS) {
                throw IllegalStateException("Execution stopped: step limit ($MAX_STEPS) exceeded (check for infinite loops).")
            }
        }

        fun loadModule(code: String, stdout: StringBuilder) {
            val lines = parseLines(code)
            execBlock(lines, globals, stdout)
        }

        fun callFunction(name: String, args: List<Any?>, stdout: StringBuilder): Any? {
            val fn = funcs[name] ?: throw IllegalArgumentException("Function '$name' is not defined.")
            return invokeFunc(fn, args, stdout)
        }

        fun evalLiteral(expr: String): Any? = evalExpr(expr.trim(), mutableMapOf(), StringBuilder())

        private fun parseLines(code: String): List<Line> =
            code.lines().mapIndexedNotNull { idx, raw ->
                val expanded = raw.replace("\t", "    ")
                val stripped = stripComment(expanded).trimEnd()
                if (stripped.isBlank()) null
                else Line(
                    indent = stripped.takeWhile { it == ' ' }.length,
                    text = stripped.trim(),
                    lineNo = idx + 1,
                )
            }

        private fun stripComment(line: String): String {
            var inSingle = false
            var inDouble = false
            for (i in line.indices) {
                val c = line[i]
                if (c == '\'' && !inDouble) inSingle = !inSingle
                else if (c == '"' && !inSingle) inDouble = !inDouble
                else if (c == '#' && !inSingle && !inDouble) return line.substring(0, i)
            }
            return line
        }

        private fun collectIndented(lines: List<Line>, startIdx: Int, parentIndent: Int): Pair<List<Line>, Int> {
            val body = mutableListOf<Line>()
            var i = startIdx
            while (i < lines.size && lines[i].indent > parentIndent) {
                body.add(lines[i])
                i += 1
            }
            return body to i
        }

        private fun invokeFunc(fn: PyFunc, args: List<Any?>, stdout: StringBuilder): Any? {
            depth += 1
            if (depth > MAX_CALL_DEPTH) throw IllegalStateException("Maximum recursion depth exceeded.")
            try {
                val locals = globals.toMutableMap()
                fn.params.forEachIndexed { idx, p ->
                    locals[p] = args.getOrNull(idx)
                }
                execBlock(fn.body, locals, stdout)
                return null
            } catch (r: ReturnSignal) {
                return r.value
            } finally {
                depth -= 1
            }
        }

        private fun execBlock(lines: List<Line>, env: MutableMap<String, Any?>, stdout: StringBuilder) {
            var i = 0
            while (i < lines.size) {
                tick()
                val line = lines[i]
                val t = line.text
                when {
                    t == "pass" -> i += 1
                    t.startsWith("def ") -> {
                        val header = t.removePrefix("def ").removeSuffix(":").trim()
                        val open = header.indexOf('(')
                        val close = header.lastIndexOf(')')
                        if (open < 0 || close < open) throw IllegalArgumentException("Invalid def at line ${line.lineNo}")
                        val name = header.substring(0, open).trim()
                        val params = header.substring(open + 1, close)
                            .split(",")
                            .map { it.substringBefore("=").substringBefore(":").trim() }
                            .filter { it.isNotEmpty() }
                        val (body, nextIdx) = collectIndented(lines, i + 1, line.indent)
                        funcs[name] = PyFunc(params, body)
                        i = nextIdx
                    }
                    t.startsWith("return") -> {
                        val expr = t.removePrefix("return").trim()
                        val v = if (expr.isEmpty()) null else evalExpr(expr, env, stdout)
                        throw ReturnSignal(v)
                    }
                    t.startsWith("if ") -> {
                        val branches = mutableListOf<Pair<String?, List<Line>>>()
                        val cond = t.removePrefix("if ").removeSuffix(":").trim()
                        val (ifBody, afterIf) = collectIndented(lines, i + 1, line.indent)
                        branches.add(cond to ifBody)
                        var cursor = afterIf
                        while (cursor < lines.size && lines[cursor].indent == line.indent) {
                            val nt = lines[cursor].text
                            if (nt.startsWith("elif ")) {
                                val ec = nt.removePrefix("elif ").removeSuffix(":").trim()
                                val (eb, next) = collectIndented(lines, cursor + 1, line.indent)
                                branches.add(ec to eb)
                                cursor = next
                            } else if (nt.startsWith("else:")) {
                                val (eb, next) = collectIndented(lines, cursor + 1, line.indent)
                                branches.add(null to eb)
                                cursor = next
                                break
                            } else break
                        }
                        for ((bCond, bBody) in branches) {
                            if (bCond == null || toBool(evalExpr(bCond, env, stdout))) {
                                execBlock(bBody, env, stdout)
                                break
                            }
                        }
                        i = cursor
                    }
                    t.startsWith("for ") -> {
                        val rest = t.removePrefix("for ").removeSuffix(":").trim()
                        val inIdx = rest.indexOf(" in ")
                        if (inIdx < 0) throw IllegalArgumentException("Invalid for loop at line ${line.lineNo}")
                        val varName = rest.substring(0, inIdx).trim()
                        val iterExpr = rest.substring(inIdx + 4).trim()
                        val iterable = evalExpr(iterExpr, env, stdout)
                        val items: List<Any?> = when (iterable) {
                            is List<*> -> iterable.toList()
                            is String -> iterable.map { it.toString() }
                            else -> throw IllegalArgumentException("Value is not iterable at line ${line.lineNo}")
                        }
                        val (body, nextIdx) = collectIndented(lines, i + 1, line.indent)
                        for (item in items) {
                            tick()
                            env[varName] = item
                            execBlock(body, env, stdout)
                        }
                        i = nextIdx
                    }
                    t.startsWith("while ") -> {
                        val cond = t.removePrefix("while ").removeSuffix(":").trim()
                        val (body, nextIdx) = collectIndented(lines, i + 1, line.indent)
                        while (toBool(evalExpr(cond, env, stdout))) {
                            tick()
                            execBlock(body, env, stdout)
                        }
                        i = nextIdx
                    }
                    else -> {
                        execSimple(t, env, stdout, line.lineNo)
                        i += 1
                    }
                }
            }
        }

        private fun execSimple(t: String, env: MutableMap<String, Any?>, stdout: StringBuilder, lineNo: Int) {
            for (op in listOf("+=", "-=", "*=")) {
                val idx = findTopLevelToken(t, op)
                if (idx > 0) {
                    val name = t.substring(0, idx).trim()
                    val rhs = evalExpr(t.substring(idx + op.length).trim(), env, stdout)
                    val cur = env[name] ?: throw IllegalArgumentException("Undefined variable '$name' at line $lineNo")
                    env[name] = when (op) {
                        "+=" -> addValues(cur, rhs)
                        "-=" -> toDouble(cur) - toDouble(rhs)
                        else -> toDouble(cur) * toDouble(rhs)
                    }
                    return
                }
            }
            val eqIdx = findAssignmentEquals(t)
            if (eqIdx > 0) {
                val lhs = t.substring(0, eqIdx).trim()
                val rhsVal = evalExpr(t.substring(eqIdx + 1).trim(), env, stdout)
                if (lhs.contains(",")) {
                    val names = lhs.split(",").map { it.trim() }
                    val vals = rhsVal as? List<*> ?: listOf(rhsVal)
                    names.forEachIndexed { idx, n -> env[n] = vals.getOrNull(idx) }
                } else {
                    env[lhs] = rhsVal
                }
                return
            }
            evalExpr(t, env, stdout)
        }

        private fun findAssignmentEquals(s: String): Int {
            var depth = 0
            var inS = false
            var inD = false
            for (i in s.indices) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    when (c) {
                        '(', '[', '{' -> depth++
                        ')', ']', '}' -> depth--
                        '=' -> if (depth == 0) {
                            val prev = s.getOrNull(i - 1)
                            val next = s.getOrNull(i + 1)
                            if (prev !in listOf('=', '!', '<', '>', '+', '-', '*') && next != '=') return i
                        }
                    }
                }
            }
            return -1
        }

        private fun evalExpr(raw: String, env: MutableMap<String, Any?>, stdout: StringBuilder): Any? {
            tick()
            val s = raw.trim()
            if (s.isEmpty()) return null
            if (isWrappedInParens(s)) return evalExpr(s.substring(1, s.length - 1), env, stdout)

            // Logical OR / AND
            splitTopLevel(s, " or ")?.let { (l, r) ->
                return if (toBool(evalExpr(l, env, stdout))) true else toBool(evalExpr(r, env, stdout))
            }
            splitTopLevel(s, " and ")?.let { (l, r) ->
                return if (!toBool(evalExpr(l, env, stdout))) false else toBool(evalExpr(r, env, stdout))
            }
            if (s.startsWith("not ")) return !toBool(evalExpr(s.removePrefix("not "), env, stdout))

            // Membership & comparisons
            for (op in listOf(" not in ", " in ", "==", "!=", "<=", ">=", "<", ">")) {
                splitTopLevel(s, op)?.let { (l, r) ->
                    val lv = evalExpr(l, env, stdout)
                    val rv = evalExpr(r, env, stdout)
                    return when (op) {
                        "==" -> valuesEqual(lv, rv)
                        "!=" -> !valuesEqual(lv, rv)
                        "<=" -> toDouble(lv) <= toDouble(rv)
                        ">=" -> toDouble(lv) >= toDouble(rv)
                        "<" -> toDouble(lv) < toDouble(rv)
                        ">" -> toDouble(lv) > toDouble(rv)
                        " in " -> containsValue(rv, lv)
                        " not in " -> !containsValue(rv, lv)
                        else -> false
                    }
                }
            }

            // Addition / Subtraction (rightmost top-level)
            splitRightTopLevel(s, listOf('+', '-'))?.let { (op, l, r) ->
                if (l.isNotBlank()) {
                    val lv = evalExpr(l, env, stdout)
                    val rv = evalExpr(r, env, stdout)
                    return if (op == '+') addValues(lv, rv) else normalizeNumber(toDouble(lv) - toDouble(rv))
                }
            }

            // Multiplication / Division / Modulo
            splitRightTopLevel(s, listOf('*', '/', '%'))?.let { (op, l, r) ->
                if (op == '/' && r.startsWith("/")) {
                    val lv = evalExpr(l, env, stdout)
                    val rv = evalExpr(r.removePrefix("/"), env, stdout)
                    return kotlin.math.floor(toDouble(lv) / toDouble(rv)).toLong().toDouble()
                }
                if (l.endsWith("/")) {
                    val lv = evalExpr(l.dropLast(1), env, stdout)
                    val rv = evalExpr(r, env, stdout)
                    return kotlin.math.floor(toDouble(lv) / toDouble(rv)).toLong().toDouble()
                }
                val lv = evalExpr(l, env, stdout)
                val rv = evalExpr(r, env, stdout)
                return when (op) {
                    '*' -> if (lv is String) lv.repeat(toDouble(rv).toInt().coerceIn(0, 200))
                        else normalizeNumber(toDouble(lv) * toDouble(rv))
                    '/' -> normalizeNumber(toDouble(lv) / toDouble(rv))
                    '%' -> normalizeNumber(toDouble(lv) % toDouble(rv))
                    else -> null
                }
            }

            // Unary minus
            if (s.startsWith("-")) return -toDouble(evalExpr(s.drop(1), env, stdout))

            // Literals
            when (s) {
                "True", "true" -> return true
                "False", "false" -> return false
                "None", "null" -> return null
            }
            if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
                return s.substring(1, s.length - 1)
                    .replace("\\n", "\n")
                    .replace("\\t", "\t")
            }
            if (s.startsWith("[") && s.endsWith("]")) {
                val inner = s.substring(1, s.length - 1).trim()
                if (inner.isEmpty()) return mutableListOf<Any?>()
                return splitArgs(inner).map { evalExpr(it, env, stdout) }.toMutableList()
            }
            s.toDoubleOrNull()?.let { return normalizeNumber(it) }

            // Method call: target.method(args)
            val dotIdx = findTopLevelDotBeforeCall(s)
            if (dotIdx > 0 && s.endsWith(")")) {
                val targetExpr = s.substring(0, dotIdx)
                val rest = s.substring(dotIdx + 1)
                val paren = rest.indexOf('(')
                val method = rest.substring(0, paren).trim()
                val argStr = rest.substring(paren + 1, rest.length - 1)
                val target = evalExpr(targetExpr, env, stdout)
                val args = if (argStr.isBlank()) emptyList() else splitArgs(argStr).map { evalExpr(it, env, stdout) }
                return callMethod(target, method, args)
            }

            // Indexing / slicing: target[idx]
            if (s.endsWith("]") && findMatchingBracket(s) > 0) {
                val open = findMatchingBracket(s)
                val target = evalExpr(s.substring(0, open), env, stdout)
                val idxExpr = s.substring(open + 1, s.length - 1)
                return sliceOrIndex(target, idxExpr, env, stdout)
            }

            // Function call: name(args)
            val openParen = findTopLevelChar(s, '(')
            if (openParen > 0 && s.endsWith(")")) {
                val fnName = s.substring(0, openParen).trim()
                val argStr = s.substring(openParen + 1, s.length - 1)
                val args = if (argStr.isBlank()) emptyList() else splitArgs(argStr).map { evalExpr(it, env, stdout) }
                return callBuiltinOrUser(fnName, args, stdout)
            }

            // Identifier lookup
            if (env.containsKey(s)) return env[s]
            if (globals.containsKey(s)) return globals[s]
            throw IllegalArgumentException("Unknown symbol '$s'")
        }

        private fun callBuiltinOrUser(name: String, args: List<Any?>, stdout: StringBuilder): Any? {
            return when (name) {
                "len" -> when (val v = args.firstOrNull()) {
                    is List<*> -> v.size.toDouble()
                    is String -> v.length.toDouble()
                    else -> 0.0
                }
                "abs" -> kotlin.math.abs(toDouble(args.firstOrNull()))
                "sum" -> ((args.firstOrNull() as? List<*>) ?: args).sumOf { toDouble(it) }
                "min" -> if (args.size == 1 && args[0] is List<*>) (args[0] as List<*>).minOf { toDouble(it) }
                    else args.minOf { toDouble(it) }
                "max" -> if (args.size == 1 && args[0] is List<*>) (args[0] as List<*>).maxOf { toDouble(it) }
                    else args.maxOf { toDouble(it) }
                "int" -> toDouble(args.firstOrNull()).toLong().toDouble()
                "float" -> toDouble(args.firstOrNull())
                "str" -> formatValue(args.firstOrNull())
                "bool" -> toBool(args.firstOrNull())
                "sorted" -> {
                    val list = (args.firstOrNull() as? List<*>)?.toMutableList() ?: mutableListOf()
                    list.sortBy { toDouble(it) }
                    list
                }
                "reversed" -> ((args.firstOrNull() as? List<*>)?.reversed())?.toMutableList()
                    ?: args.firstOrNull()?.toString()?.reversed()
                "range" -> {
                    val nums = args.map { toDouble(it).toInt() }
                    val start = if (nums.size >= 2) nums[0] else 0
                    val end = if (nums.size >= 2) nums[1] else nums.getOrElse(0) { 0 }
                    val step = if (nums.size >= 3) nums[2] else 1
                    val out = mutableListOf<Any?>()
                    if (step > 0) {
                        var v = start
                        while (v < end && out.size < 2000) { out.add(v.toDouble()); v += step }
                    } else if (step < 0) {
                        var v = start
                        while (v > end && out.size < 2000) { out.add(v.toDouble()); v += step }
                    }
                    out
                }
                "print" -> {
                    stdout.append(args.joinToString(" ") { formatValue(it) }).append("\n")
                    null
                }
                else -> {
                    val fn = funcs[name] ?: throw IllegalArgumentException("Unknown function '$name'")
                    invokeFunc(fn, args, stdout)
                }
            }
        }

        private fun callMethod(target: Any?, method: String, args: List<Any?>): Any? = when (target) {
            is MutableList<*> -> when (method) {
                "append" -> { @Suppress("UNCHECKED_CAST") (target as MutableList<Any?>).add(args.firstOrNull()); null }
                "pop" -> if (target.isNotEmpty()) target.removeAt(target.lastIndex) else null
                "reverse" -> { target.reverse(); null }
                "sort" -> {
                    @Suppress("UNCHECKED_CAST")
                    (target as MutableList<Any?>).sortBy { toDouble(it) }
                    null
                }
                else -> throw IllegalArgumentException("Unsupported list method '$method'")
            }
            is String -> when (method) {
                "lower" -> target.lowercase()
                "upper" -> target.uppercase()
                "strip" -> target.trim()
                "split" -> {
                    val sep = args.firstOrNull()?.toString()
                    if (sep.isNullOrEmpty()) target.trim().split(Regex("\\s+")).toMutableList()
                    else target.split(sep).toMutableList()
                }
                "join" -> {
                    val items = args.firstOrNull() as? List<*> ?: emptyList<Any?>()
                    items.joinToString(target) { formatValue(it) }
                }
                "replace" -> target.replace(args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty())
                else -> throw IllegalArgumentException("Unsupported string method '$method'")
            }
            else -> throw IllegalArgumentException("Cannot call '.$method' on ${target?.javaClass?.simpleName ?: "None"}")
        }

        private fun sliceOrIndex(target: Any?, idxExpr: String, env: MutableMap<String, Any?>, stdout: StringBuilder): Any? {
            if (":" in idxExpr) {
                val parts = idxExpr.split(":")
                val len = when (target) {
                    is List<*> -> target.size
                    is String -> target.length
                    else -> return null
                }
                val start = parts.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { toDouble(evalExpr(it, env, stdout)).toInt() } ?: 0
                val end = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { toDouble(evalExpr(it, env, stdout)).toInt() } ?: len
                val step = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { toDouble(evalExpr(it, env, stdout)).toInt() } ?: 1
                if (step == -1 && parts.getOrNull(0).isNullOrBlank() && parts.getOrNull(1).isNullOrBlank()) {
                    return when (target) {
                        is String -> target.reversed()
                        is List<*> -> target.reversed().toMutableList()
                        else -> null
                    }
                }
                val s = (if (start < 0) len + start else start).coerceIn(0, len)
                val e = (if (end < 0) len + end else end).coerceIn(0, len)
                return when (target) {
                    is String -> if (s <= e) target.substring(s, e) else ""
                    is List<*> -> if (s <= e) target.subList(s, e).toMutableList() else mutableListOf<Any?>()
                    else -> null
                }
            }
            val rawIdx = toDouble(evalExpr(idxExpr, env, stdout)).toInt()
            return when (target) {
                is List<*> -> {
                    val i = if (rawIdx < 0) target.size + rawIdx else rawIdx
                    target.getOrNull(i)
                }
                is String -> {
                    val i = if (rawIdx < 0) target.length + rawIdx else rawIdx
                    target.getOrNull(i)?.toString()
                }
                else -> null
            }
        }

        private fun containsValue(container: Any?, item: Any?): Boolean = when (container) {
            is List<*> -> container.any { valuesEqual(it, item) }
            is String -> container.contains(item?.toString().orEmpty())
            else -> false
        }

        private fun addValues(a: Any?, b: Any?): Any = when {
            a is String || b is String -> formatValue(a) + formatValue(b)
            a is List<*> && b is List<*> -> (a + b).toMutableList()
            else -> normalizeNumber(toDouble(a) + toDouble(b))
        }

        private fun normalizeNumber(d: Double): Double = if (d == -0.0) 0.0 else d

        private fun toDouble(v: Any?): Double = when (v) {
            is Number -> v.toDouble()
            is Boolean -> if (v) 1.0 else 0.0
            is String -> v.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }

        private fun toBool(v: Any?): Boolean = when (v) {
            null -> false
            is Boolean -> v
            is Number -> v.toDouble() != 0.0
            is String -> v.isNotEmpty()
            is List<*> -> v.isNotEmpty()
            else -> true
        }

        private fun isWrappedInParens(s: String): Boolean {
            if (!s.startsWith("(") || !s.endsWith(")")) return false
            var depth = 0
            var inS = false
            var inD = false
            for (i in s.indices) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    if (c == '(') depth++
                    else if (c == ')') depth--
                    if (depth == 0 && i < s.lastIndex) return false
                }
            }
            return depth == 0
        }

        private fun splitTopLevel(s: String, op: String): Pair<String, String>? {
            val idx = findTopLevelToken(s, op)
            return if (idx >= 0) s.substring(0, idx) to s.substring(idx + op.length) else null
        }

        private fun findTopLevelToken(s: String, token: String): Int {
            var depth = 0
            var inS = false
            var inD = false
            for (i in 0..s.length - token.length) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    when (c) {
                        '(', '[', '{' -> depth++
                        ')', ']', '}' -> depth--
                    }
                    if (depth == 0 && s.startsWith(token, i)) return i
                }
            }
            return -1
        }

        private fun splitRightTopLevel(s: String, ops: List<Char>): Triple<Char, String, String>? {
            var depth = 0
            var inS = false
            var inD = false
            for (i in s.lastIndex downTo 1) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    when (c) {
                        ')', ']', '}' -> depth++
                        '(', '[', '{' -> depth--
                    }
                    if (depth == 0 && c in ops) {
                        val prev = s[i - 1]
                        if (prev !in listOf('(', '[', ',', '+', '-', '*', '/', '%', '=', '<', '>', '!')) {
                            return Triple(c, s.substring(0, i).trim(), s.substring(i + 1).trim())
                        }
                    }
                }
            }
            return null
        }

        private fun splitArgs(s: String): List<String> {
            val out = mutableListOf<String>()
            var depth = 0
            var inS = false
            var inD = false
            var start = 0
            for (i in s.indices) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    when (c) {
                        '(', '[', '{' -> depth++
                        ')', ']', '}' -> depth--
                        ',' -> if (depth == 0) {
                            out.add(s.substring(start, i).trim())
                            start = i + 1
                        }
                    }
                }
            }
            out.add(s.substring(start).trim())
            return out
        }

        private fun findTopLevelChar(s: String, ch: Char): Int {
            var depth = 0
            var inS = false
            var inD = false
            for (i in s.indices) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    if (depth == 0 && c == ch) return i
                    when (c) {
                        '(', '[', '{' -> depth++
                        ')', ']', '}' -> depth--
                    }
                }
            }
            return -1
        }

        private fun findMatchingBracket(s: String): Int {
            var depth = 0
            for (i in s.lastIndex downTo 0) {
                when (s[i]) {
                    ']' -> depth++
                    '[' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return -1
        }

        private fun findTopLevelDotBeforeCall(s: String): Int {
            var depth = 0
            var inS = false
            var inD = false
            for (i in s.lastIndex downTo 0) {
                val c = s[i]
                if (c == '\'' && !inD) inS = !inS
                else if (c == '"' && !inS) inD = !inD
                else if (!inS && !inD) {
                    when (c) {
                        ')', ']' -> depth++
                        '(', '[' -> depth--
                        '.' -> if (depth == 0) return i
                    }
                }
            }
            return -1
        }
    }
}
