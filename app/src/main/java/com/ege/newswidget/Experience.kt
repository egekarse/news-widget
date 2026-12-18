package com.ege.newswidget

import android.content.Intent
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    Dialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(doc.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClose) { Text(stringResource(R.string.done_legal)) }
                }
                HorizontalDivider()
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (line in lines.filter { it.isNotBlank() && !it.startsWith("|---") }) {
                        val body = line.trimStart('#', ' ').trim('|').replace("**", "").replace(" | ", "\n")
                        Text(if (body.startsWith("- ")) "• " + body.drop(2) else body,
                            style = if (line.startsWith("#")) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                    }
                    if (onConsent != null && lines.isNotEmpty()) {
                        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(onClick = onConsent, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.allow_personal))
                        }
                    }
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
internal fun AdFreeSection() {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val subscribed by Premium.adFree.collectAsState()
    val plans by Premium.plans.collectAsState()
    val status by Premium.status.collectAsState()
    var selected by rememberSaveable { mutableStateOf(Premium.MONTHLY) }
    val plan = if (selected in plans) selected else plans.keys.firstOrNull()
    val canBuy = !subscribed && plan != null && activity != null
    var agreed by rememberSaveable(plan) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (subscribed) R.string.ad_free_active else R.string.plan_title),
                    style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.ad_free_hint), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (canBuy) {
            listOf(Premium.MONTHLY, Premium.YEARLY).forEach { id ->
                plans[id]?.let { (_, price) ->
                    val active = id == plan
                    Surface(selected = active, onClick = { selected = id }, shape = RoundedCornerShape(16.dp),
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = active, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(if (id == Premium.MONTHLY) R.string.ad_free_monthly else R.string.ad_free_yearly, price),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Hint(stringResource(R.string.renewal_note))
        } else if (!subscribed) {
            Text(stringResource(if (status == R.string.plan_loading) status else R.string.ad_free_unavailable))
        }
        LegalLink(Legal.PLAN)
        if (canBuy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                Text(stringResource(R.string.accept_plan), style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { Premium.buy(requireNotNull(activity), requireNotNull(plan)) },
                enabled = agreed, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Text(stringResource(R.string.plan_continue))
            }
        }
        if (subscribed) {
            Button(onClick = {
                if (!openSubscriptions(ctx)) Premium.status.value = R.string.manage_failed
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.manage_plan)) }
        }
        OutlinedButton(onClick = { Premium.restore(ctx) }, modifier = Modifier.fillMaxWidth(),
            enabled = status != R.string.plan_loading) { Text(stringResource(R.string.restore_plan)) }
        if (status != 0 && status != R.string.plan_loading) Hint(stringResource(status))
    }
}

internal fun openSubscriptions(ctx: android.content.Context): Boolean {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions")
        .buildUpon().appendQueryParameter("sku", Premium.PRODUCT)
        .appendQueryParameter("package", ctx.packageName).build()
    return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending")) }
        .recoverCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isSuccess
}
