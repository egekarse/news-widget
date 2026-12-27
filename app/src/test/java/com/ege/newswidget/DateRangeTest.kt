package com.ege.newswidget

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateRangeTest {
    private val d = { day: Int -> LocalDate.of(2026, 12, day) }

    @Test fun firstTapStartSecondEnd() {
        var p = DateRange.tap(DateRange.Pick(null, null, false), d(10))
        assertEquals(d(10), p.start); assertNull(p.end)
        p = DateRange.tap(p, d(20))
        assertEquals(d(10), p.start); assertEquals(d(20), p.end)
    }

    @Test fun earlierSecondTapSwaps() {
        val p = DateRange.tap(DateRange.tap(DateRange.Pick(null, null, false), d(20)), d(5))
        assertEquals(d(5), p.start); assertEquals(d(20), p.end)
    }

    @Test fun startBoxAfterEndDropsEnd() {
        val p = DateRange.tap(DateRange.Pick(d(5), d(10), false), d(15))
        assertEquals(d(15), p.start); assertNull(p.end)
    }

    @Test fun gridIsMondayFirst() {
        val g = DateRange.grid(YearMonth.of(2026, 12))   // 1 December 2026 is a Tuesday
        assertNull(g[0]); assertEquals(d(1), g[1]); assertEquals(42, g.size)
        assertEquals(LocalDate.of(2026, 12, 31), g.filterNotNull().last())
    }

    @Test fun millisAreUtcMidnight() {
        assertEquals(d(27), DateRange.date(DateRange.millis(d(27))))
        assertEquals(0L, DateRange.millis(d(27)) % 86_400_000L)
    }

    @Test fun labels() {
        val tr = Locale.forLanguageTag("tr-TR")
        assertEquals("12 Ara 2026", DateRange.label(d(12), d(12), tr))
        assertEquals("12 – 20 Ara 2026", DateRange.label(d(12), d(20), tr))
        assertEquals("28 Kas – 3 Ara 2026", DateRange.label(LocalDate.of(2026, 11, 28), d(3), tr))
    }
}
