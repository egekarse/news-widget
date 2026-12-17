package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class NewsRegressionTest {
    private val tabs = listOf(Region.TURKIYE, Region.WORLD)

    @Test fun translatedBriefingUsesTranslatedArticles() {
        assertEquals("WORLD|TOP|tr", feedKey("TOP", Region.WORLD, tabs, true))
        assertEquals("WORLD|TOP", feedKey("TOP", Region.WORLD, tabs, false))
        assertEquals("TURKIYE|TOP", feedKey("TOP", Region.TURKIYE, tabs, true))
    }

    @Test fun personalBriefingFollowsCountriesRatherThanCurrentPage() {
        val key = feedKey(ForYou.ID, Region.WORLD, tabs, true)
        assertEquals(key, feedKey(ForYou.ID, Region.TURKIYE, tabs, true))
        assertNotEquals(key, feedKey(ForYou.ID, Region.WORLD, tabs.take(1), true))
        assertNotEquals(key, feedKey(ForYou.ID, Region.WORLD, tabs, false))
    }

    @Test fun syncKeepsReadingHistoryAndDeviceMarkersLocal() {
        listOf("read", "notified", "last_seen", "digest_seen").forEach { assertFalse(Account.canSync(it)) }
        assertTrue(Account.canSync("saved"))
    }

    @Test fun passwordPolicy() {
        assertFalse(Account.strong("abcdefgh"))
        assertFalse(Account.strong("12345678"))
        assertFalse(Account.strong("abc1234"))
        assertTrue(Account.strong("şifre123"))
    }

    @Test fun sportsFilterDistinguishesDistrictsAndPlayers() {
        fun hidden(title: String) = Classify.hidden(Article(title, "", "", 0), listOf("TOP"))
        assertTrue(hidden("Fenerbahçeli futbolcu sahaya döndü"))
        assertFalse(hidden("Beşiktaş Belediyesi yeni park açtı"))
        assertTrue(hidden("BEŞİKTAŞ yeni sezon formalarını tanıttı"))
        assertTrue(hidden("Beşiktaş Belediyesi basketbol maçı düzenledi"))
        assertFalse(hidden("Galatasaray Lisesi mezunları buluştu"))
    }
}
