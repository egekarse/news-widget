package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

/** What the phone does with a story the server chose. */
class PushTest {
    private val now = 1_798_103_700_000L
    private val phone = AppSettings(onboarded = true)
    private val plain = phone.copy(topics = listOf("TOP")) // No chosen category, so none of their topics.
    private fun a(title: String, source: String) = Article(title, "https://$source.example/1", source, now - 120_000)
    private val story = PushStory("x-1", Region.TURKIYE, "general", now - 60_000, 6, false,
        "MSB: S-400'den çıkma süreci başladı", listOf(
            a("MSB: S-400'den çıkma süreci başladı", "NTV"), a("S-400'lerden çıkış süreci başladı", "A Haber"),
            a("SON DAKİKA | MSB açıkladı: S-400'lerin sahipliğinden çıkılıyor", "Sabah"),
            a("MSB: S-400'lerin sahipliğinden çıkma süreci başladı", "Karar"), a("S-400'lerden çıkılma süreci başladı", "DHA")))

    @Test fun `an untouched story is accepted as the server chose it`() {
        assertEquals(5, story.forReader(phone, now)!!.size)
        assertEquals(story.copy(articles = story.articles.map { it.copy(time = it.time / 1000 * 1000) }), PushStory.parse(story.data()))
    }

    @Test fun `switches, countries and age are respected`() {
        assertNull(story.forReader(phone.copy(breaking = false), now))
        assertNull(story.forReader(phone.copy(onboarded = false), now))
        assertNull(story.forReader(phone.copy(breakingRegions = listOf(Region.SPAIN)), now))
        assertNull(story.forReader(phone, now + PushKind.BREAKING.fresh))
        assertNull(story.forReader(phone.copy(alertsFrom = now), now))
    }

    @Test fun `muted words and outlets are taken out first`() {
        assertNull(story.forReader(phone.copy(mutedWords = listOf("s-400")), now))
        // Four outlets are still left, which is what Normal asks for.
        assertEquals(4, story.forReader(phone.copy(muted = listOf("Sabah")), now)!!.size)
        // Not enough is left, or the shown headline's own outlet is muted.
        assertNull(story.forReader(phone.copy(muted = listOf("Sabah", "Karar", "DHA")), now))
        assertNull(story.forReader(phone.copy(muted = listOf("NTV")), now))
    }

    @Test fun `a switched-off category hides the story`() {
        val match = PushStory("x-2", Region.TURKIYE, "general", now, 5, true, "Galatasaray derbiyi kazandı",
            List(5) { a("Galatasaray derbiyi kazandı", "Kaynak $it") })
        assertNull(match.forReader(phone.copy(topics = listOf("TOP", "BUSINESS")), now))
        assertNotNull(match.forReader(phone, now))
    }

    @Test fun `topics follow the settings and tell nothing else`() {
        assertEquals(setOf("son-dakika_TURKIYE_NORMAL"), pushTopics(plain, true, false))
        assertEquals(setOf("son-dakika_TURKIYE_HIGH", "gece-acik"), pushTopics(plain.copy(sensitivity = Sensitivity.HIGH, quietNights = false), true, false))
        assertEquals(emptySet<String>(), pushTopics(plain, false, false))
        assertEquals(emptySet<String>(), pushTopics(plain.copy(breaking = false), true, false))
        assertEquals(emptySet<String>(), pushTopics(plain.copy(breakingRegions = listOf(Region.SPAIN), quietNights = false), true, false))
        val words = plain.copy(alertWords = listOf("gizli"), mutedWords = listOf("özel"), muted = listOf("NTV"))
        assertEquals(pushTopics(plain, true, false), pushTopics(words, true, false))
    }

