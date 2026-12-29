package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

class FeaturedTest {
    private val now = 1798102800000L
    private val min = 60_000L
    private fun story(title: String, vararg outlets: Pair<String, Long>) =
        outlets.map { (src, ago) -> Article(title, "https://ornek.example/${src.hashCode()}/${title.hashCode()}", src, now - ago * min) }

    @Test fun mostWidelyCarriedLatelyLeads() {
        val first = story("Meclis bütçeyi kabul etti", "NTV" to 30L, "Karar" to 40L)
        val big = story("BDDK kart limiti kararını kaldırdı", "NTV" to 20L, "Karar" to 30L, "Anadolu Ajansı" to 50L, "Habertürk" to 70L)
        val old = story("Dünkü deprem", "NTV" to 500L, "Karar" to 520L, "Sözcü" to 530L, "BirGün" to 540L, "TRT Haber" to 550L)
        val list = listOf(first, old, big)
        assertEquals(big, Featured.first(list, now).first())
        assertEquals(3, Featured.first(list, now).size)
    }

    @Test fun withoutThreeOutletsTheDayDecidesThenTheList() {
        val a = story("Bir", "NTV" to 30L)
        val b = story("İki", "NTV" to 300L, "Karar" to 400L)
        assertEquals(b, Featured.first(listOf(a, b), now).first())
        val c = story("Üç", "NTV" to 30L)
        assertEquals(a, Featured.first(listOf(a, c), now).first())
    }

    @Test fun aTieGoesToTheNewest() {
        val older = story("Eski", "NTV" to 60L, "Karar" to 70L, "Sözcü" to 80L)
        val newer = story("Yeni", "NTV" to 10L, "Karar" to 20L, "Sözcü" to 90L)
        assertEquals(newer, Featured.first(listOf(older, newer), now).first())
    }

    @Test fun theStoryOnTopStaysUntilAnotherIsClearlyAhead() {
        val top = story("Asgari ücret açıklandı", "NTV" to 70L, "Karar" to 75L, "Sözcü" to 80L, "BirGün" to 90L, "TRT Haber" to 95L, "Habertürk" to 100L)
        val close = story("Meclis bütçeyi kabul etti", "NTV" to 15L, "Karar" to 20L, "Sözcü" to 30L, "BirGün" to 35L)
        val held = top.map { it.link }.toSet()
        // Without memory the fresher story would lead; with the old top remembered, it stays (not clearly ahead).
        assertEquals(close, Featured.first(listOf(top, close), now).first())
        assertEquals(top, Featured.choose(listOf(close, top), now, held).stories.first())
    }

    @Test fun aBigNewStoryTakesOverAtOnce() {
        val top = story("Asgari ücret açıklandı", "NTV" to 70L, "Karar" to 75L, "Sözcü" to 80L, "BirGün" to 90L)
        val big = story("Deprem", "NTV" to 5L, "Karar" to 6L, "Sözcü" to 7L, "BirGün" to 8L, "TRT Haber" to 9L, "Habertürk" to 10L, "Anadolu Ajansı" to 12L)
        assertEquals(big, Featured.choose(listOf(top, big), now, top.map { it.link }.toSet()).stories.first())
    }

    @Test fun aStoryNobodyWritesAboutAnyMoreFades() {
        val gone = story("Dünkü maç", "NTV" to 300L, "Karar" to 310L, "Sözcü" to 320L, "BirGün" to 330L, "TRT Haber" to 340L)
        val fresh = story("Yeni", "NTV" to 10L, "Karar" to 15L, "Sözcü" to 20L)
        val c = Featured.choose(listOf(gone, fresh), now, gone.map { it.link }.toSet())
        assertEquals(fresh, c.stories.first())
        assertEquals(fresh.map { it.link }.toSet(), c.held)
    }

    @Test fun eachOutletCountsOnceByItsNewestPiece() {
        val one = story("Tek", "NTV" to 10L) + story("Tek", "NTV" to 5L).map { it.copy(link = "https://ornek.example/ikinci") }
        assertEquals(Featured.weight(story("Tek", "NTV" to 5L), now), Featured.weight(one, now), 0.001f)
        assertEquals(0.5f, Featured.weight(story("Bir", "NTV" to 60L), now), 0.01f)
    }
}
