package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class AlertAndSetupTest {
    private val now = 200000000L
    private val a = Article("Merkez Bankası politika faizini sabit tuttu", "a", "A", now)
    private val b = a.copy(link = "b", source = "B")
    private val s = AppSettings(singleBreaking = false)
    private fun find(settings: AppSettings, other: Article = b) =
        Breaking.candidates(listOf(a), listOf(other), emptyList(), settings, now)

    @Test fun fastAlertRequiresCoverageAndRespectsSensitivity() {
        assertEquals(2, find(s).single().size)
        assertTrue(find(s.copy(sensitivity = Sensitivity.LOW)).isEmpty())
        assertTrue(find(s, b.copy(source = "A.com.tr")).isEmpty())
        assertTrue(find(s, b.copy(time = now - 3600001L)).isEmpty())
        assertTrue(find(s, b.copy(time = now + 3600000L)).isEmpty())
    }

    @Test fun trackedNewsCannotBypassUserFilters() {
        assertTrue(find(s.copy(muted = listOf("A"))).isEmpty())
        val hidden = s.copy(mutedWords = listOf("faiz"))
        assertTrue(Breaking.candidates(listOf(a), emptyList(), listOf(a), hidden, now).isEmpty())
        assertEquals(a, Breaking.candidates(emptyList(), emptyList(), listOf(a), s, now).single().first())
    }

    @Test fun singleAlertsAreOptInPerSetting() {
        val urgent = a.copy(title = "Son dakika: " + a.title)
        assertTrue(Breaking.candidates(emptyList(), listOf(urgent), emptyList(), s, now).isEmpty())
        assertEquals(1, Breaking.candidates(emptyList(), listOf(urgent), emptyList(), s.copy(singleBreaking = true), now).size)
    }

    @Test fun countryFromHostNotPath() {
        assertEquals(Region.GERMANY, suggestedRegion("https://www.example.de/feed"))
        assertEquals(Region.UK, suggestedRegion("example.co.uk"))
        assertEquals(Region.TURKIYE, suggestedRegion("trthaber.com"))
        assertNull(suggestedRegion("unknown.example/page.fr"))
        assertEquals(Region.KKTC, suggestedRegion("example.ct.tr"))
    }

    @Test fun offlineIndexIsLocalAndSpecialistPreferencesPersist() {
        assertFalse(Account.canSync("downloaded_daily"))
        assertTrue(s.toggleOutlet("Webrazzi").copy(topics = listOf("TECHNOLOGY")).muted.contains("Webrazzi"))
        assertEquals("TURKIYE|s:gaming|tr", feedKey("s:gaming", Region.TURKIYE, s.tabs(), true))
    }
}
