package com.ege.newswidget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Play owns updates. No installer code or APK provider is linked into this variant. */
@Suppress("UNUSED_PARAMETER")
internal object Distribution {
    fun batterySettings(packageName: String) = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    fun pause() = Unit
    fun resume(activity: MainActivity) = Unit
    fun open(activity: MainActivity, intent: Intent?) = Unit
    fun test(activity: MainActivity) = Unit
    @Composable fun Startup(s: AppSettings, canShow: Boolean) = Unit
    @Composable fun Prompt(s: AppSettings) = Unit
    @Composable fun Version() = Hint(stringResource(R.string.version, BuildConfig.VERSION_CODE))
}
