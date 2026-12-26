package com.ege.newswidget

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

internal val adFreeFlow get() = PlayBilling.adFree
internal const val sellsAdFree = true

internal val monetization: Monetization? = object : Monetization {
    override val sellsPlans = true
    override val readerAds = true
    override fun start(context: Context) = PlayBilling.start(context)
    override fun refresh(context: Context) = PlayBilling.refresh(context)
    override fun startAds(activity: Activity, personalised: Boolean) {
        personalise(personalised)
        Ads.start(activity)
    }
    override fun personalise(allowed: Boolean) { Ads.personalised.value = allowed }
    override fun openSubscriptions(context: Context) = com.ege.newswidget.openSubscriptions(context)
    @Composable override fun subscribed() = PlayBilling.adFree.collectAsState().value
    @Composable override fun privacyOptions(activity: Activity) {
        if (Ads.privacyRequired.collectAsState().value) {
            TextButton(onClick = { Ads.showPrivacyOptions(activity) }) { Text(stringResource(R.string.google_privacy)) }
        }
    }
    @Composable override fun provideAds(active: Boolean) = provideNativeAds(active)
    @Composable override fun FeedAd() = NativeAdSlot(footerAlignment = Alignment.CenterHorizontally)
    @Composable override fun Plans() = AdFreeSection()
    @Composable override fun ManagePlan() = SubscriptionManagement()
    @Composable
    override fun ReaderAd(article: Article) {
        // Exercise the footer without a live ad or a click on a creative in the emulator.
        if (BuildConfig.DEBUG && article.link == "https://example.org/summary" && article.content.isNotEmpty()) {
            AdCard(footerAlignment = Alignment.End) {
                Text(stringResource(R.string.ad_label), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.labelMedium)
            }
        } else NativeAdSlot(footerAlignment = Alignment.End)
    }
}
