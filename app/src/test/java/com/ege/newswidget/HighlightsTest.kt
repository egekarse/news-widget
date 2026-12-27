package com.ege.newswidget

import java.util.Calendar
import org.junit.Assert.*
import org.junit.Test

class HighlightsTest {
    private fun at(hour: Int, minute: Int = 0) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 22, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }

    @Test fun atMostFiveADayBetweenNineAndTenNinetyMinutesApart() {
        val noon = at(12)
        assertTrue(Highlights.due(emptyList(), noon))
        assertFalse(Highlights.due(emptyList(), at(8, 59)))
        assertFalse(Highlights.due(emptyList(), at(22)))
        assertFalse(Highlights.due(listOf(at(10, 31).timeInMillis), noon))
        assertTrue(Highlights.due(listOf(at(10, 30).timeInMillis), noon))
        assertTrue(Highlights.due(listOf(at(9, 30).timeInMillis), noon))
        val five = (0..4).map { at(9, it * 5).timeInMillis }
        assertTrue(Highlights.due(five.take(3), noon))
        assertFalse(Highlights.due(five, noon))
        // A much bigger story: two more a day, an hour after the last one.
        assertTrue(Highlights.bigDue(five, noon))
        assertFalse(Highlights.bigDue(listOf(at(11, 30).timeInMillis), noon))
        assertTrue(Highlights.bigDue(listOf(at(10, 50).timeInMillis), noon))
        assertFalse(Highlights.bigDue(five + at(10).timeInMillis + at(10, 30).timeInMillis, noon))
        assertFalse(Highlights.bigDue(emptyList(), at(22)))
        // An ordinary one waits half an hour after a breaking alert; the fourth and fifth need 6 outlets in 4 hours.
        assertFalse(Highlights.due(emptyList(), noon, alerts = listOf(at(11, 40).timeInMillis)))
        assertTrue(Highlights.due(emptyList(), noon, alerts = listOf(at(11, 20).timeInMillis)))
        assertEquals(0, Highlights.minFresh(five.take(2), noon))
        assertEquals(Highlights.LATE_OUTLETS, Highlights.minFresh(five.take(3), noon))
        // Nor within the hour after a breaking alert.
        assertFalse(Highlights.bigDue(five, noon, others = listOf(at(11, 30).timeInMillis)))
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

    @Test fun aFloodThatPutPeopleAtRiskIsADisasterButAForecastIsNot() {
        listOf(
            "Antalya'yı sağanak vurdu. Yollar göle döndü, araçlarda mahsur kalan 5 kişi kurtarıldı",
            "Antalya'da sağanak: Araçlar yolda mahsur kaldı, seraları su bastı",
            "Meteoroloji'nin uyarısının ardından Antalya'yı sağanak vurdu: Evleri ve yolları su bastı",
            "Antalya'da sağanak esareti: Yollar göle döndü, evleri su bastı!",
            "Antalya'yı sağanak vurdu: Yollar şelaleye döndü, araçlar suya gömüldü",
        ).forEach { assertTrue(it, AlertPriority.disaster(it)) }
        listOf(
            "Bodrum'da sağanak etkili oldu; cadde ve sokaklar göle döndü",
            "5 il için sarı kodlu uyarı: Kuvvetli sağanak ve kar bekleniyor",
            "Sağanak, kuvvetli rüzgar ve kar geliyor: 5 ile sarı kodlu uyarı | Antalya'da sağanak: Arabalar suya gömüldü",
            "Bugün hava nasıl olacak? Meteoroloji'den sağanak, kuvvetli rüzgar ve sis uyarısı",
            "Burdur-Antalya kara yolu kar nedeniyle kapandı: Sürücüler yolda mahsur kaldı",
            "Antalya'da yağış yaşamı olumsuz etkiledi",
        ).forEach { assertFalse(it, AlertPriority.disaster(it)) }
    }
}
