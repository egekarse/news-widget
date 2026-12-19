package com.ege.newswidget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumTest {
    @Test fun displayOnlyPricesMatchingTheActualPlayBillingPeriod() {
        assertTrue(matchesPlan(Premium.MONTHLY, "P1M", "₺19,90"))
        assertTrue(matchesPlan(Premium.YEARLY, "P1Y", "€9.99"))
        assertTrue(matchesPlan(Premium.YEARLY, "P12M", "199 TL"))
        assertFalse(matchesPlan(Premium.YEARLY, "P1M", "₺19,90"))
        assertFalse(matchesPlan(Premium.MONTHLY, "P1Y", "199 TL"))
        assertFalse(matchesPlan(Premium.MONTHLY, "P1M", " "))
        assertFalse(matchesPlan("unknown", "P1M", "₺19,90"))
    }
}
