package com.ege.newswidget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

internal object Distribution {
    fun batterySettings(packageName: String) = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName"))
    fun pause() { Installer.foreground = false }
    fun resume(activity: MainActivity) {
        Installer.resume(activity)
        Installer.foreground = true
    }
    fun open(activity: MainActivity, intent: Intent?) {
        if (intent?.getBooleanExtra("install_update", false) == true) {
            Installer.ready.value?.let { Installer.install(activity, it) }
        }
    }
    fun test(activity: MainActivity) {
        activity.lifecycleScope.launch { Updates.latest()?.let { Installer.start(activity, it) } }
    }

    @Composable
    fun Prompt(s: AppSettings) {
        val context = LocalContext.current
        var update by remember { mutableStateOf<Updates.Release?>(null) }
        LaunchedEffect(Unit) { update = Updates.newer(context) }
        UpdatePrompt(s, update)
    }

    @Composable
    fun Version() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var checking by remember { mutableStateOf(false) }
        // null: not checked yet; else the newest release, or a failed check.
        var latest by remember { mutableStateOf<Result<Updates.Release>?>(null) }
        val mine = Updates.current(context).toInt()
        Hint(stringResource(R.string.version, mine))
        OutlinedButton(enabled = !checking, onClick = {
            checking = true
            scope.launch {
                latest = Updates.latest()?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
                checking = false
            }
        }) { Text(stringResource(if (checking) R.string.checking else R.string.check_updates)) }
        latest?.let { res ->
            val u = res.getOrNull()
            val (text, tone) = when {
                u == null -> stringResource(R.string.update_check_failed) to MaterialTheme.colorScheme.error
                u.number > mine -> stringResource(R.string.update_available, mine, u.number) to MaterialTheme.colorScheme.primary
                else -> stringResource(R.string.update_latest, mine) to MaterialTheme.colorScheme.onSurfaceVariant
            }
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(text, color = tone, style = MaterialTheme.typography.bodyMedium)
                    if (u != null && u.number > mine) {
                        Button(onClick = { Installer.start(context, u) }, modifier = Modifier.padding(top = 8.dp)) {
                            Text(stringResource(R.string.update_now))
                        }
                    }
                }
            }
        }
    }
}

/** Asks once per release, on opening, whether to update now; downloads and installs inside the app. */
@Composable
private fun UpdatePrompt(s: AppSettings, u: Updates.Release?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by Installer.progress.collectAsState()
    val failed by Installer.failed.collectAsState()
    var dismissed by remember { mutableStateOf(false) }
    if (p != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.update_downloading)) },
            text = { androidx.compose.material3.LinearProgressIndicator(progress = { (p ?: 0) / 100f }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { Installer.cancel() }) { Text(stringResource(R.string.cancel)) }
            },
        )
        return
    }
    if (failed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { Installer.failed.value = false },
            title = { Text(stringResource(R.string.update_failed)) },
            confirmButton = { TextButton(onClick = { Installer.failed.value = false }) { Text(stringResource(R.string.ok)) } },
        )
        return
    }
    // Downloaded while Pulse was in the background: offer to install it now.
    val readyFile by Installer.ready.collectAsState()
    readyFile?.let { f ->
        UpdateDialog(
            stringResource(R.string.update_downloaded), stringResource(R.string.update_ready_text),
            onInstall = { Installer.install(context, f) }, onLater = { Installer.ready.value = null },
        )
        return
    }
    // A new release is offered once when the app opens; after "Not now" it waits a day before asking again.
    val waited = System.currentTimeMillis() - s.updateAskedAt > 24 * 3_600_000L
    if (u == null || dismissed || !s.onboarded || (s.updateAskedFor >= u.number && !waited)) return
    fun asked() {
        dismissed = true
        scope.launch { context.editApp { it.copy(updateAskedFor = u.number, updateAskedAt = System.currentTimeMillis()) } }
    }
    UpdateDialog(
        stringResource(R.string.update_prompt_title),
        stringResource(R.string.update_prompt_text, u.number) + if (u.bytes > 0) "\n" + stringResource(R.string.update_size, u.size()) else "",
        onInstall = { asked(); Installer.start(context, u) }, onLater = { asked() },
    )
}

/** The update question in Pulse's own style: what's ready, then Install or Not now. */
@Composable
private fun UpdateDialog(title: String, text: String, onInstall: () -> Unit, onLater: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onLater) {
        androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(painterResource(R.drawable.ic_notification), null, Modifier.padding(14.dp).size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.height(16.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_install)) }
                TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.not_now)) }
            }
        }
    }
}
