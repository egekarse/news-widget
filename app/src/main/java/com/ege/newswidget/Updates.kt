package com.ege.newswidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Checks the repo's newest release, so the app can offer to update itself. */
object Updates {
    private const val LATEST = "https://api.github.com/repos/egekarse/news-widget/releases/latest"

    data class Release(val number: Int, val apkUrl: String, val bytes: Long = 0L) {
        /** "12,4 MB" in the phone's own number style. */
        fun size(): String = if (bytes <= 0) "" else String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    }

    fun current(context: Context): Long =
        runCatching { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)) }.getOrDefault(0L)

    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(LATEST).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            val json = try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            val number = json.getString("tag_name").removePrefix("build-").toInt()
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
            Release(number, apk.getString("browser_download_url"), apk.optLong("size"))
        }.getOrNull()
    }

    /** A newer release than the one installed, if there is one. */
    suspend fun newer(context: Context): Release? = latest()?.takeIf { it.number > current(context) }
}

/** Downloads a release inside the app and hands it to Android's installer. */
object Installer {
    /** Download progress 0..100 while downloading, else null. */
    val progress = MutableStateFlow<Int?>(null)
    val failed = MutableStateFlow(false)
    /** A downloaded update waiting to be installed, e.g. when the download finished with Pulse in the background. */
    val ready = MutableStateFlow<File?>(null)
    /** Whether Pulse is on screen: Android only lets it open the installer then. */
    @Volatile var foreground = false
    private var pending: File? = null

    fun start(context: Context, scope: CoroutineScope, u: Updates.Release) {
        if (progress.value != null) return
        val app = context.applicationContext
        scope.launch {
            failed.value = false
            progress.value = 0
            val file = withContext(Dispatchers.IO) { runCatching { download(app, u) }.getOrNull() }
            progress.value = null
            when {
                file == null -> failed.value = true
                foreground -> install(app, file)
                else -> { ready.value = file; notifyReady(app, file) }
            }
        }
    }

    private fun download(context: Context, u: Updates.Release): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "Kesit-${u.number}.apk")
        val c = URL(u.apkUrl).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (total > 0) progress.value = (done * 100 / total).toInt()
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        return out
    }

    /** The download finished while Pulse was in the background: a notification that opens the installer. */
    private fun notifyReady(context: Context, file: File) {
        runCatching {
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            nm.createNotificationChannel(android.app.NotificationChannel("updates", context.getString(R.string.updates_channel), android.app.NotificationManager.IMPORTANCE_DEFAULT))
            val open = android.app.PendingIntent.getActivity(
                context, 77, Intent(context, MainActivity::class.java).putExtra("install_update", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            nm.notify(
                7700,
                android.app.Notification.Builder(context, "updates").setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.update_downloaded)).setContentText(context.getString(R.string.update_tap_install))
                    .setContentIntent(open).setAutoCancel(true).build(),
            )
        }
    }

    /** Opens the installer, or first Android's "install unknown apps" switch for Pulse. */
    fun install(context: Context, file: File) {
        ready.value = null
        runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancel(7700) }
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            pending = file
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        pending = null
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { failed.value = true }
    }

    /** Back from the "install unknown apps" switch: carry on if it was turned on. */
    fun resume(context: Context) {
        val f = pending ?: return
        if (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()) install(context, f)
    }
}
