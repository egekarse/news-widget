package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

class AttemptWindowTest {
    @Test fun fiveTriesAMinuteWithoutWaiting() {
        val w = AttemptWindow()
        for (i in 0 until 4) { w.record(i * 1_000L); assertEquals(0L, w.waitFor(i * 1_000L)) }
        w.record(4_000L)
        // The sixth try waits until the first one (at 0 s) is a minute old.
        assertEquals(56_000L, w.waitFor(4_000L))
        assertEquals(0L, w.waitFor(60_000L))
    }

    @Test fun oldTriesLeaveTheWindow() {
        val w = AttemptWindow()
        repeat(5) { w.record(it * 100L) }
        assertEquals(0L, w.waitFor(60_400L))
        w.record(60_400L)
        assertEquals(0L, w.waitFor(60_400L))
    }
}
