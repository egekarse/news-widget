package com.ege.newswidget

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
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
    // Keep the existing ad decision when only the account terms change.
    private fun version(key: String) = if (key == "ads" || key == "preview_ads") "1.2" else "1.3"
    fun prefs(ctx: Context) = ctx.getSharedPreferences("legal", Context.MODE_PRIVATE)
    fun record(ctx: Context, name: String, granted: Boolean) {
        prefs(ctx).edit()
            .putString(name + "_version", version(name))
            .putLong(name + "_time", System.currentTimeMillis())
            .putString(name + "_id", java.util.UUID.randomUUID().toString())
            .putBoolean(name, granted).apply()
    }
    fun value(ctx: Context, name: String): Boolean? {
        val data = prefs(ctx)
        return if (data.getString(name + "_version", null) == version(name) && data.contains(name))
            data.getBoolean(name, false) else null
    }
}

internal val testDistribution get() = BuildConfig.BUILD_TYPE != "release"
private val adKey get() = if (testDistribution) "preview_ads" else "ads"

@Composable
private fun AdChoice(allowed: Boolean, change: (Boolean) -> Unit) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.ad_personal)
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { showDetails = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text(label, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary,
                textDecoration = TextDecoration.Underline)
        }
        Box(Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }
            .toggleable(allowed, role = Role.Switch) { if (it) showDetails = true else change(false) },
            contentAlignment = Alignment.Center) {
            KesitSwitch(allowed)
        }
    }
    if (showDetails) {
        LegalDialog(Legal.ADS, onClose = { showDetails = false },
            onConsent = if (allowed) null else ({
                showDetails = false
                change(true)
            }))
    }
}

@Composable
internal fun AdPreferences() {
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    var picked by remember { mutableStateOf(Decisions.value(context, adKey) == true) }
    AdChoice(picked) { choice ->
        Decisions.record(context, adKey, choice)
        Ads.personalised.value = !testDistribution && choice
        picked = choice
    }
    if (activity != null && Ads.privacyOptionsRequired()) {
        TextButton(onClick = { Ads.showPrivacyOptions(activity) }) { Text(stringResource(R.string.google_privacy)) }
    }
}

/** Preview acknowledgements never count as a Play agreement or ad consent. */
@Composable
internal fun EntryGate(onboarded: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val subscribed by Premium.adFree.collectAsState()
    val smoke = remember { BuildConfig.DEBUG && java.io.File(ctx.noBackupFilesDir, "smoke-gate").isFile }
    val key = if (testDistribution) "preview_v3" else "terms"
    var terms by remember { mutableStateOf(smoke || Decisions.value(ctx, key) == true) }
    var ads by remember { mutableStateOf(smoke || Decisions.value(ctx, adKey) != null) }
    val user by Account.user.collectAsState()
    var account by rememberSaveable { mutableStateOf(false) }
    val registrationLink by Account.registrationLink.collectAsState()
    LaunchedEffect(registrationLink) {
        if (!onboarded && registrationLink != null) account = true
    }
    if (terms && (ads || subscribed)) {
        if (account) {
            androidx.activity.compose.BackHandler { account = false }
            AccountScreen(firstEntry = true) { account = false }
            return
        }
        LaunchedEffect(activity, subscribed) {
            Ads.personalised.value = !testDistribution && Decisions.value(ctx, adKey) == true
            if (!subscribed && activity != null) Ads.start(activity)
        }
        content()
        return
    }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var personal by rememberSaveable { mutableStateOf(false) }
    fun proceed(signIn: Boolean) {
        if (!terms) Decisions.record(ctx, key, true)
        if (!ads && !subscribed) {
            Decisions.record(ctx, adKey, personal)
            ads = true
        }
        account = signIn
        terms = true
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Wordmark()
                    Text(stringResource(R.string.entry_title), style = MaterialTheme.typography.headlineSmall)
                    DocumentList(Legal.TERMS, Legal.NOTICE, Legal.PRIVACY)
                    if (!terms) {
                            Row(Modifier.fillMaxWidth().toggleable(accepted, role = Role.Checkbox, onValueChange = { accepted = it }),
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = accepted, onCheckedChange = null, modifier = Modifier.size(48.dp))
                                Text(stringResource(R.string.accept_terms), style = MaterialTheme.typography.bodyMedium)
                            }
                    }
                    if (!ads && !subscribed) AdChoice(personal) { personal = it }
                }
                val signedIn = user?.verified == true
                Button(
                    enabled = terms || accepted,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp),
                    onClick = { proceed(!signedIn) },
                ) {
                    Text(stringResource(if (signedIn) R.string.entry_continue else R.string.entry_account))
                }
                if (!signedIn) TextButton(
                    enabled = terms || accepted,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                    onClick = { proceed(false) },
                ) {
                    Text(stringResource(R.string.entry_guest), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun Wordmark() {
    Image(painterResource(if (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
        R.drawable.kesit_wordmark_dark else R.drawable.kesit_wordmark_light),
        stringResource(R.string.app_name), Modifier.size(130.dp, 40.dp))
}

@Composable
internal fun AboutBrand() {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Wordmark()
        Distribution.Version()
    }
}