    // Öne çıkan, chosen by the server at 14:00.
    private val two = java.util.Calendar.getInstance().apply { set(2026, 11, 28, 14, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    private val hour = 3_600_000L
    private val big = PushStory("h-1", Region.TURKIYE, "general", two, 6, false, "Muradiye afet bölgesi ilan edildi", listOf(
        "Muradiye afet bölgesi ilan edildi" to "NTV", "Depremin vurduğu Muradiye afet bölgesi ilan edildi" to "Sabah",
        "Van Muradiye afet bölgesi oldu" to "Karar", "Muradiye'ye afet bölgesi kararı" to "DHA")
        .map { (t, s) -> Article(t, "https://$s.example/2", s, two - hour) }, PushKind.HIGHLIGHT, fresh = 6)

    @Test fun `an öne çıkan story passes once and keeps its kind on the way`() {
        val e = big.asHighlight(phone, two + 60_000)!!
        assertEquals("Muradiye afet bölgesi ilan edildi", e.line); assertEquals(4, e.related.size)
        assertEquals(big, PushStory.parse(big.data()))
        val told = phone.copy(digestSeen = e.related.flatMap(Breaking::alertKeys))
        assertNull(big.asHighlight(told, two + 60_000))
        // Said before in other words, by Son dakika or by the digest.
        assertNull(big.asHighlight(phone.copy(notified = listOf(Breaking.norm("Van'ın Muradiye ilçesi afet bölgesi ilan edildi"))), two + 60_000))
    }

    @Test fun `öne çıkan keeps to this phone's own limits and choices`() {
        assertNull(big.asHighlight(phone.copy(highlights = false), two))
        assertNull(big.asHighlight(phone.copy(mutedWords = listOf("muradiye")), two))
        assertNull(big.asHighlight(phone.copy(muted = listOf("NTV")), two))
        assertNull("too few outlets left", big.asHighlight(phone.copy(muted = listOf("Sabah", "Karar")), two))
        assertNotNull(big.asHighlight(phone.copy(muted = listOf("Sabah")), two))
        assertNull("too old", big.asHighlight(phone, two + 61 * 60_000))
        assertNull("one went out an hour ago", big.asHighlight(phone.copy(highlightTimes = listOf(two - hour)), two))
        assertNotNull(big.asHighlight(phone.copy(highlightTimes = listOf(two - 2 * hour)), two))
        assertNull("a breaking alert just now", big.asHighlight(phone.copy(alertTimes = listOf(two + 60_000)), two + 5 * 60_000))
        // The fourth of a day needs six outlets in the last hours, the eighth outlet opens a full day.
        val four = phone.copy(highlightTimes = listOf(two - 5 * hour, two - 4 * hour, two - 2 * hour))
        assertNotNull(big.asHighlight(four, two)); assertNull(big.copy(fresh = 5).asHighlight(four, two))
        val full = phone.copy(highlightTimes = List(5) { two - 5 * hour + it * hour * 4 / 5 })
        assertNull(big.asHighlight(full, two)); assertNotNull(big.copy(fresh = 8).asHighlight(full, two))
        // It was chosen before ten at night but came after.
        val late = big.copy(sentAt = two + 8 * hour - 60_000, articles = big.articles.map { it.copy(time = two + 7 * hour) })
        assertNull(late.asHighlight(phone, two + 8 * hour + 60_000))
    }

    @Test fun `each kind has its own topic`() {
        assertEquals(setOf("son-dakika_TURKIYE_NORMAL", "one-cikan_TURKIYE"), pushTopics(plain, true, true))
        assertEquals(setOf("one-cikan_TURKIYE"), pushTopics(plain.copy(breaking = false, quietNights = false), true, true))
        assertEquals(emptySet<String>(), pushTopics(plain.copy(breaking = false, highlights = false), true, true))
        assertEquals("kategori_TURKIYE_s.gaming", PushStory.subject(Region.TURKIYE, "s:gaming"))
        // FCM's own limit on a topic's name.
        for (t in PRESET_TOPICS) assertTrue(Regex("[a-zA-Z0-9-_.~%]{1,900}").matches(PushStory.subject(Region.TURKIYE, t.id)))
        assertNull("an unknown kind is left alone", PushStory.parse(big.data() + ("k" to "x")))
    }

    private val game = big.copy(id = "c-1", line = "Yeni PlayStation tanıtıldı", kind = PushKind.CATEGORY, subject = "s:gaming", articles = listOf(
        Article("Yeni PlayStation tanıtıldı", "https://a.example/3", "NTV", two - hour), Article("PlayStation'ın yenisi tanıtıldı", "https://b.example/3", "Sabah", two - hour),
        Article("Yeni oyun konsolu PlayStation tanıtıldı", "https://c.example/3", "Karar", two - hour)))
    private val gamer = phone.copy(topics = listOf("TOP", LATEST, "s:gaming"))

    @Test fun `a category's story reaches only who chose it, within their limits`() {
        assertEquals(game, PushStory.parse(game.data()))
        assertEquals(game.line, game.asTopic(gamer, two)!!.line)
        assertNull("not chosen", game.asTopic(gamer.copy(topics = listOf("TOP", "SPORTS")), two))
        assertNull("notifications off", game.asTopic(gamer.copy(breaking = false), two))
        assertNull(game.asTopic(gamer.copy(mutedWords = listOf("playstation")), two))
        assertNull("too few outlets left", game.asTopic(gamer.copy(muted = listOf("Sabah")), two))
        assertNull("told by Öne çıkan", game.asTopic(gamer.copy(digestSeen = game.articles.flatMap(Breaking::alertKeys)), two))
        assertNull("another notification just now", game.asTopic(gamer.copy(alertTimes = listOf(two - 60_000)), two))
        assertNull("an hour after the last", game.asTopic(gamer.copy(topicAlerts = listOf("${two - hour}|SPORTS")), two))
        // One a day from each for a reader of three, two for a reader of one.
        val earlier = listOf("${two - 3 * hour}|s:gaming")
        assertNotNull(game.asTopic(gamer.copy(topicAlerts = earlier), two))
        assertNull(game.asTopic(gamer.copy(topics = listOf("SPORTS", "WORLD", "s:gaming"), topicAlerts = earlier), two))
    }

    @Test fun `only ready-made categories become topics`() {
        val s = phone.copy(topics = listOf("TOP", LATEST, ForYou.ID, MINE_TOPIC, "k:Galatasaray", "s:gaming", "SPORTS"), highlights = false)
        assertEquals(setOf("son-dakika_TURKIYE_NORMAL", "kategori_TURKIYE_s.gaming", "kategori_TURKIYE_SPORTS"), pushTopics(s, true, true))
        assertEquals(emptySet<String>(), pushTopics(s.copy(breaking = false), true, true))
        // A removed category an older phone still has stored: no topic, and its story isn't shown.
        assertEquals(setOf("son-dakika_TURKIYE_NORMAL"), pushTopics(s.copy(topics = listOf("TOP", KKTC_TOPIC)), true, true))
        assertNull(game.copy(subject = KKTC_TOPIC).asTopic(gamer.copy(topics = listOf("TOP", KKTC_TOPIC)), two))
    }
}
