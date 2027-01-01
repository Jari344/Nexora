package com.nexora.learning.core.engine

import kotlin.math.max
import kotlin.math.roundToInt

data class Sm2State(
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Float,
    val dueAtMs: Long,
)

/**
 * Simplified SM-2 spaced repetition scheduler.
 * quality: 1 = Again, 3 = Hard, 4 = Good, 5 = Easy.
 */
object Sm2Scheduler {
    private const val DAY_MS = 86_400_000L

    fun schedule(
        previousReps: Int,
        previousIntervalDays: Int,
        previousEase: Float,
        quality: Int,
        nowMs: Long,
    ): Sm2State {
        val q = quality.coerceIn(0, 5)
        var reps = previousReps
        var interval: Int
        var ease = previousEase

        if (q < 3) {
            reps = 0
            interval = 1
        } else {
            interval = when (reps) {
                0 -> if (q >= 5) 4 else 1
                1 -> if (q == 3) 4 else 6
                else -> (previousIntervalDays * ease).roundToInt().coerceAtLeast(previousIntervalDays + 1)
            }
            if (q == 3 && reps >= 2) {
                interval = max(1, (interval * 0.8f).roundToInt())
            } else if (q == 5 && reps >= 1) {
                interval = (interval * 1.25f).roundToInt()
            }
            reps += 1
        }

        val delta = 0.1f - (5 - q) * (0.08f + (5 - q) * 0.02f)
        ease = (ease + delta).coerceAtLeast(1.3f)

        val dueMs = if (q < 3) nowMs + 10 * 60_000L else nowMs + interval * DAY_MS
        return Sm2State(
            repetitions = reps,
            intervalDays = interval,
            easeFactor = ease,
            dueAtMs = dueMs,
        )
    }
}
