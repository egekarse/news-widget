package com.ege.newswidget

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

/**
 * A story's picture from its own page (og:image) when the feed gives none (Oyun, Ege, Dec 27). Only for rows that
 * stay on screen, a few at a time, kept for later, and never with Android's Data Saver on a metered network or with
 * pictures turned off. Google News links are first turned into the outlet's address (GoogleLinks.decode).
 */
internal object PagePictures {
    private const val NONE = "-"
    private val memory = android.util.LruCache<String, String>(800)
    private val slots = Semaphore(3)

    /** A picture found before, or null. */
    fun known(link: String): String? = memory.get(link)?.takeIf { it != NONE }

    /** Whether this story's page was looked at before (with or without a picture), in memory or on the phone. */
    fun stored(context: Context, link: String): String? {
        memory.get(link)?.let { return it }
        return prefs(context).getString(link, null)?.also { memory.put(link, it) }
    }

    fun allowed(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return !(cm.isActiveNetworkMetered && cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("page_pictures", Context.MODE_PRIVATE)

    suspend fun find(context: Context, link: String): String? = withContext(Dispatchers.IO) {
        memory.get(link)?.let { return@withContext it.takeIf { v -> v != NONE } }
        val p = prefs(context)
        p.getString(link, null)?.let { memory.put(link, it); return@withContext it.takeIf { v -> v != NONE } }
        if (!allowed(context)) return@withContext null
        val found = slots.withPermit {
            runCatching {
                val page = GoogleLinks.decode(link) ?: return@runCatching null
                val doc = Jsoup.connect(page).userAgent("Mozilla/5.0 (Linux; Android 14) Gozet").timeout(10_000)
                    .maxBodySize(800_000).followRedirects(true).get()
                pick(doc.select("meta[property=og:image], meta[property=og:image:url], meta[name=twitter:image]")
                    .map { it.absUrl("content").ifBlank { it.attr("content") } })
            }.getOrNull()
        }
        val value = found ?: NONE
        memory.put(link, value)
        // Kept on the phone (a link and a picture address), about a thousand at most.
        if (p.all.size > 1200) p.edit().clear().apply()
        p.edit().putString(link, value).apply()
        found
    }

    /** The first picture that looks like a story photo: https, not an icon, logo or placeholder. */
    internal fun pick(candidates: List<String>): String? = candidates.firstOrNull { u ->
        u.startsWith("https://") && !Regex("\\.(svg|gif|ico)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(u) &&
            !Regex("logo|favicon|icon|placeholder|default[-_]?(image|og|share)|og[-_]default|share[-_]default|apple-touch",
                RegexOption.IGNORE_CASE).containsMatchIn(u.substringAfter("://").substringAfter('/'))
    }
}
