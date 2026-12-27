package com.ege.newswidget

import java.util.Calendar
import org.junit.Assert.*
import org.junit.Test

/** Ege, Dec 27: a chosen category brings its notifications; sports is no Öne çıkan; a yellow warning isn't for everyone. */
class TopicAlertsTest {
    private val now = 50_000_000_000L
    private fun at(hour: Int, minute: Int = 0) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 27, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }
    private fun story(key: String, vararg titles: String, minutes: Int = 30) =
        titles.mapIndexed { i, t -> Article(t, "https://example.org/$key$i", "Gazete $i", now - minutes * 60_000L) }
    private val player = story("m",
        "Fenerbahçe Mert Hakan Yandaş'la yollarını ayırdı", "Fenerbahçe, Mert Hakan Yandaş ile yollarını ayırdı",
        "Fenerbahçe'de Mert Hakan Yandaş ile yollar ayrıldı", "Mert Hakan Yandaş Fenerbahçe'den ayrıldı",
        "Fenerbahçe'de Mert Hakan Yandaş dönemi sona erdi", "Fenerbahçe Mert Hakan Yandaş'a veda etti")
    private val game = story("g", "GTA 6'nın PC sürümü mart ayında çıkıyor", "GTA 6 PC sürümü mart ayında geliyor",
        "Rockstar duyurdu: GTA 6 PC sürümü mart ayında")
    private fun topic(id: String) = topicOf(id)!!
    private fun choosing(vararg ids: String) = AppSettings(topics = listOf("TOP", LATEST) + ids)

    @Test fun sportsIsNoHighlightButReachesThoseWhoChoseIt() {
        val s = choosing("SPORTS")
        assertNull(Highlights.pick(player, s, now))
        val (t, e) = TopicAlerts.pick(mapOf(topic("SPORTS") to player.take(1)), player, s, now)!!
        assertEquals("SPORTS", t.id)
        assertTrue("Mert Hakan" in e.line)
        // Not again once it has gone out.
        assertNull(TopicAlerts.pick(mapOf(topic("SPORTS") to player.take(1)), player, s.copy(notified = e.related.flatMap(Breaking::alertKeys)), now))
        // Hidden words and outlets still hold.
        assertNull(TopicAlerts.pick(mapOf(topic("SPORTS") to player.take(1)), player, s.copy(mutedWords = listOf("fenerbahçe")), now))
        assertNull(TopicAlerts.pick(mapOf(topic("SPORTS") to player.take(1)), player, s.copy(muted = player.drop(1).map { it.source }), now))
    }

    @Test fun aFollowedTeamStillAlertsWithoutTheCategory() {
        val s = choosing().copy(alertWords = listOf("Fenerbahçe"), alertsFrom = 1L)
        val groups = Breaking.candidates(player, emptyList(), player.take(2), s, now)
        assertTrue(groups.isNotEmpty())
        assertEquals("Fenerbahçe", NoticeFormat.matchedWord(groups.first(), s.alertWords))
        // Without the word, sports is no breaking news.
        assertTrue(Breaking.candidates(player, emptyList(), emptyList(), s.copy(alertWords = emptyList()), now).isEmpty())
    }

    @Test fun onlyRealCategoriesCountAsChosen() {
        assertTrue(TopicAlerts.chosen(listOf("TOP", LATEST, ForYou.ID, MINE_TOPIC, "k:deprem")).isEmpty())
        assertEquals(listOf("s:gaming", "SPORTS"), TopicAlerts.chosen(listOf("TOP", "s:gaming", "SPORTS")).map { it.id })
    }

    @Test fun aNewInstallChoosesNothingUntilThePersonPicks() {
        // The first step starts empty (Ege, Dec 27): no category alert before a pick, then exactly the picks.
        assertTrue(TopicAlerts.chosen(freshTopics).isEmpty())
        val picked = AppSettings(topics = freshTopics + listOf("s:economy", "SCIENCE")).completeWelcome(1L)
        assertEquals(listOf("s:economy", "SCIENCE"), TopicAlerts.chosen(picked.topics).map { it.id })
    }

    @Test fun aSmallSubjectNeedsFewerOutletsThanABusyOne() {
        val s = choosing("s:gaming", "SPORTS")
        assertNotNull(TopicAlerts.pick(mapOf(topic("s:gaming") to game), emptyList(), s, now))
        assertNull(TopicAlerts.pick(mapOf(topic("s:gaming") to game.take(2)), emptyList(), s, now))
        assertNull(TopicAlerts.pick(mapOf(topic("SPORTS") to player.take(1)), player.take(5), s, now))
        // Old news, and a crash found by the word "otomobil".
        assertNull(TopicAlerts.pick(mapOf(topic("s:gaming") to game.map { it.copy(time = now - 5 * 3_600_000L) }), emptyList(), s, now))
        val crash = story("c", "Otomobil şarampole devrildi: 3 yaralı", "Otomobil şarampole devrildi, 3 kişi yaralı", "Şarampole devrilen otomobilde 3 yaralı",
            "Otomobil şarampole devrildi: Yaralılar var", "Şarampole devrilen otomobil: 3 yaralı")
        assertNull(TopicAlerts.pick(mapOf(topic("s:cars") to crash), emptyList(), choosing("s:cars"), now))
    }

    @Test fun fourADayAndOneEachForThoseWithManyCategories() {
        val noon = at(12)
        fun sent(hour: Int, id: String) = "${at(hour).timeInMillis}|$id"
        assertTrue(TopicAlerts.due(emptyList(), noon, true))
        assertFalse(TopicAlerts.due(listOf(sent(11, "SPORTS")), noon, true))
        assertFalse(TopicAlerts.due(listOf(sent(7, "A"), sent(8, "B"), sent(9, "C"), sent(10, "D")), noon, true))
        assertFalse(TopicAlerts.due(emptyList(), at(23, 5), true))
        assertFalse(TopicAlerts.due(emptyList(), at(6, 50), true))
        assertTrue(TopicAlerts.due(emptyList(), at(23, 5), false))
        assertFalse(TopicAlerts.due(emptyList(), noon, true, others = listOf(at(11, 50).timeInMillis)))
        val two = listOf("SPORTS", "s:gaming").map(::topic); val three = two + topic("SCIENCE")
        assertEquals(2, TopicAlerts.next(two, listOf(sent(9, "SPORTS")), emptyMap(), noon).size)
        assertEquals(listOf("s:gaming", "SCIENCE"), TopicAlerts.next(three, listOf(sent(9, "SPORTS")), emptyMap(), noon).map { it.id })
        // Once an hour each, three in one check, the longest unread first.
        val many = three + listOf("WORLD", "HEALTH").map(::topic)
        val read = mapOf("SPORTS" to at(11, 30).timeInMillis, "WORLD" to at(10).timeInMillis)
        assertEquals(listOf("s:gaming", "SCIENCE", "HEALTH"), TopicAlerts.next(many, emptyList(), read, noon).map { it.id })
    }

    @Test fun aYellowWarningIsNoHighlightAndAFloodStillIs() {
        val warning = story("w", "5 il için sarı kodlu uyarı: Kuvvetli sağanak ve kar bekleniyor", "Sağanak, kuvvetli rüzgar ve kar geliyor: 5 ile sarı kodlu uyarı",
            "İçişleri Bakanlığından 5 il için sarı kodlu uyarı", "Kuvvetli sağanak ve kar için 5 ile sarı kodlu uyarı")
        assertNull(Highlights.pick(warning, AppSettings(), now))
        assertTrue(Digest.choose(warning, AppSettings(), now, digest = true).isNotEmpty())
        assertFalse(Digest.mildWarning("Antalya için kırmızı kodlu uyarı"))
        assertFalse(Digest.mildWarning("Meteoroloji uyarmıştı: Antalya'da sağanak evleri su bastı, 5 kişi mahsur kaldı"))
        assertTrue(Digest.mildWarning("Meteoroloji'den Antalya için kuvvetli yağış uyarısı"))
        // Someone who follows a province gets the warning when the headline names it, and only then.
        assertTrue(Breaking.follows("Antalya'ya sarı kodlu uyarı", "Antalya"))
        assertFalse(Breaking.follows("5 il için sarı kodlu uyarı", "Antalya"))
    }
}
