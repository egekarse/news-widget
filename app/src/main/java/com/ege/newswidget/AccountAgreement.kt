package com.ege.newswidget

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.UUID

/** An explicit contract acceptance and a separate age declaration. No marketing consent. */
internal class AccountAgreement private constructor(
    val id: String,
    val at: Long,
    val language: String,
) {
    companion object {
        const val TERMS = "1.5"
        const val NOTICE = "1.2"
        const val PRIVACY = "1.4"

        fun recent(ctx: android.content.Context): AccountAgreement? {
            if (!Decisions.current(ctx)) return null
            val prefs = Decisions.prefs(ctx)
            val key = Decisions.entryKey
            val at = prefs.getLong(key + "_time", 0L)
            if (at <= 0L || prefs.getLong(key + "_adult_at", -1L) != at ||
                System.currentTimeMillis() - at !in 0L..900_000L) return null
            val id = prefs.getString(key + "_id", null) ?: return null
            return AccountAgreement(id, at, prefs.getString(key + "_locale", null) ?: return null)
        }

        fun confirm(terms: Boolean, adult: Boolean, language: String): AccountAgreement {
            require(terms && adult)
            return AccountAgreement(UUID.randomUUID().toString(), System.currentTimeMillis(),
                if (language == "tr") "tr" else "en")
        }
    }

    fun fields() = mapOf(
        "eventId" to id, "confirmedAtMs" to at, "language" to language,
        "termsAccepted" to TERMS, "adultDeclared" to true,
        "noticeOffered" to NOTICE, "privacyOffered" to PRIVACY,
    )
}

@Composable
internal fun GoogleButton(enabled: Boolean, label: Int = R.string.sign_in_google, click: () -> Unit) {
    // Google's supplied neutral pill and mark, without tint, in both app themes. Google's spacing: 12 dp at the start, the
    // mark, 10 dp, the label, 12 dp at the end. Disabled, the same pill fades as a whole, so the mark's circle matches it.
    val pill = Color(0xfff2f2f2); val ink = Color(0xff1f1f1f)
    Button(onClick = click, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.45f),
        colors = ButtonDefaults.buttonColors(containerColor = pill, contentColor = ink, disabledContainerColor = pill, disabledContentColor = ink),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        Image(painterResource(R.drawable.google_sign_in), contentDescription = null, Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(label), Modifier.padding(end = 2.dp))
    }
}

@Composable
internal fun AgreementRow(label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.size(48.dp))
        Text(stringResource(label), Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Bound to the current flow only. Editing another account must start with empty checkboxes. */
@Composable
internal fun AccountConfirmation(firstEntry: Boolean, busy: Boolean, canContinue: Boolean, google: Boolean, onConfirm: (AccountAgreement) -> Unit) {
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var accepted by remember(ctx, firstEntry) {
        mutableStateOf(if (firstEntry) AccountAgreement.recent(ctx) else null)
    }
    val versions = "${AccountAgreement.TERMS}/${AccountAgreement.NOTICE}/${AccountAgreement.PRIVACY}"
    var terms by rememberSaveable(language, versions) { mutableStateOf(false) }
    var adult by rememberSaveable(language, versions) { mutableStateOf(false) }
    DocumentList(Legal.TERMS, Legal.NOTICE, Legal.PRIVACY)
    Spacer(Modifier.height(8.dp))
    if (accepted == null) {
        AgreementRow(R.string.accept_terms, terms, !busy) { terms = it }
        AgreementRow(R.string.adult_declaration, adult, !busy) { adult = it }
    }
    Spacer(Modifier.height(12.dp))
    val enabled = canContinue && !busy && (accepted != null || (terms && adult))
    fun confirm() {
        if (!enabled) return
        val receipt = accepted
        if (receipt != null && AccountAgreement.recent(ctx)?.id != receipt.id) {
            accepted = null
            return
        }
        onConfirm(receipt ?: AccountAgreement.confirm(terms, adult, language))
    }
    if (google) GoogleButton(enabled, R.string.google_continue, ::confirm)
    else Button(enabled = enabled, onClick = ::confirm, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.complete_registration))
    }
}
