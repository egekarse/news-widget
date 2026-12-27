package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeSheetTest {
    @Test fun hourKeepsTheMinutes() {
        assertEquals(18 * 60 + 7, TimePick.withHour(9 * 60 + 7, 18))
        assertEquals(0, TimePick.withHour(23 * 60, 0))
    }

    @Test fun minutesKeepTheHour() {
        assertEquals(21 * 60 + 30, TimePick.withMinute(21 * 60 + 3, 30))
        assertEquals(23 * 60 + 55, TimePick.withMinute(1439, 55))
    }

    @Test fun twentyFourHoursAndEveryMinute() {
        assertEquals(24, TimePick.hours.size)
        assertEquals((0..59).toList(), TimePick.minutes)
        assertEquals("07", TimePick.two(7))
        assertEquals("18:30", timeLabel(18 * 60 + 30))
    }
}
