package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

class FeaturedTest {
    private val now = 1798102800000L
    private val min = 60_000L
    private fun story(title: String, vararg outlets: Pair<String, Long>) =
        outlets.map { (src, ago) -> Article(title, "https://ornek.example/${src.hashCode()}/${title.hashCode()}", src, now - ago * min) }

    @Test fun mostOutletsInTwoHoursLeads() {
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
}
