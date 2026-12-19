package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class OutletTest {
    @Test fun directoryContainsTradeAndCustomOutletsOnlyOnce() {
        val local = Publisher("Test", "https://example.org/feed")
        val tr = outletDirectory(Region.TURKIYE, mapOf(Region.TURKIYE to listOf(local)))
        assertTrue(tr.contains(local))
        assertTrue(tr.any { it.name == "TRT Haber" })
        assertTrue(tr.any { it.name == "AirportHaber" })
        assertEquals(tr.size, tr.distinctBy { it.name }.size)
        assertEquals("sozcu", outletQuery("Sözcü"))
        assertEquals("isbankasi", outletQuery("İş Bankası"))
        assertFalse(outletDirectory(Region.UK, emptyMap()).contains(local))
    }

    @Test fun findTheSelectedEditionAndItsSections() {
        val news = Article("Item", "https://news.google.com/rss/articles/01", "TRT Haber", 0, site = "https://www.trthaber.com")
        val source = news.outlet("search|TURKIYE|1d|item", Region.USA)
        assertEquals("trthaber.com", source.host)
        assertEquals(Region.TURKIYE, source.region)
        val feeds = source.feeds(emptyMap())
        assertTrue(feeds.size >= 2)
        assertEquals(feeds.size, feeds.distinctBy { it.url }.size)
        assertTrue(feeds.all { it.name == news.source })
        assertTrue(source.matches(news.copy(site = "https://m.trthaber.com")))
        assertFalse(source.matches(news.copy(site = "https://othertrthaber.com")))
        assertFalse(source.matches(news.copy(site = "https://trthaber.com.example.org")))
        assertTrue(news.copy(site = "").outletHost().isEmpty())
    }

    @Test fun regionalAndCustomFeedsRemainDistinct() {
        val special = Publisher("Local", "https://example.org/feed")
        val target = Outlet("Local", "example.org", Region.UK)
        assertEquals(listOf(special), target.feeds(mapOf(Region.UK to listOf(special))))
        assertTrue(target.feeds(emptyMap()).isEmpty())
        val bbc = Outlet("BBC News", "bbc.com", Region.UK)
        assertTrue(bbc.feeds(emptyMap()).any { "/uk/" in it.url })
        assertFalse(bbc.feeds(emptyMap()).any { "/world/" in it.url })
    }
}
