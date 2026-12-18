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
 * Ad-free Pulse: one Google Play subscription with two base plans, monthly and yearly (the yearly priced as ten
 * months). Prices are set in Play Console. Works only when Pulse is installed from Google Play.
 */
object Premium {
    const val PRODUCT = "pulse_ad_free"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"

    val status = MutableStateFlow(0)
    val adFree = MutableStateFlow(false)
    /** The two plans as Play offers them, with their local prices; empty when Play has no such product. */
    val plans = MutableStateFlow<Map<String, Pair<String, String>>>(emptyMap())   // base plan -> (offer token, price)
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
                        status.value = if (purchases.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING })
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
                status.value = 0
                refresh(context)
                loadPlans()
            }
            override fun onBillingServiceDisconnected() {
                plans.value = emptyMap()
                client = null
                status.value = R.string.plan_error
            }
        })
    }

    /** What the user owns now, from Play. */
    fun restore(context: Context) {
        if (client?.isReady != true) { start(context); return }
        status.value = R.string.plan_loading
        loadPlans()
        refresh(context.applicationContext, true)
    }

    fun refresh(context: Context, report: Boolean = false) {
        if (client?.isReady != true) return
        client?.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, list ->
            if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                handle(context.applicationContext, list, replace = true)
                if (report) status.value = when {
                    list.any { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED } -> 0
                    list.any { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PENDING } -> R.string.plan_pending
                    else -> R.string.plan_none
                }
            } else if (report) status.value = R.string.plan_error
        }
    }

    private fun loadPlans() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()),
        ).build()
        client?.queryProductDetailsAsync(params) { r, result ->
            if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val d = result.productDetailsList.firstOrNull() ?: return@queryProductDetailsAsync
            details = d
            plans.value = d.subscriptionOfferDetails.orEmpty()
                .filter { it.offerId == null && it.basePlanId in setOf(MONTHLY, YEARLY) && !it.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice.isNullOrBlank() }      // the base plans themselves
                .associate { o -> o.basePlanId to (o.offerToken to (o.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice ?: "")) }
        }
    }

    fun buy(activity: Activity, basePlan: String) {
        val d = details ?: return
        val token = plans.value[basePlan]?.first ?: return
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
