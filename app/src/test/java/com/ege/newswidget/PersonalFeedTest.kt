package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class PersonalFeedTest {
    private val now = 200_000_000L
    private val settings = AppSettings(personalize = false)
    private fun story(title: String, id: String, source: String = "A", time: Long = now, score: Float = 3f) =
        ForYou.Cand(Article(title, id, source, time), score, "topic")
    private fun rank(vararg pool: ForYou.Cand, s: AppSettings = settings) =
        ForYou.rank(pool.toList(), s, now, emptyList()) { error("Personalisation is disabled") }.map { it.link }

    @Test fun mutedStaleAndFutureStoriesStayOut() {
        assertEquals(listOf("a"), rank(story("Orman", "a"), story("Kent", "b", "B"),
            story("Yağmur", "c", time = 1), story("Köprü", "d", time = now + 3600000),
            story("Sinema", "e"), s = settings.copy(muted = listOf("B"), mutedWords = listOf("sinema"))))
    }

    @Test fun oneStoryAcrossSeveralSourcesIsNotRepeatedAfterReading() {
        val a = story("Karadeniz kıyılarında fırtına uyarısı", "a")
        val b = story("Karadeniz kıyılarında fırtına uyarısı yapıldı", "b", "B")
        assertEquals(listOf("a", "b"), rank(a, a, b))
        assertTrue(rank(a, b, s = settings.copy(read = listOf("a"))).isEmpty())
    }

    @Test fun sourceDiversityBreaksTies() {
        assertEquals(listOf("a", "c", "b"), rank(story("Deniz", "a"), story("Borsa", "b"), story("Sanat", "c", "B")))
    }

    @Test fun preferenceChangeInvalidatesPersonalCache() {
        assertNotEquals(personalKey(settings), personalKey(settings.copy(personalize = true)))
        assertNotEquals(personalKey(settings), personalKey(settings.copy(alertWords = listOf("Ankara"))))
    }

    @Test fun learnedInterestCanChangeOrder() {
        val stories = listOf(story("Deniz", "a"), story("Sanat", "b", "B"))
        val ranked = ForYou.rank(stories, settings.copy(personalize = true), now, emptyList()) {
            if (it.source == "B") 3f else 0f
        }
        assertEquals("b", ranked.first().link)
    }
}
