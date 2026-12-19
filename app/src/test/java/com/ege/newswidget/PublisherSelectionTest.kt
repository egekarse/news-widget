package com.ege.newswidget

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PublisherSelectionTest {
    private val now = 500_000_000L
    private val story = Article("Made in EU görüşmeleri askıya alındı", "a", "DHA", now)

    @Test fun localCatalogAndSavedChoices() {
        assertEquals(listOf("s:aviation", "SPORTS"), topicsOf("s:space\ns:aviation\ns:agriculture\nSPORTS"))
        assertEquals(listOf("TOP"), topicsOf("s:agriculture"))
        val all = TRADE_FEEDS.values.flatten()
        assertFalse(all.any { it.name in setOf("PC Gamer", "GamesRadar+", "NASA", "Space.com", "TechCrunch") })
        assertTrue(TRADE_FEEDS.getValue("s:gaming").any { it.name == "Oyungezer" })
        assertTrue(localHeadline("s:gaming", story.copy(title = "Lords of the Fallen 2’nin yeni savaş sistemi tanıtıldı")))
        assertFalse(localHeadline("s:gaming", story.copy(title = "How to find the best games this week")))
        assertFalse(localHeadline("s:economy", story.copy(title = "Van’da deprem oldu", source = "Borsa Gündem")))
        assertTrue(localHeadline("BUSINESS", story.copy(title = "İhracat geçen yıla göre arttı", source = "Dünya")))
        assertFalse(localHeadline("s:politics", story.copy(title = "Mahallede asfalt çalışmaları başladı")))
        assertTrue(localHeadline("s:politics", story.copy(title = "Teklif TBMM Genel Kurulunda kabul edildi")))
    }

    @Test fun googleFeedsMustMatchTheSourceHost() {
        val feed = TRADE_FEEDS.getValue("s:gaming").first { it.name == "Webtekno" }
        assertEquals("webtekno.com", feed.siteScope())
        val scope = feed.siteScope()!!
        assertTrue(story.copy(site = "https://www.webtekno.com").fromSite(scope))
        assertFalse(story.copy(site = "https://otherwebtekno.com").fromSite(scope))
        assertFalse(story.copy(site = "https://webtekno.com.example.org").fromSite(scope))
        assertFalse(story.fromSite(scope))
    }

    @Test fun samplingRotatesWithoutDroppingFavouritesOrFetchingMutedPublishers() {
        val feeds = (1..10).map { Publisher("p$it", "https://$it.test/") }
        fun pick(at: Long) = TopicSample(listOf("p1"), listOf("p9", "p1"), at).select(feeds)
        assertEquals(4, pick(0).distinct().size)
        assertTrue(feeds[8] in pick(0))
        assertFalse(feeds[0] in pick(0))
        assertNotEquals(pick(0), pick(1_800_000L))
        assertEquals(feeds.drop(1).toSet(), (0..9).flatMap { pick(it * 1_800_000L) }.toSet())
    }

    @Test fun normalizeOnlyKnownMalformedHeaders() {
        val ns = "xmlns:media=\"http://search.yahoo.com/mrss/\""
        assertEquals("<rss $ns>", normalizeFeedXml("<rss $ns $ns>"))
        assertEquals("Fast Company Türkiye", normalizeFeedXml("Fast Company T&uuml;rkiye"))
        assertEquals("regular &amp; &nbsp;", normalizeFeedXml("regular &amp; &nbsp;"))
    }

    @Test fun confirmedDecisionsCanBreakBeforeGoogleListsThem() = runBlocking {
        val settings = AppSettings(singleBreaking = false)
        val alias = story.copy(source = "Demirören Haber Ajansı", link = "b")
        val second = story.copy(source = "TRT Haber", link = "c")
        fun alerts(other: Article) = Breaking.candidates(emptyList(), listOf(story, other), emptyList(), settings, now)
        assertTrue(alerts(alias).isEmpty())
        assertEquals(1, alerts(second).size)
        assertEquals(1, Gundem.sourceCount(listOf(story.copy(source = "AA"), alias.copy(source = "Anadolu Ajansı"))))
        val first = story.copy(title = "Made in EU görüşmeleri Ankara'da sürüyor")
        assertEquals(second to second.title, Breaking.alertLine(listOf(first, second), Region.TURKIYE))
        assertFalse(Gundem.publicOutcome("Deprem tatbikatı 15.30 saatinde başladı"))
        assertTrue(Gundem.publicOutcome("Van'da 5.7 büyüklüğünde deprem"))
        assertFalse(Gundem.filler("Valilik duyurdu, okullar tatil edildi"))
        assertTrue(Gundem.filler("Yarın okullar tatil mi?"))
    }
}
