package com.ege.newswidget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun VerificationCard(
    email: String, busy: Boolean, note: String?, legacy: Boolean,
    onCheck: () -> Unit, onResend: () -> Unit, onGuest: () -> Unit,
) {
    var cooldown by remember(email) { mutableIntStateOf(if (legacy) 0 else 30) }
    LaunchedEffect(email, cooldown > 0) {
        while (cooldown > 0) {
            kotlinx.coroutines.delay(1000)
            cooldown--
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_mail_verify), null, Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.secondary)
                Text(stringResource(R.string.verify_needed), style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center)
                Text(email, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(stringResource(R.string.verify_open), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        note?.let { Hint(it) }
        if (legacy) Button(onClick = onCheck, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.verify_done))
        }
        OutlinedButton(onClick = { cooldown = 30; onResend() }, enabled = !busy && cooldown == 0,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.verify_resend) + if (cooldown > 0) " ($cooldown)" else "")
        }
        if (!legacy) TextButton(onClick = onCheck, enabled = !busy) { Text(stringResource(R.string.paste_link)) }
        HorizontalDivider()
        TextButton(enabled = !busy, onClick = onGuest, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.guest_continue))
        }
    }
}
