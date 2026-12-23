package com.ege.newswidget

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Play owns updates: no installer code or APK provider is linked into this variant. Google Play's in-app
 * updates show a small bar when a new version is out; it downloads in the background while the reader goes
 * on, and one tap restarts into it. A release published with update priority 4 or 5 (set through the Play
 * Developer API) is critical and takes the full-screen update instead.
 */
@Suppress("UNUSED_PARAMETER")
internal object Distribution {
    /** Play builds never show sample content. */
    fun demo(context: android.content.Context): DemoContent? = null

    /** Play builds prove themselves with Play Integrity. */
    fun appCheck(): com.google.firebase.appcheck.AppCheckProviderFactory =
        com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()

    private const val REQUEST = 4207
    private const val CRITICAL = 4
    private var manager: AppUpdateManager? = null
    private var activity: java.lang.ref.WeakReference<MainActivity>? = null
    private val offer = mutableStateOf<AppUpdateInfo?>(null)
    private val downloaded = mutableStateOf(false)
    private var declined = false
    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) downloaded.value = true
    }

    fun batterySettings(packageName: String) = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    fun pause() = Unit

    fun resume(activity: MainActivity) {
        this.activity = java.lang.ref.WeakReference(activity)
        val m = manager ?: AppUpdateManagerFactory.create(activity.applicationContext).also {
            manager = it
            it.registerListener(listener)
        }
        m.appUpdateInfo.addOnSuccessListener { info ->
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> downloaded.value = true
                // A critical update that was started must be finished before the app goes on.
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> start(info, AppUpdateType.IMMEDIATE)
                info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE -> offer.value = null
                info.updatePriority() >= CRITICAL && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> start(info, AppUpdateType.IMMEDIATE)
                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && !declined -> offer.value = info
            }
        }
    }

    private fun start(info: AppUpdateInfo, type: Int) {
        val a = activity?.get() ?: return
        runCatching { manager?.startUpdateFlowForResult(info, a, AppUpdateOptions.defaultOptions(type), REQUEST) }
    }

    fun open(activity: MainActivity, intent: Intent?) = Unit
    fun test(activity: MainActivity) = Unit

    /** The bar sits at the bottom of the feed only, never over a story opened from the widget or an alert. */
    @Composable fun Startup(s: AppSettings, canShow: Boolean) {
        val ready by downloaded
        val info by offer
        if (!canShow || (!ready && info == null)) return
        Popup(alignment = Alignment.BottomCenter) {
            Surface(
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.inverseSurface,
                modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 88.dp).fillMaxWidth(),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (ready) R.string.play_update_ready else R.string.play_update_available),
                        Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium)
                    if (!ready) TextButton(onClick = { declined = true; offer.value = null }) {
                        Text(stringResource(R.string.update_later), color = MaterialTheme.colorScheme.inverseOnSurface)
                    }
                    TextButton(onClick = {
                        if (ready) manager?.completeUpdate()
                        else info?.let { offer.value = null; start(it, AppUpdateType.FLEXIBLE) }
                    }) {
                        Text(stringResource(if (ready) R.string.update_restart else R.string.update_now),
                            color = MaterialTheme.colorScheme.inversePrimary)
                    }
                }
            }
        }
    }

    @Composable fun Prompt(s: AppSettings) = Unit
    @Composable fun Version() = Hint(stringResource(R.string.version, BuildConfig.VERSION_NAME))
}
