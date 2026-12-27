package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PickerDaysTest {
    private val today = LocalDate.of(2026, 12, 27)
    private fun d(y: Int, m: Int, day: Int) = PickerDays.utc(LocalDate.of(y, m, day))

    @Test fun from2005ToToday() {
        assertEquals(2005..2026, PickerDays.years(today))
        assertTrue(PickerDays.allowed(d(2005, 1, 1), today, null, null))
        assertFalse(PickerDays.allowed(d(2004, 12, 31), today, null, null))
        assertTrue(PickerDays.allowed(d(2026, 12, 27), today, null, null))
        assertFalse(PickerDays.allowed(d(2026, 12, 28), today, null, null))
    }

    @Test fun theMonthWrittenOut() {
        assertEquals("15 Aralık 2010", PickerDays.longLabel(d(2010, 12, 15), java.util.Locale.forLanguageTag("tr")))
        assertEquals("27 Ağustos 2026", PickerDays.longLabel(d(2026, 8, 27), java.util.Locale.forLanguageTag("tr")))
    }

    @Test fun theEndNeverBeforeTheStart() {
        val start = d(2010, 6, 10)
        assertFalse(PickerDays.allowed(d(2010, 6, 9), today, start, null))
        assertTrue(PickerDays.allowed(d(2010, 6, 10), today, start, null))
        assertFalse(PickerDays.allowed(d(2010, 6, 11), today, null, start))
    }
}
