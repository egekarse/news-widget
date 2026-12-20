package com.ege.newswidget

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EmptyFeed(message: Int, action: Int, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onClick) { Text(stringResource(action)) }
    }
}

internal enum class Legal(val title: Int, val tr: String, val en: String) {
    TERMS(R.string.legal_terms, "kullanim-kosullari", "terms-of-use"),
    PRIVACY(R.string.legal_privacy, "gizlilik-politikasi", "privacy-policy"),
    NOTICE(R.string.legal_notice, "kvkk-aydinlatma-metni", "kvkk-information-notice"),
    ADS(R.string.legal_ads, "acik-riza-kisisellestirilmis-reklam", "consent-personalised-ads"),
    PLAN(R.string.legal_plan, "abonelik-kosullari", "subscription-terms"),
    DELETE(R.string.legal_delete, "hesap-silme", "account-deletion"),
    REQUEST(R.string.legal_request, "kvkk-basvuru-formu", "kvkk-request-form"),
    IMPRINT(R.string.legal_imprint, "kunye", "imprint"),
}

@Composable
internal fun DocumentList(vararg docs: Legal) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            docs.forEachIndexed { i, doc ->
                if (i != 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                LegalLink(doc, asRow = true)
            }
        }
    }
}

@Composable
internal fun LegalLink(doc: Legal, asRow: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (asRow) {
        Row(Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(doc.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
        }
    } else TextButton(onClick = { open = true }) { Text(stringResource(doc.title), color = MaterialTheme.colorScheme.secondary) }
    if (open) LegalDialog(doc, onClose = { open = false })
}

@Composable
internal fun LegalDialog(doc: Legal, onClose: () -> Unit, onConsent: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val turkish = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "tr"
    val path = if (turkish) "tr/${doc.tr}.md" else "en/${doc.en}.md"
    val lines by produceState(emptyList<String>(), path) {
        value = withContext(Dispatchers.IO) { ctx.assets.open(path).bufferedReader().use { it.readLines() } }
    }
    AppFullScreenDialog(onClose) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(doc.title), Modifier.weight(1f).padding(vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                HorizontalDivider()
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (line in lines.filter { it.isNotBlank() && !it.startsWith("|---") }) {
                        val body = line.trimStart('#', ' ').trim('|').replace("**", "").replace(" | ", "\n")
                        Text(if (body.startsWith("- ")) "• " + body.drop(2) else body,
                            style = if (line.startsWith("#")) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                    }
                    if (onConsent != null && lines.isNotEmpty()) {
                        OutlinedButton(onClick = onConsent, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.allow_personal))
                        }
                    }
                }
                // AppFullScreenDialog reserves the host and dialog system bars. The
                // footer is measured separately, so no last line scrolls under it.
                HorizontalDivider()
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()
                    .padding(top = 10.dp, bottom = 16.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.done_legal))
                }
            }
        }
    }
}

@Composable
internal fun LegalSection() {
    DocumentList(*Legal.entries.toTypedArray())
}

@Composable
private fun PlanIntro(subscribed: Boolean) {
    val ivory = Color(0xFFF4F1EA)
    Box(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(Color(0xFF191C23), Color(0xFF29232A), Color(0xFF56281F))),
        RoundedCornerShape(24.dp),
    )) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.kesit_wordmark_dark), null, Modifier.size(96.dp, 30.dp))
            Text(stringResource(if (subscribed) R.string.ad_free_active else R.string.remove_ads),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = ivory)
            Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.bodyMedium,
                color = ivory.copy(alpha = .88f))
        }
    }
}

