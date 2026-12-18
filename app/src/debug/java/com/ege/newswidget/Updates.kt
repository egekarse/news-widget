package com.ege.newswidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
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

    data class Release(val number: Int, val apkUrl: String, val bytes: Long, val digest: String) {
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
            val files = (0 until assets.length()).map { assets.getJSONObject(it) }
            val apk = if (android.os.Build.SUPPORTED_ABIS.firstOrNull() == "x86_64")
                files.firstOrNull { it.getString("name") == "Kesit_x86_64.apk" } else null
            val target = apk ?: files.first { it.getString("name") == "Kesit.apk" }
            Release(number, target.getString("browser_download_url"), target.getLong("size"), target.getString("digest"))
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

    // The settings screen may disappear during a download. Never retain its Activity.
    private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var active: Job? = null

    fun cancel() {
        active?.cancel()
    }

    fun start(context: Context, u: Updates.Release) {
        if (!progress.compareAndSet(null, 0)) return
        val app = context.applicationContext
        pending = null
        ready.value = null
        failed.value = false
        active = downloads.launch {
            try {
                val file = withContext(Dispatchers.IO) { download(app, u) }
                if (foreground) install(app, file)
                else { ready.value = file; notifyReady(app, file) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            } finally {
                progress.value = null
            }
        }
    }

    private suspend fun download(context: Context, u: Updates.Release): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "Kesit-${u.number}.apk")
        val temp = File(dir, "Kesit-${u.number}.part")
        val c = URL(u.apkUrl).openConnection() as javax.net.ssl.HttpsURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val job = kotlin.coroutines.coroutineContext
            c.inputStream.use { input ->
                temp.outputStream().use { output ->
                    copyRelease(input, output, u) { percent ->
                        job.ensureActive()
                        progress.value = percent
                    }
                }
            }
            job.ensureActive()
            check(temp.renameTo(out))
            return out
        } finally {
            c.disconnect()
            temp.delete()
        }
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
        if (!file.isFile) { failed.value = true; return }
        runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancel(7700) }
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            pending = file
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { pending = null; failed.value = true }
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

/** Validate GitHub release metadata before exposing the APK to Android's installer. */
internal fun copyRelease(input: InputStream, output: OutputStream, release: Updates.Release, progress: (Int) -> Unit) {
    require(release.bytes > 0)
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var size = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        size += count
        check(size <= release.bytes)
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
        progress((size * 100 / release.bytes).toInt())
    }
    check(size == release.bytes)
    val hex = digest.digest().joinToString("") { "%02x".format(it) }
    check(release.digest.equals("sha256:$hex", ignoreCase = true))
}
