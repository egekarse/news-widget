package com.ege.newswidget

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * What Gözet may show of each outlet's work (copyright review, Dec 30): its photos, its full text in the reader and an
 * AI summary of it. Three layers, the strictest wins:
 * - news agencies' photos (AA, İHA, DHA, AFP) are never shown;
 * - each outlet's own field ([Publisher.photos]);
 * - a small file on Gözet's site that can switch any of the three off for an outlet without a new version
 *   (docs/HAKLAR.md has its format; the iPhone reads the same file). If it can't be read, the last copy or the
 *   defaults above stand, and the app works on.
 */
internal object Rights {
    const val URL = "https://gozet.web.app/haklar.json"
    private const val EVERY = 6 * 3_600_000L

    /** Agencies sell their photos to subscribers: never shown, whatever the file says. */
    private val AGENCIES = setOf("aa", "iha", "dha", "afp")

    class Rule(val photos: Boolean = true, val text: Boolean = true, val summary: Boolean = true)

    @Volatile private var rules: Map<String, Rule> = emptyMap()
    @Volatile private var loaded = false

    private val byOutlet: Map<String, Publisher> by lazy {
        (PUBLISHERS.values.flatten() + TRADE_FEEDS.values.flatten()).associateBy { key(it.name) }
    }

    private fun key(name: String) = Gundem.sourceKey(Article("", "", name, 0L))
    private fun rule(a: Article) = rules[Gundem.sourceKey(a)]

    /** Debug pictures only (no_backup/demo-fotosuz): every photo hidden, to show the cards without them. */
    @Volatile internal var demoNoPhotos = false

    fun photosAllowed(a: Article): Boolean {
        if (demoNoPhotos) return false
        val k = Gundem.sourceKey(a)
        if (k in AGENCIES) return false
        return rule(a)?.photos != false && byOutlet[k]?.photos != false
    }

    /** The story's photo as the feed gave it, or nothing when the outlet's photos may not be shown. */
    fun photo(a: Article): String = if (a.image.isNotBlank() && photosAllowed(a)) a.image else ""

    fun textAllowed(a: Article) = rule(a)?.text != false
    fun summaryAllowed(a: Article) = rule(a)?.summary != false

    /** The file's rules, by outlet key; a key that isn't an outlet's is ignored, a missing field means allowed. */
    internal fun parse(json: String): Map<String, Rule> {
        val outlets = org.json.JSONObject(json).optJSONObject("yayinlar") ?: return emptyMap()
        return outlets.keys().asSequence().mapNotNull { k ->
            val o = outlets.optJSONObject(k) ?: return@mapNotNull null
            k.lowercase() to Rule(o.optBoolean("foto", true), o.optBoolean("metin", true), o.optBoolean("ozet", true))
        }.toMap()
    }

    internal fun use(parsed: Map<String, Rule>) { rules = parsed; loaded = true }

    private fun file(context: Context) = File(context.filesDir, "haklar.json")

    /** The last copy on the phone, once per process; widgets and workers call it too. */
    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            rules = runCatching { parse(file(context).readText()) }.getOrDefault(emptyMap())
            loaded = true
        }
    }

    /** A fresh copy at most every 6 hours; any failure keeps the last one. Runs off the main thread. */
    fun refresh(context: Context) {
        init(context)
        val f = file(context)
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < EVERY) return
        runCatching {
            val c = URL(URL).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            try {
                if (c.responseCode == 200) {
                    val text = c.inputStream.use { it.readBytes().decodeToString() }
                    rules = parse(text)
                    f.writeText(text)
                }
            } finally { c.disconnect() }
        }
    }
}
