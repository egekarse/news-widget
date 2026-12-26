package com.ege.newswidget

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ads: native ads in a card of their own, marked "Reklam", after every 7th story in news lists. Gözet's ads edition shows
 * none in the reader, the widget, notifications or the player, and no full-screen ads (the store edition with a
 * subscription may also place them in long articles). Google's consent form comes first where the law asks for it,
 * and the person's KVKK choice decides personalisation; without it the ads aren't personalised. Nothing of the ads SDK
 * starts before both. Every build uses Google's test units unless the real-ads switch is on (app/build.gradle.kts).
 */
object Ads {
    const val NATIVE_UNIT = BuildConfig.ADMOB_NATIVE_UNIT
    /** Lists show an ad after every this many stories. */

    val personalised = MutableStateFlow(false)
    val ready = MutableStateFlow(false)
    internal val consentRevision = MutableStateFlow(0)
    private val started = AtomicBoolean(false)
    private var consent: ConsentInformation? = null

    /** Asks for consent where needed, then starts the ads SDK. Called when the main screen opens. */
    fun start(activity: Activity) {
        android.util.Log.i("GozetAds", "consent check")
        val info = UserMessagingPlatform.getConsentInformation(activity).also { consent = it }
        info.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            privacyRequired.value = privacyOptionsRequired()
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                privacyRequired.value = privacyOptionsRequired()
                if (info.canRequestAds()) initialize(activity)
            }
        }, { _ -> if (info.canRequestAds()) initialize(activity) })
        if (info.canRequestAds()) initialize(activity)
    }

    private fun initialize(context: Context) {
        if (started.getAndSet(true)) return
        // Tests read this line to see that the SDK starts only after both consent steps.
        android.util.Log.i("GozetAds", "initialize personalised=${personalised.value}")
        CoroutineScope(Dispatchers.IO).launch {
            MobileAds.initialize(context.applicationContext) { ready.value = true }
        }
    }

    /** The privacy choices form, for the settings entry; only where the law asks for one. */
    /**
     * Whether Google asks for a privacy options entry here (Europe, some US states). In Türkiye it doesn't, and the
     * "Google reklam seçenekleri" row stays hidden, since it would open nothing. Known after the consent check.
     */
    val privacyRequired = MutableStateFlow(false)

    fun privacyOptionsRequired() =
        consent?.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) = UserMessagingPlatform.showPrivacyOptionsForm(activity) { consentRevision.value++ }

    fun shows(): Boolean = ready.value && !adFreeFlow.value && consent?.canRequestAds() == true
}

private val LocalAdBuffer = androidx.compose.runtime.compositionLocalOf<AdBuffer<NativeAd>?> { null }

private fun loadNextAd(context: Context, personalised: Boolean, done: (NativeAd?) -> Unit) {
    if (!Ads.shows() || Ads.personalised.value != personalised) return done(null)
    AdLoader.Builder(context, Ads.NATIVE_UNIT)
        .forNativeAd { ad ->
            if (Ads.shows() && Ads.personalised.value == personalised) done(ad)
            else { ad.destroy(); done(null) }
        }
        .withAdListener(object : AdListener() { override fun onAdFailedToLoad(e: LoadAdError) = done(null) })
        .withNativeAdOptions(NativeAdOptions.Builder().setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT).build())
        .build()
        .loadAd(AdRequest.Builder().apply {
            if (!personalised || testDistribution) {
                val options = android.os.Bundle().apply { putString("npa", "1") }
                addNetworkExtrasBundle(com.google.ads.mediation.admob.AdMobAdapter::class.java, options)
            }
        }.build())
}

/** Share one spare across pager tabs, feeds and reader. Never wait for an ad to render the news. */
@Composable
internal fun provideNativeAds(active: Boolean): androidx.compose.runtime.ProvidedValue<AdBuffer<NativeAd>?> {
    val context = LocalContext.current
    val ready by Ads.ready.collectAsState()
    val adFree by adFreeFlow.collectAsState()
    val personalised by Ads.personalised.collectAsState()
    val revision by Ads.consentRevision.collectAsState()
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val buffer = remember(context, ready, adFree, personalised, revision) {
        if (!ready || adFree) null else AdBuffer(
            now = android.os.SystemClock::elapsedRealtime, destroy = NativeAd::destroy,
            request = { done -> loadNextAd(context, personalised, done) },
        )
    }
    DisposableEffect(buffer) { onDispose { buffer?.close() } }
    DisposableEffect(buffer, active, owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (active && event == androidx.lifecycle.Lifecycle.Event.ON_START) buffer?.warm()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return LocalAdBuffer provides buffer
}

// Binding is synchronous and final for the lifetime of this row. A late ad goes to the next row.
private class AdPlacement(val owner: AdBuffer<NativeAd>?) : androidx.compose.runtime.RememberObserver {
    val ad = owner?.take()
    override fun onRemembered() = Unit
    override fun onForgotten() { ad?.destroy() }
    override fun onAbandoned() { ad?.destroy() }
}

@Composable
fun NativeAdSlot(footerAlignment: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val buffer = LocalAdBuffer.current
    val placement = remember { AdPlacement(buffer) }
    androidx.compose.runtime.LaunchedEffect(buffer) {
        // Skip transient precompositions during a fling and refill off the binding frame.
        androidx.compose.runtime.withFrameNanos { }
        buffer?.warm()
    }
    if (placement.owner !== buffer || !Ads.shows()) return
    val n = placement.ad ?: return
    val fg = MaterialTheme.colorScheme.onSurface.toArgb()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val onAccent = MaterialTheme.colorScheme.onPrimary.toArgb()
    val label = context.getString(R.string.ad_label)
    AdCard(footerAlignment, modifier) {
        // AndroidView's factory runs only once. Rebuild the view, not the ad request,
        // when Aa switches between a light page and a dark one.
        androidx.compose.runtime.key(fg, muted, accent, onAccent, label) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx -> adView(ctx, fg, muted, accent, onAccent, label) },
                update = { v -> bind(v, n) },
                onRelease = { it.destroy() },
            )
        }
    }
}

