package com.nexora.learning

import com.nexora.learning.core.engine.SafeCodeEvaluator
import com.nexora.learning.data.model.CodeTestCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeCodeEvaluatorTest {

    @Test
    fun runsSumEvenTests() {
        val code = """
            def sum_even(nums):
                total = 0
                for n in nums:
                    if n % 2 == 0:
                        total += n
                return total
        """.trimIndent()
        val res = SafeCodeEvaluator.runPythonTests(
            code = code,
            functionName = "sum_even",
            testCases = listOf(
                CodeTestCase("mixed", listOf("[1, 2, 3, 4, 5, 6]"), "12"),
                CodeTestCase("empty", listOf("[]"), "0"),
                CodeTestCase("negatives", listOf("[-4, -3, 2, 8]"), "6"),
            ),
        )
        assertTrue("Expected ok but got error=${res.error}, results=${res.results}", res.ok)
        assertEquals(3, res.results.count { it.passed })
    }

    @Test
    fun runsPalindromeWithReverseSliceAndLower() {
        val code = """
            def is_palindrome(text):
                s = text.lower()
                return s == s[::-1]
        """.trimIndent()
        val res = SafeCodeEvaluator.runPythonTests(
            code = code,
            functionName = "is_palindrome",
            testCases = listOf(
                CodeTestCase("mixed case", listOf("\"Level\""), "True"),
                CodeTestCase("non", listOf("\"nexora\""), "False"),
            ),
        )
        assertTrue("Expected ok but got error=${res.error}, results=${res.results}", res.ok)
    }

    @Test
    fun runsFindMaxHandlingNegatives() {
        val code = """
            def find_max(nums):
                best = nums[0]
                for n in nums:
                    if n > best:
                        best = n
                return best
        """.trimIndent()
        val res = SafeCodeEvaluator.runPythonTests(
            code = code,
            functionName = "find_max",
            testCases = listOf(
                CodeTestCase("all negative", listOf("[-10, -3, -25]"), "-3"),
                CodeTestCase("single", listOf("[42]"), "42"),
            ),
        )
        assertTrue("Expected ok but got error=${res.error}, results=${res.results}", res.ok)
    }

    @Test
    fun stopsInfiniteLoopsAndBlocksImports() {
        val loop = "def f(x):\n    while True:\n        x += 1\n    return x"
        val loopRes = SafeCodeEvaluator.runPythonTests(loop, "f", listOf(CodeTestCase("t", listOf("1"), "2")))
        assertFalse(loopRes.ok)

        val blocked = SafeCodeEvaluator.runPythonTests("import os\ndef f(): return 1", "f", emptyList())
        assertFalse(blocked.ok)
        assertTrue(blocked.error!!.contains("blocked"))
    }
}
