package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Headlines as Turkish and foreign outlets ran them on 23 December 2026. */
class StoryClusterTest {
    private fun a(title: String, i: Int) = Article(title, "https://example.org/$i", "Outlet $i", i.toLong())

    @Test fun oneDeathReportedManyWaysIsOneStory() {
        val turkish = listOf(
            "Sinema dünyası bir efsaneyi kaybetti: Clint Eastwood öldü",
            "Hollywood efsanesi Clint Eastwood 96 yaşında hayatını kaybetti",
            "Clint Eastwood hayatını kaybetti",
            "Oscarlı oyuncu ve yönetmen Clint Eastwood 96 yaşında hayatını kaybetti",
            "Hollywood'da bir devir kapandı: Oyuncu ve yönetmen Clint Eastwood 96 yaşında yaşamını yitirdi",
            "Clint Eastwood 96 yaşında aramızdan ayrıldı",
            "Hollywood'un kovboyu Clint Eastwood hayatını kaybetti",
            "Efsane isim Clint Eastwood hayatını kaybetti",
            "Sinema Tarihinde Bir Devir Kapandı: 4 Oscarlı Efsane Clint Eastwood 96 Yaşında Hayatını Kaybetti! - Beyazperde",
        ).mapIndexed { i, t -> a(t, i) }
        assertEquals(1, Breaking.cluster(turkish, keepAll = true).size)

        val english = listOf(
            "Clint Eastwood, Oscar-winning Hollywood director, dies aged 96",
            "Clint Eastwood dead at 96",
            "Oscar-winning director and actor Clint Eastwood dead at 96",
            "Clint Eastwood, Hollywood Giant, Quiet Tough Guy, Dies at 96",
        ).mapIndexed { i, t -> a(t, i) }
        assertEquals(1, Breaking.cluster(english, keepAll = true).size)
    }

    @Test fun otherStoriesAboutTheSamePersonStayApart() {
        val items = listOf(
            "Clint Eastwood 96 yaşında hayatını kaybetti",
            "Clint Eastwood'un yeni filmi vizyona girdi",
            "Trump, Eisenkot ile Beyaz Saray'da görüştü",
            "Trump İran'ı yeni yaptırımlarla uyardı",
            "Trump, Eisenkot ile görüşmesinin ardından açıklama yaptı",
        ).mapIndexed { i, t -> a(t, i) }
        val groups = Breaking.cluster(items, keepAll = true).map { g -> g.map { it.title } }
        assertTrue(groups.none { g -> g.any { "vizyona" in it } && g.any { "kaybetti" in it } })
        assertTrue(groups.none { g -> g.any { "İran" in it } && g.any { "Eisenkot" in it } })
    }

    @Test fun twoDifferentDeathsDoNotMerge() {
        val items = listOf(
            "Clint Eastwood 96 yaşında hayatını kaybetti",
            "Usta sanatçı Müjdat Gezen hayatını kaybetti",
            "Ünlü yazar 80 yaşında hayatını kaybetti",
        ).mapIndexed { i, t -> a(t, i) }
        assertEquals(3, Breaking.cluster(items, keepAll = true).size)
    }
}
