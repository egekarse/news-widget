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
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
    private fun version(key: String) = if (key == "ads" || key == "preview_ads") "1.2" else AccountAgreement.TERMS
    val entryKey get() = if (testDistribution) "preview_v3" else "terms"
    fun smoke(ctx: Context) = BuildConfig.DEBUG && java.io.File(ctx.noBackupFilesDir, "smoke-gate").isFile
    fun current(ctx: Context): Boolean {
        if (smoke(ctx)) return true
        val data = prefs(ctx)
        return value(ctx, entryKey) == true &&
            data.getString(entryKey + "_notice", null) == AccountAgreement.NOTICE &&
            data.getString(entryKey + "_privacy", null) == AccountAgreement.PRIVACY
    }

    // A link being presented is not proof of reading, nor consent to processing.
    fun recordPresentation(ctx: Context, accepting: Boolean) {
        val key = entryKey
        val now = System.currentTimeMillis()
        val editor = prefs(ctx).edit()
            .putString(key + "_notice", AccountAgreement.NOTICE)
            .putString(key + "_privacy", AccountAgreement.PRIVACY)
            .putLong(key + "_offered_at", now)
            .putString(key + "_locale", ctx.resources.configuration.locales[0].language)
        if (accepting) editor.putString(key + "_version", AccountAgreement.TERMS)
            .putLong(key + "_time", now).putLong(key + "_adult_at", now)
            .putString(key + "_id", java.util.UUID.randomUUID().toString()).putBoolean(key, true)
        editor.apply()
    }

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
        monetization?.personalise(!testDistribution && choice)
        picked = choice
    }
    if (activity != null) monetization?.privacyOptions(activity)
}

/**
 * The personalised-ads choice on the entry screen: a short line, the consent text one tap away, and two equal buttons.
 * Neither is chosen in advance; "Kabul etmiyorum" keeps every feature and shows ads that aren't personalised.
 */
@Composable
private fun AdDecision(picked: Boolean?, pick: (Boolean) -> Unit) {
    var details by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(colors.surfaceContainer, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.ad_personal), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.ad_choice_line), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        TextButton(onClick = { details = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 40.dp)) {
            Text(stringResource(R.string.legal_ads), color = colors.secondary, textDecoration = TextDecoration.Underline)
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(true to R.string.ad_accept, false to R.string.ad_decline).forEach { (v, label) ->
                val on = picked == v
                OutlinedButton(onClick = { pick(v) }, Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { selected = on },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (on) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = if (on) colors.onSecondaryContainer else colors.onSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (on) colors.secondaryContainer else colors.outline)) {
                    Text(stringResource(label), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    if (details) LegalDialog(Legal.ADS, onClose = { details = false }, onConsent = null)
}

/** Preview acknowledgements never count as a Play agreement or ad consent. */
@Composable
internal fun EntryGate(onboarded: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val subscribed = isSubscribed()
    val smoke = remember { Decisions.smoke(ctx) }
    val key = Decisions.entryKey
    var current by remember { mutableStateOf(Decisions.current(ctx)) }
    var terms by remember { mutableStateOf(smoke || Decisions.value(ctx, key) == true) }
    var ads by remember { mutableStateOf(monetization == null || smoke || Decisions.value(ctx, adKey) != null) }
    val user by Account.user.collectAsState()
    var account by rememberSaveable { mutableStateOf(false) }
    val registrationLink by Account.registrationLink.collectAsState()
    LaunchedEffect(registrationLink) {
        if (!onboarded && registrationLink != null) account = true
    }
    if (current && (ads || subscribed)) {
        if (account) {
            androidx.activity.compose.BackHandler { account = false }
            AccountScreen(firstEntry = true) { account = false }
            return
        }
        LaunchedEffect(activity, subscribed) {
            if (!subscribed && activity != null) monetization?.startAds(activity, !testDistribution && Decisions.value(ctx, adKey) == true)
        }
        content()
        return
    }
    var adult by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    // KVKK: an explicit choice with two equal buttons, nothing picked in advance (davranis: reklam onayı).
    var personal by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun proceed(signIn: Boolean) {
        if (!current) {
            Decisions.recordPresentation(ctx, accepting = !terms)
            (ctx.applicationContext as PulseApp).startServices()
            (activity as? MainActivity)?.loadAccount()
            current = true
        }
        if (!ads && !subscribed) {
            Decisions.record(ctx, adKey, personal == true)
            ads = true
        }
        account = signIn && Account.user.value?.verified != true
        terms = true
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Wordmark()
                    Text(stringResource(R.string.entry_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.notice_summary), style = MaterialTheme.typography.bodyMedium)
                    DocumentList(Legal.TERMS, Legal.NOTICE, Legal.PRIVACY)
                    if (!terms) {
                        AgreementRow(R.string.adult_declaration, adult, true) { adult = it }
                        AgreementRow(R.string.accept_terms, accepted, true) { accepted = it }
                    }
                    if (!ads && !subscribed) AdDecision(personal) { personal = it }
                }
                val signedIn = user?.verified == true || (terms && !current)
                val decided = ads || subscribed || personal != null
                Button(
                    enabled = (terms || (accepted && adult)) && decided,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp),
                    onClick = { proceed(!signedIn) },
                ) {
                    Text(stringResource(if (signedIn) R.string.entry_continue else R.string.entry_account))
                }
                if (!signedIn) TextButton(
                    enabled = (terms || (accepted && adult)) && decided,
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
        Text(stringResource(R.string.brand_slogan), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.publisher_brand), style = MaterialTheme.typography.labelMedium)
        Distribution.Version()
    }
}
