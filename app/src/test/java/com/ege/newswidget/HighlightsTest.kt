package com.ege.newswidget

import java.util.Calendar
import org.junit.Assert.*
import org.junit.Test

class HighlightsTest {
    private fun at(hour: Int, minute: Int = 0) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 22, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }

    @Test fun atMostThreeADayBetweenNineAndTenTwoHoursApart() {
        val noon = at(12)
        assertTrue(Highlights.due(emptyList(), noon))
        assertFalse(Highlights.due(emptyList(), at(8, 59)))
        assertFalse(Highlights.due(emptyList(), at(22)))
        assertFalse(Highlights.due(listOf(at(11).timeInMillis), noon))
        assertTrue(Highlights.due(listOf(at(9, 30).timeInMillis), noon))
        assertFalse(Highlights.due(listOf(at(9).timeInMillis, at(9, 5).timeInMillis, at(9, 10).timeInMillis), noon))
        // Yesterday's three do not count today.
        val yesterday = at(20).apply { add(Calendar.DAY_OF_MONTH, -1) }.timeInMillis
        assertTrue(Highlights.due(listOf(yesterday, yesterday + 1, yesterday + 2), noon))
    }

    @Test fun picksAWidelyCarriedStoryThatHasNotGoneOutYet() {
        val now = 50_000_000L
        val bridge = listOf(
            "Kanal İstanbul köprüsünün tamamlanmasına son 30 metre",
            "Kanal İstanbul köprüsünde son 30 metre kaldı",
            "Kanal İstanbul köprüsünün tamamlanmasına 30 metre kaldı",
        ).mapIndexed { i, t -> Article(t, "https://example.org/b$i", "Gazete $i", now - 30 * 60_000L) }
        val entry = Highlights.pick(bridge, AppSettings(), now)
        assertNotNull(entry)
        assertTrue(entry!!.line.startsWith("Kanal İstanbul"))
        // Two outlets are not enough, and a story already sent as breaking news is skipped.
        assertNull(Highlights.pick(bridge.take(2), AppSettings(), now))
        val sent = AppSettings(notified = bridge.flatMap(Breaking::alertKeys))
        assertNull(Highlights.pick(bridge, sent, now))
    }
}
