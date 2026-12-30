package com.ege.newswidget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal object Distribution {
    /** Sample content for store screenshots, only on a debug build with the emulator's marker file. */
    fun demo(context: android.content.Context): DemoContent? =
        StoreDemo.takeIf { java.io.File(context.noBackupFilesDir, "store-demo").isFile }
            ?.also {
                val dir = context.noBackupFilesDir
                Rights.demoNoPhotos = java.io.File(dir, "demo-fotosuz").isFile
                PhotoFallback.style = (1..2).firstOrNull { n -> java.io.File(dir, "demo-fotosuz-$n").isFile } ?: 0
            }

    /**
     * GitHub builds aren't installed from Play, so Play Integrity can't vouch for them. They use the
     * debug provider: its secret must be added in Firebase > App Check > Manage debug tokens (Ege's step).
     */
    fun appCheck(): com.google.firebase.appcheck.AppCheckProviderFactory =
        com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory.getInstance()

    /** The debug secret the provider generated on this phone, shown in About so it can be registered. */
    /** One secret per Firebase project (pulse-9353c and gozet-ai); both must be registered. */
    private fun debugSecrets(context: android.content.Context): List<String> {
        val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
        return dir.listFiles().orEmpty().filter { it.name.startsWith("com.google.firebase.appcheck.debug.store") }
            .sortedBy { it.name }.mapNotNull { file ->
                context.getSharedPreferences(file.name.removeSuffix(".xml"), android.content.Context.MODE_PRIVATE)
                    .all.entries.firstOrNull { it.key.contains("DEBUG_SECRET") }?.value as? String
            }.distinct()
    }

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

    private val checks = ReleaseCheck(android.os.SystemClock::elapsedRealtime, Updates::latest)
    private val available get() = checks.available

    private suspend fun refresh(context: android.content.Context, manual: Boolean = false) =
        checks.refresh(Updates.current(context), manual)

    @Composable
    fun Startup(s: AppSettings, canShow: Boolean) {
        val context = LocalContext.current
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val scope = rememberCoroutineScope()
        LaunchedEffect(owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                refresh(context)
            }
        }
        if (!canShow || Demo.content != null) return
        val progress by Installer.progress.collectAsState()
        val ready by Installer.ready.collectAsState()
        val failed by Installer.failed.collectAsState()
        if (progress != null) {
            AlertDialog(onDismissRequest = {}, title = { Text(stringResource(R.string.update_downloading)) },
                text = { LinearProgressIndicator(progress = { (progress ?: 0) / 100f }, modifier = Modifier.fillMaxWidth()) },
                confirmButton = { TextButton(onClick = { Installer.cancel() }) { Text(stringResource(R.string.cancel)) } })
            return
        }
        ready?.let { file ->
            UpdateDialog(stringResource(R.string.update_downloaded), stringResource(R.string.update_ready_text),
                onInstall = { Installer.install(context, file) }, onLater = { Installer.ready.value = null })
            return
        }
        if (failed) {
            AlertDialog(onDismissRequest = { Installer.failed.value = false },
                text = { Text(stringResource(R.string.update_failed)) },
                confirmButton = { TextButton(onClick = { Installer.failed.value = false }) { Text(stringResource(R.string.done_legal)) } })
            return
        }
        val u = available ?: return
        var handled by androidx.compose.runtime.saveable.rememberSaveable(u.number) { mutableStateOf(false) }
        if (handled || s.deferred(u.number)) return
        val size = if (u.bytes > 0) "\n" + stringResource(R.string.update_size, u.size()) else ""
        UpdateDialog(stringResource(R.string.update_prompt_title), stringResource(R.string.update_prompt_text, u.number) + size,
            onInstall = { handled = true; Installer.start(context, u) },
            onLater = {
                handled = true
                scope.launch { context.editApp { it.copy(updateAskedFor = u.number, updateAskedAt = System.currentTimeMillis()) } }
            })
    }

    @Composable
    fun Prompt(s: AppSettings) {
        if (Demo.content != null) return  // Store screenshots show no update prompt.
        val context = LocalContext.current
        LaunchedEffect(Unit) { refresh(context) }
        UpdatePrompt(s, available)
    }

    @Composable
    fun Version() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var checking by remember { mutableStateOf(false) }
        var success by remember { mutableStateOf<Boolean?>(null) }
        val progress by Installer.progress.collectAsState()
        val ready by Installer.ready.collectAsState()
        Hint(stringResource(R.string.version, BuildConfig.VERSION_NAME))
        val secrets = remember { debugSecrets(context) }
        if (secrets.isNotEmpty()) androidx.compose.foundation.text.selection.SelectionContainer {
            Hint("App Check: " + secrets.joinToString("\n"))
        }
        OutlinedButton(
            enabled = !checking && progress == null && ready == null,
            onClick = {
                checking = true
                success = null
                scope.launch {
                    try { success = refresh(context, manual = true) }
                    finally { checking = false }
                }
            },
        ) {
            if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(painterResource(R.drawable.ic_refresh), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (checking) R.string.checking else R.string.check_updates))
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (!checking) {
                when {
                    success == false -> Hint(stringResource(R.string.update_check_failed))
                    success == true && available == null -> Hint(stringResource(R.string.update_latest, Updates.current(context)))
                }
                UpdatePrompt(null, available)
            }
        }
    }
}

/** Only successful automatic checks may be reused. A tap always asks GitHub again. */
internal class ReleaseCheck(
    private val now: () -> Long,
    private val latest: suspend () -> Updates.Release?,
) {
    private val lock = kotlinx.coroutines.sync.Mutex()
    private var lastSuccess: Long? = null
    var available by mutableStateOf<Updates.Release?>(null)
        private set

    suspend fun refresh(installed: Long, manual: Boolean = false): Boolean = lock.withLock {
        if (!manual && lastSuccess?.let { now() - it < 60_000L } == true) return@withLock true
        val result = latest()
        available = result?.takeIf { it.number > installed }
        lastSuccess = if (result != null) now() else null
        result != null
    }
}

private fun AppSettings.deferred(number: Int) =
    updateAskedFor == number && System.currentTimeMillis() - updateAskedAt in 0L until 86_400_000L

@Composable
private fun UpdatePrompt(s: AppSettings?, u: Updates.Release?) {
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
    if (u == null) return
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_short, u.number), Modifier.weight(1f), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall)
            if (s != null && !s.deferred(u.number)) TextButton(onClick = {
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
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
                TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_later)) }
            }
        }
    }
}
