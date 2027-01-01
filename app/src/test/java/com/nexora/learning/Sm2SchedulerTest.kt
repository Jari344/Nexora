package com.nexora.learning

import com.nexora.learning.core.engine.Sm2Scheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2SchedulerTest {

    @Test
    fun schedulesExpandingIntervalsForGoodRecall() {
        val now = 1_000_000L
        val r1 = Sm2Scheduler.schedule(0, 0, 2.5f, 4, now)
        assertEquals(1, r1.repetitions)
        assertEquals(1, r1.intervalDays)

        val r2 = Sm2Scheduler.schedule(r1.repetitions, r1.intervalDays, r1.easeFactor, 4, now)
        assertEquals(2, r2.repetitions)
        assertEquals(6, r2.intervalDays)

        val r3 = Sm2Scheduler.schedule(r2.repetitions, r2.intervalDays, r2.easeFactor, 4, now)
        assertEquals(3, r3.repetitions)
        assertTrue(r3.intervalDays > r2.intervalDays)
    }

    @Test
    fun resetsRepsOnAgainAndFloorsEaseFactor() {
        val now = 1_000_000L
        val res = Sm2Scheduler.schedule(5, 30, 1.35f, 1, now)
        assertEquals(0, res.repetitions)
        assertEquals(1, res.intervalDays)
        assertTrue(res.easeFactor >= 1.3f)
        assertTrue(res.dueAtMs < now + 86_400_000L)
    }
}