@Composable
private fun PlanPicker(plans: Map<String, PlanPrice>, selected: String, choose: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val saving = tenMonthPrice(plans)
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (id in listOf(Premium.MONTHLY, Premium.YEARLY)) {
            val offer = plans[id] ?: continue
            val active = id == selected
            val annual = id == Premium.YEARLY
            val fill by animateColorAsState(if (active) colors.secondaryContainer else colors.surfaceContainerLow)
            val edge by animateColorAsState(if (active) colors.secondary else Color.Transparent)
            Surface(selected = active, onClick = { choose(id) }, shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, edge), color = fill, contentColor = colors.onSurface) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RadioButton(selected = active, onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = colors.secondary))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(if (annual) R.string.ad_free_yearly else R.string.ad_free_monthly),
                            style = MaterialTheme.typography.titleMedium)
                        if (annual && saving) Text(stringResource(R.string.plan_saving),
                            style = MaterialTheme.typography.labelMedium, color = colors.secondary)
                    }
                    Box(Modifier.widthIn(max = 136.dp)) {
                        Text(offer.label, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = if (active) colors.secondary else colors.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdFreeSection() {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val subscribed by Premium.adFree.collectAsState()
    val livePlans by Premium.plans.collectAsState()
    val liveStatus by Premium.status.collectAsState()
    val liveLoading by Premium.loadingPlans.collectAsState()
    // Only debug tests can exercise the checkout UI without an actual Play offer.
    val fixture = remember { BuildConfig.DEBUG && java.io.File(ctx.noBackupFilesDir, "sample-plans").isFile }
    val plans = if (fixture) plannedPrices else livePlans
    val status = if (fixture) 0 else liveStatus
    val loading = !fixture && (liveLoading || status == R.string.plan_loading)
    val pending = status == R.string.plan_pending
    val display = if (plans.isEmpty() && testDistribution) plannedPrices else plans
    var selected by rememberSaveable { mutableStateOf(Premium.MONTHLY) }
    var reviewing by rememberSaveable { mutableStateOf<String?>(null) }
    val plan = selected.takeIf { it in display } ?: display.keys.firstOrNull()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(subscribed, pending) {
        if (subscribed || pending) reviewing = null
    }
    Column(Modifier.fillMaxWidth().animateContentSize().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PlanIntro(subscribed)
        if (subscribed) {
            SubscriptionManagement()
        } else if (!pending && plan != null) {
            PlanPicker(display, plan) { selected = it }
            Button(onClick = {
                // Keep the chosen period even if Play returns a different set of offers.
                selected = plan
                reviewing = plan
                if (!fixture && !loading && (plans[plan] == null || status == R.string.plan_error)) {
                    Premium.checkPlans(ctx)
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (plan == Premium.MONTHLY) R.string.continue_monthly else R.string.continue_yearly,
                    display.getValue(plan).label), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        if (!subscribed && (pending || plan == null || status == R.string.plan_none)) {
            val message = if (pending) status else if (loading) R.string.plan_loading
                else if (status != 0) status else R.string.ad_free_unavailable
            PlanStatus(message)
        }
        if (!subscribed && !pending) {
            TextButton(onClick = { if (!fixture) Premium.restore(ctx) }, modifier = Modifier.fillMaxWidth(),
                enabled = !loading) {
                Text(stringResource(R.string.restore_plan), textDecoration = TextDecoration.Underline)
            }
        }
        DocumentList(Legal.PLAN)
    }
    if (!subscribed && !pending) reviewing?.let { id ->
        val offer = plans[id]
        val block = when {
            activity == null -> R.string.ad_free_unavailable
            fixture && offer != null -> 0
            else -> checkoutBlock(status, loading, offer)
        }
        val title = stringResource(if (id == Premium.MONTHLY) R.string.ad_free_monthly else R.string.ad_free_yearly)
        PreferenceSheet(title, { reviewing = null }) {
            if (block != 0 || offer == null || activity == null) {
                PlanStatus(block)
                if (block != R.string.plan_loading) {
                    Button(onClick = { Premium.checkPlans(ctx) },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            } else {
                // Never carry consent across a price change or an interrupted checkout.
                var agreed by remember(id, offer) { mutableStateOf(false) }
                Text(offer.label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.renewal_note), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                DocumentList(Legal.PLAN)
                Row(Modifier.fillMaxWidth().toggleable(agreed, role = Role.Checkbox) { agreed = it }
                    .heightIn(min = 48.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = agreed, onCheckedChange = null, modifier = Modifier.size(44.dp))
                    Text(stringResource(R.string.accept_plan), style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = {
                    if (!fixture) Premium.buy(activity, id, offer)
                }, enabled = agreed, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    val label = if (id == Premium.MONTHLY) R.string.subscribe_monthly else R.string.subscribe_yearly
                    Text(stringResource(label, offer.label), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PlanStatus(message: Int) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (message == R.string.plan_loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.secondary)
            }
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun SubscriptionManagement() {
    val subscribed by Premium.adFree.collectAsState()
    if (!subscribed) return
    val ctx = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { failed = !openSubscriptions(ctx) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(stringResource(R.string.manage_plan)) }
    if (failed) Hint(stringResource(R.string.manage_failed))
}

internal fun openSubscriptions(ctx: android.content.Context): Boolean {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions")
        .buildUpon().appendQueryParameter("sku", Premium.PRODUCT)
        .appendQueryParameter("package", ctx.packageName).build()
    return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending")) }
        .recoverCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isSuccess
}
