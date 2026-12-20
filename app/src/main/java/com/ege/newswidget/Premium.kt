package com.ege.newswidget

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Ad-free Kesit: one Google Play subscription with two base plans, monthly and yearly (the yearly priced as ten
 * months). Prices are set in Play Console. Works only when Kesit is installed from Google Play.
 */
object Premium {
    const val PRODUCT = "pulse_ad_free"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"

    val status = MutableStateFlow(0)
    val adFree = MutableStateFlow(false)
    val loadingPlans = MutableStateFlow(false)
    /** The two plans as Play offers them, with their local prices; empty when Play has no such product. */
    val plans = MutableStateFlow<Map<String, PlanPrice>>(emptyMap())
    private var details: ProductDetails? = null
    private var client: BillingClient? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun start(owner: Context) {
        val context = owner.applicationContext
        val prefs = context.getSharedPreferences("premium", Context.MODE_PRIVATE)
        adFree.value = prefs.getBoolean("ad_free", false)
        if (client != null) return
        status.value = R.string.plan_loading
        val c = BillingClient.newBuilder(context.applicationContext)
            .setListener { result, purchases ->
                when (result.responseCode) {
                    BillingClient.BillingResponseCode.OK -> {
                        status.value = if (purchases.orEmpty().any { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PENDING })
                            R.string.plan_pending else 0
                        handle(context, purchases.orEmpty())
                    }
                    BillingClient.BillingResponseCode.USER_CANCELED -> status.value = 0
                    else -> status.value = R.string.plan_error
                }
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    status.value = R.string.plan_error
                    client = null
                    return
                }
                loadPlans()
                refresh(context)
            }
            override fun onBillingServiceDisconnected() {
                if (client !== c) return
                loadingPlans.value = false
                details = null
                plans.value = emptyMap()
                client = null
                status.value = R.string.plan_error
            }
        })
    }

    /** What the user owns now, from Play. */
    fun restore(context: Context) = checkPlans(context, reportOwnership = true)

    /** Checking availability never launches billing or treats a missing purchase as a restore request. */
    fun checkPlans(context: Context, reportOwnership: Boolean = false) {
        if (client?.isReady != true) { start(context); return }
        if (loadingPlans.value || status.value == R.string.plan_pending) return
        status.value = R.string.plan_loading
        loadPlans()
        refresh(context.applicationContext, reportOwnership)
    }

    fun refresh(context: Context, report: Boolean = false) {
        val connection = client?.takeIf { it.isReady } ?: return
        connection.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, list ->
            if (connection !== client) return@queryPurchasesAsync
            if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                handle(context.applicationContext, list, replace = true)
                status.value = when {
                    list.any { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED } -> 0
                    list.any { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PENDING } -> R.string.plan_pending
                    report -> R.string.plan_none
                    else -> 0
                }
            } else if (status.value != R.string.plan_pending) status.value = R.string.plan_error
        }
    }

    private fun loadPlans() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()),
        ).build()
        val connection = client ?: return
        loadingPlans.value = true
        connection.queryProductDetailsAsync(params) { r, result ->
            if (connection !== client) return@queryProductDetailsAsync
            val d = result.productDetailsList.firstOrNull { it.productId == PRODUCT }
                ?.takeIf { r.responseCode == BillingClient.BillingResponseCode.OK }
            details = d
            plans.value = d?.subscriptionOfferDetails.orEmpty().mapNotNull { offer ->
                // The button describes one regular payment, never a trial or an instalment.
                if (offer.offerId != null || offer.installmentPlanDetails != null) return@mapNotNull null
                val phase = offer.pricingPhases.pricingPhaseList.singleOrNull() ?: return@mapNotNull null
                if (phase.recurrenceMode != ProductDetails.RecurrenceMode.INFINITE_RECURRING ||
                    !matchesPlan(offer.basePlanId, phase.billingPeriod, phase.formattedPrice)) return@mapNotNull null
                offer.basePlanId to PlanPrice(offer.offerToken, phase.formattedPrice,
                    phase.priceAmountMicros, phase.priceCurrencyCode)
            }.toMap()
            loadingPlans.value = false
        }
    }

    fun buy(activity: Activity, basePlan: String, displayedOffer: PlanPrice) {
        if (adFree.value || loadingPlans.value || status.value !in listOf(0, R.string.plan_none)) return
        val d = details
        val token = plans.value[basePlan]?.takeIf { it == displayedOffer }?.token?.takeIf { it.isNotBlank() }
        if (d == null || token == null) {
            status.value = R.string.plan_error
            return
        }
        val result = client?.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder().setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(token).build()),
            ).build(),
        )
        if (result?.responseCode != BillingClient.BillingResponseCode.OK) status.value = R.string.plan_error
    }

    private fun handle(context: Context, purchases: List<Purchase>, replace: Boolean = false) {
        val owned = purchases.filter { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        owned.filter { !it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
        val now = if (replace) owned.isNotEmpty() else adFree.value || owned.isNotEmpty()
        scope.launch {
            adFree.value = now
            context.getSharedPreferences("premium", Context.MODE_PRIVATE).edit().putBoolean("ad_free", now).apply()
        }
    }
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
