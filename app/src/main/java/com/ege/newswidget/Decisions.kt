package com.ege.newswidget

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Version the legal decisions separately from app releases and never infer consent from sign-in. */
internal object Decisions {
    const val VERSION = "1.1"
    fun prefs(ctx: Context) = ctx.getSharedPreferences("legal", Context.MODE_PRIVATE)
    fun record(ctx: Context, name: String, granted: Boolean) {
        prefs(ctx).edit()
            .putString(name + "_version", VERSION)
            .putLong(name + "_time", System.currentTimeMillis())
            .putString(name + "_id", java.util.UUID.randomUUID().toString())
            .putBoolean(name, granted).apply()
    }
    fun value(ctx: Context, name: String): Boolean? {
        val data = prefs(ctx)
        return if (data.getString(name + "_version", null) == VERSION && data.contains(name))
            data.getBoolean(name, false) else null
    }
}

@Composable
internal fun AdPreferences(onDecided: () -> Unit = {}) {
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    var picked by remember { mutableStateOf(Decisions.value(context, "ads")) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.ad_privacy), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.ad_choice_info))
        LegalLink(Legal.ADS)
        LegalLink(Legal.NOTICE)
        if (picked != null) {
            Text(stringResource(if (picked == true) R.string.ad_choice_yes else R.string.ad_choice_no),
                style = MaterialTheme.typography.labelLarge)
        }
        for (choice in listOf(false, true)) {
            OutlinedButton(onClick = {
                Decisions.record(context, "ads", choice)
                Ads.personalised.value = !BuildConfig.DEBUG && choice
                picked = choice
                onDecided()
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (choice) R.string.ad_allow else R.string.ad_decline))
            }
        }
        if (activity != null && Ads.privacyOptionsRequired()) {
            TextButton(onClick = { Ads.showPrivacyOptions(activity) }) { Text(stringResource(R.string.google_privacy)) }
        }
    }
}

/** Preview builds show drafts for review. Only the Play variant collects acceptance. */
@Composable
internal fun EntryGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val subscribed by Premium.adFree.collectAsState()
    val smoke = remember { BuildConfig.DEBUG && java.io.File(ctx.noBackupFilesDir, "smoke-gate").isFile }
    val key = if (BuildConfig.DEBUG) "preview" else "terms"
    var terms by remember { mutableStateOf(smoke || Decisions.value(ctx, key) == true) }
    var ads by remember { mutableStateOf(smoke || Decisions.value(ctx, "ads") != null) }
    if (terms && (ads || subscribed)) {
        LaunchedEffect(activity, subscribed) {
            Ads.personalised.value = !BuildConfig.DEBUG && Decisions.value(ctx, "ads") == true
            if (!subscribed && activity != null) Ads.start(activity)
        }
        content()
        return
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            if (!terms) {
                Text(stringResource(if (BuildConfig.DEBUG) R.string.legal_draft else R.string.before_start))
                LegalLink(Legal.TERMS)
                LegalLink(Legal.PRIVACY)
                LegalLink(Legal.NOTICE)
                Button(onClick = {
                    Decisions.record(ctx, key, true)
                    terms = true
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (BuildConfig.DEBUG) R.string.test_continue else R.string.accept_terms)) }
                TextButton(onClick = { activity?.finish() }) { Text(stringResource(R.string.exit_app)) }
            } else AdPreferences { ads = true }
        }
    }
}
