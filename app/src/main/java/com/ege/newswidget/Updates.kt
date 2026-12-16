package com.ege.newswidget

import android.content.Context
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
