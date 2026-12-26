package com.ege.newswidget

import android.app.Activity
import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.MutableStateFlow

/** Gözet's ads edition: feed ads only, no subscription, no Play Billing, nothing in the reader. */
internal val adFreeFlow = MutableStateFlow(false)
internal const val sellsAdFree = false

internal val monetization: Monetization? = object : Monetization {
    override val sellsPlans = false
    override val readerAds = false
    override fun start(context: Context) = Unit
    override fun refresh(context: Context) = Unit
    override fun startAds(activity: Activity, personalised: Boolean) {
        personalise(personalised)
        Ads.start(activity)
    }
    override fun personalise(allowed: Boolean) { Ads.personalised.value = allowed }
    override fun openSubscriptions(context: Context) = false
    @Composable override fun subscribed() = false
    @Composable override fun privacyOptions(activity: Activity) {
        if (Ads.privacyRequired.collectAsState().value) {
            TextButton(onClick = { Ads.showPrivacyOptions(activity) }) { Text(stringResource(R.string.google_privacy)) }
        }
    }
    @Composable override fun provideAds(active: Boolean) = provideNativeAds(active)
    @Composable override fun FeedAd() = NativeAdSlot(footerAlignment = Alignment.CenterHorizontally)
    @Composable override fun ReaderAd(article: Article) = Unit
    @Composable override fun Plans() = Unit
    @Composable override fun ManagePlan() = Unit
}
