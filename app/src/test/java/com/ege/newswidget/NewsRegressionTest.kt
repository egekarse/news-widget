package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class NewsRegressionTest {
    private val tabs = listOf(Region.TURKIYE, Region.WORLD)

    @Test fun translationPreservesNamesAndFigures() {
        val source = "UnitedHealthcare raises costs by 2.5% in 2026"
        assertTrue(Translate.preservesDetails(source, "2026 yılında UnitedHealthcare fiyatları %2,5 artırıyor"))
        assertFalse(Translate.preservesDetails(source, "2026 yılında BirleşikSağlık fiyatları %2,5 artırıyor"))
        assertFalse(Translate.preservesDetails(source, "UnitedHealthcare 2026 yılında fiyatları %25 artırıyor"))
        assertFalse(Translate.preservesDetails(source, "UnitedHealthcare 2026 yılında fiyatları 2,5 artırıyor"))
        assertTrue(Translate.preservesDetails("OpenAI: 1,200", "OpenAI 1.200"))
    }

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

    @Test fun registrationUsesOnlyKesitHostingLinks() {
        val host = "pulse-9353c.firebaseapp.com"
        assertTrue(Account.isRegistrationUrl("https://$host/__/auth/links?link=sample"))
        assertTrue(Account.isRegistrationUrl("https://$host/__/auth/action?mode=signIn"))
        assertFalse(Account.isRegistrationUrl("https://$host/__/auth/action"))
        assertFalse(Account.isRegistrationUrl("http://$host/__/auth/links?link=sample"))
        assertFalse(Account.isRegistrationUrl("https://$host.example.org/__/auth/links?link=sample"))
        assertFalse(Account.isRegistrationUrl("https://$host/other?link=sample"))
        assertFalse(Account.isRegistrationUrl("not a link"))
    }

    @Test fun onlyApprovedYazgiVoiceIsDownloaded() {
        assertEquals(listOf("voices/female-04.bin"), YazgiFiles.SUMS.keys.filter { it.startsWith("voices/") })
        assertEquals("female-04", YazgiVoice.DEFAULT)
        assertFalse(Account.canSync("speaker"))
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
