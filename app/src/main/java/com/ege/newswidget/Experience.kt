package com.ege.newswidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
internal fun EmptyFeed(message: Int, action: Int?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onClick) { Text(stringResource(action)) }
        }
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
    DocumentList(*Legal.entries.filter { (it != Legal.PLAN || monetization?.sellsPlans == true) && (it != Legal.ADS || monetization != null) }.toTypedArray())
}
