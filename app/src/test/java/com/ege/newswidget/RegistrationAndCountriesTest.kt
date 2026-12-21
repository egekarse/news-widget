package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class RegistrationAndCountriesTest {
    @Test fun registrationNeedsTwoIndependentDeclarations() {
        for (terms in listOf(true, false)) for (adult in listOf(true, false)) {
            val r = runCatching { AccountAgreement.confirm(terms, adult, "tr") }
            assertEquals(terms && adult, r.isSuccess)
        }
        val first = AccountAgreement.confirm(true, true, "tr")
        val second = AccountAgreement.confirm(true, true, "en")
        assertNotEquals(first.id, second.id)
        assertEquals(AccountAgreement.TERMS, first.fields()["termsAccepted"])
        assertEquals(AccountAgreement.NOTICE, first.fields()["noticeOffered"])
        assertEquals(AccountAgreement.PRIVACY, first.fields()["privacyOffered"])
        assertEquals(true, first.fields()["adultDeclared"])
        assertEquals("tr", first.fields()["language"])
        assertFalse(first.fields().keys.any { it.contains("consent", true) })
    }

    @Test fun addRemoveAndReopenKeepSelectionAndNeverTouchAlerts() {
        val original = AppSettings(regions = listOf(Region.TURKIYE, Region.SPAIN), breakingRegions = listOf(Region.SPAIN))
        val changed = original.withFeedCountries(original.tabs().editFeedCountry(Region.FRANCE).editFeedCountry(Region.SPAIN))
        assertEquals(listOf(Region.TURKIYE, Region.FRANCE), changed.tabs())
        assertEquals(original.breakingRegions, changed.breakingRegions)
        assertEquals(original, original.withFeedCountries(emptyList()))
        assertEquals(original.tabs(), original.tabs().editFeedCountry(Region.WORLD))
        assertEquals(COUNTRIES - Region.SPAIN, COUNTRIES.editFeedCountry(Region.SPAIN))
    }

    @Test fun homeOnlyChangesWithExplicitReplacement() {
        val start = AppSettings()
        assertEquals(start.tabs(), start.tabs().editFeedCountry(start.home))
        val next = start.withFeedCountries(start.tabs().editFeedCountry(start.home, Region.SPAIN))
        assertEquals(Region.SPAIN, next.home)
        assertEquals(listOf(Region.SPAIN), next.tabs())
        val tabs = listOf(Region.SPAIN, Region.FRANCE, Region.USA)
        assertEquals(listOf(Region.USA, Region.FRANCE), tabs.editFeedCountry(Region.SPAIN, Region.USA))
    }
}
