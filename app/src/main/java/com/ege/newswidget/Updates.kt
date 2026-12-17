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

    data class Release(val number: Int, val apkUrl: String)

    fun current(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }.getOrDefault(0L)

    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(LATEST).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            val json = try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            val number = json.getString("tag_name").removePrefix("build-").toInt()
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .first { it.getString("name").endsWith(".apk") }.getString("browser_download_url")
            Release(number, apk)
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
    private var pending: File? = null

    fun start(context: Context, scope: CoroutineScope, u: Updates.Release) {
        if (progress.value != null) return
        val app = context.applicationContext
        scope.launch {
            failed.value = false
            progress.value = 0
            val file = withContext(Dispatchers.IO) { runCatching { download(app, u) }.getOrNull() }
            progress.value = null
            if (file == null) failed.value = true else install(context, file)
        }
    }

    private fun download(context: Context, u: Updates.Release): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "Lahza-${u.number}.apk")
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

    /** Opens the installer, or first Android's "install unknown apps" switch for Lahza. */
    fun install(context: Context, file: File) {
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
