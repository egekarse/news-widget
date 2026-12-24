package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

/** What the phone does with a story the server chose. */
class PushTest {
    private val now = 1_798_103_700_000L
    private val phone = AppSettings(onboarded = true)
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
        assertNull(story.forReader(phone, now + PushStory.FRESH))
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
        assertEquals(setOf("son-dakika_TURKIYE_NORMAL"), pushTopics(phone, true))
        assertEquals(setOf("son-dakika_TURKIYE_HIGH", "gece-acik"), pushTopics(phone.copy(sensitivity = Sensitivity.HIGH, quietNights = false), true))
        assertEquals(emptySet<String>(), pushTopics(phone, false))
        assertEquals(emptySet<String>(), pushTopics(phone.copy(breaking = false), true))
        assertEquals(emptySet<String>(), pushTopics(phone.copy(breakingRegions = listOf(Region.SPAIN), quietNights = false), true))
        val words = phone.copy(alertWords = listOf("gizli"), mutedWords = listOf("özel"), muted = listOf("NTV"))
        assertEquals(pushTopics(phone, true), pushTopics(words, true))
    }
}
