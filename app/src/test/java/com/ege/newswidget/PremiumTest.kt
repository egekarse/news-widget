package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumTest {
    @Test fun checkoutRequiresALiveOfferAndNoPendingPurchase() {
        val offer = PlanPrice("live", "₺29,99", 29_990_000, "TRY")
        assertEquals(0, checkoutBlock(0, false, offer))
        assertEquals(0, checkoutBlock(R.string.plan_none, false, offer))
        assertEquals(R.string.plan_pending, checkoutBlock(R.string.plan_pending, true, offer))
        assertEquals(R.string.plan_loading, checkoutBlock(0, true, offer))
        assertEquals(R.string.plan_error, checkoutBlock(R.string.plan_error, false, offer))
        assertEquals(R.string.ad_free_unavailable, checkoutBlock(0, false, null))
        plannedPrices.values.forEach {
            assertEquals(R.string.ad_free_unavailable, checkoutBlock(0, false, it))
        }
    }

    @Test fun savingsRequireMatchingCurrenciesAndAnExactPriceRatio() {
        val price = PlanPrice("token", "₺29,99", 29_990_000, "TRY")
        val annual = price.copy(micros = price.micros * 10)
        fun saving(year: PlanPrice) = tenMonthPrice(mapOf("monthly" to price, "yearly" to year))
        assertTrue(saving(annual))
        assertFalse(saving(annual.copy(currency = "USD")))
        assertFalse(saving(annual.copy(micros = annual.micros + 1)))
        assertFalse(tenMonthPrice(mapOf("yearly" to annual)))
    }

    @Test fun displayOnlyPricesMatchingTheActualPlayBillingPeriod() {
        assertTrue(matchesPlan(Premium.MONTHLY, "P1M", "₺29,99"))
        assertTrue(matchesPlan(Premium.YEARLY, "P1Y", "€9.99"))
        assertTrue(matchesPlan(Premium.YEARLY, "P12M", "299,90 TL"))
        assertFalse(matchesPlan(Premium.YEARLY, "P1M", "₺29,99"))
        assertFalse(matchesPlan(Premium.MONTHLY, "P1Y", "299,90 TL"))
        assertFalse(matchesPlan(Premium.MONTHLY, "P1M", " "))
        assertFalse(matchesPlan("unknown", "P1M", "₺29,99"))
    }
}
