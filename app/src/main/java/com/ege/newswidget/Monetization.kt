package com.ege.newswidget

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue

/** Implemented only in the optional store edition. No ad or billing types cross this boundary. */
internal interface Monetization {
    /** Sells the ad-free subscription (store edition); the ads edition doesn't. */
    val sellsPlans: Boolean
    /** Places ads inside long articles (store edition only; Gözet's ads edition keeps the reader free of ads). */
    val readerAds: Boolean
    fun start(context: Context)
    fun refresh(context: Context)
    fun startAds(activity: Activity, personalised: Boolean)
    fun personalise(allowed: Boolean)
    fun openSubscriptions(context: Context): Boolean
    @Composable fun subscribed(): Boolean
    @Composable fun privacyOptions(activity: Activity)
    @Composable fun provideAds(active: Boolean): ProvidedValue<*>
    @Composable fun FeedAd()
    @Composable fun ReaderAd(article: Article)
    @Composable fun Plans()
    @Composable fun ManagePlan()
}

@Composable
internal fun isSubscribed() = monetization?.subscribed() ?: false

internal const val AD_INTERVAL = 7
internal fun hasFeedAd(index: Int) = monetization != null && (index + 1) % AD_INTERVAL == 0