/** One visual card. Only the creative belongs to AdMob; in the store edition a footer opens Gözet's own plans. */
@Composable
internal fun AdCard(
    footerAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
    creative: @Composable () -> Unit,
) {
    val showPlans = LocalShowPlans.current
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        .background(colors.surfaceContainerLow, RoundedCornerShape(16.dp))) {
        creative()
        // Only the store edition sells an ad-free plan; the ads edition has no footer.
        if (sellsAdFree) {
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = colors.outlineVariant)
            TextButton(onClick = showPlans, modifier = Modifier.align(footerAlignment).padding(horizontal = 6.dp)) {
                Text(stringResource(R.string.remove_ads), style = MaterialTheme.typography.labelLarge, color = colors.secondary)
            }
        }
    }
}

private fun Context.dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

// Compact, close to a story row (Ege, Dec 27: "Küçült"): text on the left, the media at 120 x 120 dp on the right, the
// smallest Google allows for a media view (native ads guidelines, support.google.com/admob/answer/6329638). The headline
// keeps three lines so its first 25 characters are never cut, and the "Reklam" badge is well over 15 px.
private fun adView(ctx: Context, fg: Int, muted: Int, accent: Int, onAccent: Int, label: String): NativeAdView {
    val root = NativeAdView(ctx)
    val row = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(12), ctx.dp(12))
    }
    val col = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = ctx.dp(12) }
    }
    val top = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val badge = TextView(ctx).apply {
        text = label; setTextColor(onAccent); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
        setPadding(ctx.dp(6), ctx.dp(1), ctx.dp(6), ctx.dp(1))
        background = GradientDrawable().apply { setColor(accent); cornerRadius = ctx.dp(4).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ctx.dp(6) }
    }
    val icon = ImageView(ctx).apply { layoutParams = LinearLayout.LayoutParams(ctx.dp(16), ctx.dp(16)).apply { marginEnd = ctx.dp(5) }; clipToOutline = true }
    val advertiser = TextView(ctx).apply { setTextColor(muted); textSize = 11f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    top.addView(badge); top.addView(icon); top.addView(advertiser)
    val headline = TextView(ctx).apply {
        setTextColor(fg); textSize = 15f; typeface = Typeface.DEFAULT_BOLD; maxLines = 3
        ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, ctx.dp(6), 0, 0)
    }
    val body = TextView(ctx).apply { setTextColor(muted); textSize = 12f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, ctx.dp(2), 0, 0) }
    val cta = Button(ctx).apply {
        setTextColor(onAccent); isAllCaps = false; textSize = 12f; minHeight = 0; minimumHeight = 0
        setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
        background = GradientDrawable().apply { setColor(accent); cornerRadius = ctx.dp(14).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-2, ctx.dp(28)).apply { topMargin = ctx.dp(8) }
    }
    col.addView(top); col.addView(headline); col.addView(body); col.addView(cta)
    val media = MediaView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ctx.dp(120), ctx.dp(120))
        setImageScaleType(ImageView.ScaleType.CENTER_CROP)
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, ctx.dp(10).toFloat())
        }
    }
    row.addView(col); row.addView(media)
    root.addView(row)
    root.headlineView = headline; root.bodyView = body; root.callToActionView = cta; root.iconView = icon
    root.advertiserView = advertiser; root.mediaView = media
    return root
}

private fun bind(v: NativeAdView, n: NativeAd) {
    (v.headlineView as TextView).text = n.headline
    (v.bodyView as TextView).apply { text = n.body; visibility = if (n.body.isNullOrBlank()) View.GONE else View.VISIBLE }
    (v.callToActionView as Button).apply { text = n.callToAction; visibility = if (n.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE }
    (v.advertiserView as TextView).text = n.advertiser ?: n.store ?: ""
    (v.iconView as ImageView).apply { setImageDrawable(n.icon?.drawable); visibility = if (n.icon == null) View.GONE else View.VISIBLE }
    // An ad without media takes no empty space.
    v.mediaView?.apply { mediaContent = n.mediaContent; visibility = if (n.mediaContent == null) View.GONE else View.VISIBLE }
    v.setNativeAd(n)
}
