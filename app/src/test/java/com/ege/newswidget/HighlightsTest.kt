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

    @Test fun bonaOzelInterestsChooseBetweenEquallyCarriedStories() {
        val now = 50_000_000L
        fun story(title: String, key: String) = (0..2).map { Article("$title ${listOf("", "açıklandı", "belli oldu")[it]}".trim(),
            "https://example.org/$key$it", "Gazete $it", now - 30 * 60_000L) }
        val economy = story("Merkez Bankası rezerv rakamları", "e")
        val space = story("Türkiye'nin ilk ay aracı fırlatma takvimi", "s")
        val liked: (Article) -> Float = { if ("ay aracı" in it.title) 6f else 0f }
        assertTrue(Highlights.pick(economy + space, AppSettings(), now, interest = liked)!!.line.contains("ay aracı"))
        // A story the reader would rather not see is not sent at all.
        val disliked: (Article) -> Float = { if ("ay aracı" in it.title) -5f else 0f }
        assertNull(Highlights.pick(space, AppSettings(), now, interest = disliked))
        // With personalisation off, interests are ignored.
        assertNotNull(Highlights.pick(space, AppSettings(personalize = false), now, interest = disliked))
    }

    /** Öne çıkan sends an accident only when it is strong: 5+ outlets or 3+ dead (Ege, Dec 27). */
    @Test fun aWeakAccidentGivesWayToTheNextStory() {
        val now = 50_000_000L
        fun crash(n: Int, title: String) = (0 until n).map { i ->
            Article(if (i % 2 == 0) title else "$title (Son dakika)", "https://example.org/c$n$i", "Haber $i", now - 20 * 60_000L)
        }
        val weak = crash(4, "İstanbul Sarıyer'de zincirleme kaza: 9 kişi yaralandı")
        assertNull(Highlights.pick(weak, AppSettings(), now))
        val bridge = listOf("Kanal İstanbul köprüsünün tamamlanmasına son 30 metre", "Kanal İstanbul köprüsünde son 30 metre kaldı",
            "Kanal İstanbul köprüsünün tamamlanmasına 30 metre kaldı")
            .mapIndexed { i, t -> Article(t, "https://example.org/b$i", "Gazete $i", now - 30 * 60_000L) }
        assertTrue(Highlights.pick(weak + bridge, AppSettings(), now)!!.line.startsWith("Kanal İstanbul"))
        assertTrue(Highlights.pick(crash(5, "İstanbul Sarıyer'de zincirleme kaza: 9 kişi yaralandı") + bridge, AppSettings(), now)!!
            .line.contains("zincirleme kaza"))
        assertTrue(Highlights.pick(crash(4, "İstanbul Sarıyer'de zincirleme kaza: 3 kişi öldü") + bridge, AppSettings(), now)!!
            .line.contains("zincirleme kaza"))
    }
}
