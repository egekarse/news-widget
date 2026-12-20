package com.ege.newswidget

internal object Premium {
    const val PRODUCT = "pulse_ad_free"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"
}

internal fun matchesPlan(id: String, period: String, price: String) = price.isNotBlank() && when (id) {
    Premium.MONTHLY -> period == "P1M"
    Premium.YEARLY -> period == "P1Y" || period == "P12M"
    else -> false
}

data class PlanPrice(val token: String, val label: String, val micros: Long, val currency: String)

/** Only a current Play offer for the exact selected period can reach the consent step. */
internal fun checkoutBlock(status: Int, loading: Boolean, offer: PlanPrice?): Int = when {
    status == R.string.plan_pending -> R.string.plan_pending
    loading || status == R.string.plan_loading -> R.string.plan_loading
    status != 0 && status != R.string.plan_none -> status
    offer == null || offer.token.isBlank() -> R.string.ad_free_unavailable
    else -> 0
}

// Indicative Turkish pricing for the sideloaded edition only. Never passed to BillingClient.
internal val plannedPrices = mapOf(
    Premium.MONTHLY to PlanPrice("", "₺29,99", 29_990_000L, "TRY"),
    Premium.YEARLY to PlanPrice("", "₺299,90", 299_900_000L, "TRY"),
)

internal fun tenMonthPrice(plans: Map<String, PlanPrice>): Boolean {
    val month = plans[Premium.MONTHLY] ?: return false
    val year = plans[Premium.YEARLY] ?: return false
    return month.currency.isNotBlank() && month.currency == year.currency &&
        month.micros in 1L..(Long.MAX_VALUE / 10) && year.micros == 10L * month.micros
}
