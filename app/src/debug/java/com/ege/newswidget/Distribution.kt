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
    fun Version() = Hint(stringResource(R.string.version, BuildConfig.VERSION_CODE))
}

@Composable
private fun UpdatePrompt(s: AppSettings, u: Updates.Release?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress by Installer.progress.collectAsState()
    val failed by Installer.failed.collectAsState()
    if (progress != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(progress = { (progress ?: 0) / 100f }, modifier = Modifier.weight(1f))
            TextButton(onClick = { Installer.cancel() }) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    if (failed) TextButton(onClick = { Installer.failed.value = false }) { Text(stringResource(R.string.update_failed)) }
    // Downloaded while Pulse was in the background: offer to install it now.
    val readyFile by Installer.ready.collectAsState()
    readyFile?.let { f ->
        UpdateDialog(
            stringResource(R.string.update_downloaded), stringResource(R.string.update_ready_text),
            onInstall = { Installer.install(context, f) }, onLater = { Installer.ready.value = null },
        )
        return
    }
    if (u == null || s.updateAskedFor == u.number && System.currentTimeMillis() - s.updateAskedAt < 86_400_000L) return
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_short, u.number), Modifier.weight(1f), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = {
                scope.launch { context.editApp { it.copy(updateAskedFor = u.number, updateAskedAt = System.currentTimeMillis()) } }
            }) { Text(stringResource(R.string.update_later)) }
            Button(onClick = { Installer.start(context, u) }) { Text(stringResource(R.string.update_install)) }
        }
    }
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
