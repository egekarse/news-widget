package com.ege.newswidget

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Blocks ads and trackers in Pulse's own browser, using the same public lists as the well-known
 * blockers: EasyList, EasyPrivacy and AdGuard's Turkish list. Lists refresh once a week.
 */
object AdBlock {
    private val LISTS = listOf(
        "https://easylist.to/easylist/easylist.txt",
        "https://easylist.to/easylist/easyprivacy.txt",
        "https://filters.adtidy.org/extension/ublock/filters/13.txt",
    )
    @Volatile var enabled = false
    @Volatile private var hosts: Set<String> = emptySet()
    @Volatile private var generic: List<String> = emptyList()
    @Volatile private var perSite: Map<String, List<String>> = emptyMap()
    @Volatile private var loaded = false

    private fun dir(ctx: Context) = File(ctx.filesDir, "adblock").apply { mkdirs() }
    val ruleCount get() = hosts.size + generic.size + perSite.values.sumOf { it.size }

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        val d = dir(ctx)
        runCatching {
            hosts = File(d, "hosts.txt").readLines().filter { it.isNotBlank() }.toHashSet()
            generic = File(d, "css.txt").readLines().filter { it.isNotBlank() }
            perSite = File(d, "site.tsv").readLines().mapNotNull { l ->
                val i = l.indexOf('\t'); if (i <= 0) null else l.substring(0, i) to l.substring(i + 1)
            }.groupBy({ it.first }, { it.second })
        }
        loaded = hosts.isNotEmpty()
    }

    /** Downloads and reads the lists; keeps the old ones if a download fails. */
    suspend fun update(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val h = HashSet<String>(); val g = LinkedHashSet<String>(); val site = ArrayList<String>()
        var any = false
        for (u in LISTS) {
            val text = runCatching { get(u) }.getOrNull() ?: continue
            any = true
            text.lineSequence().forEach { parse(it.trim(), h, g, site) }
        }
        if (!any || h.isEmpty()) return@withContext false
        val d = dir(ctx)
        File(d, "hosts.txt").writeText(h.joinToString("\n"))
        File(d, "css.txt").writeText(g.joinToString("\n"))
        File(d, "site.tsv").writeText(site.joinToString("\n"))
        synchronized(this@AdBlock) { loaded = false }
        load(ctx)
        true
    }

    private val NET = Regex("^\\|\\|([a-z0-9.-]+)\\^(\\$(.*))?$")
    private val PROCEDURAL = listOf(":-abp", ":has-text", ":xpath", ":matches", ":upward", ":remove", ":style", ":min-text", "+js(", ":watch-attr")

    private fun parse(l: String, h: MutableSet<String>, g: MutableSet<String>, site: MutableList<String>) {
        if (l.isEmpty() || l[0] == '!' || l[0] == '[' || l.startsWith("@@")) return
        NET.find(l)?.let { m ->
            val opts = m.groupValues[3]
            // Rules limited to certain sites, or only for some kinds of request, are left out to keep pages working.
            if (opts.isEmpty() || opts.split(',').all { it == "third-party" || it == "3p" || it == "script" || it == "image" }) {
                h += m.groupValues[1]
            }
            return
        }
        if ("#@#" in l || "#?#" in l || "#$#" in l || "#%#" in l) return
        val i = l.indexOf("##")
        if (i < 0) return
        val sel = l.substring(i + 2)
        if (sel.isBlank() || PROCEDURAL.any { it in sel } || '\t' in sel) return
        if (i == 0) g += sel
        else l.substring(0, i).split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("~") }
            .forEach { d -> site += "$d\t$sel" }
    }

    /** Whether a request to this host is an ad or tracker; the page's own site is never blocked. */
    fun blocks(host: String?, pageHost: String?): Boolean {
        if (!enabled || host == null) return false
        if (pageHost != null && (host == pageHost || host.endsWith(".$pageHost") || pageHost.endsWith(".$host"))) return false
        var h: String = host
        while (true) {
            if (h in hosts) return true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false
            h = h.substring(dot + 1)
        }
    }

    val EMPTY get() = WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /** A script that hides ad boxes on the page, in small groups so one odd rule can't undo the rest. */
    fun hidingScript(pageHost: String?): String? {
        if (!enabled) return null
        val mine = pageHost?.let { ph ->
            perSite.entries.filter { (d, _) -> ph == d || ph.endsWith(".$d") }.flatMap { it.value }
        }.orEmpty()
        val all = generic + mine
        if (all.isEmpty()) return null
        val css = all.chunked(40).joinToString("\n") { it.joinToString(",") + "{display:none!important}" }
        val quoted = org.json.JSONObject.quote(css)
        return "(function(){if(document.getElementById('lahza-ab'))return;var s=document.createElement('style');" +
            "s.id='lahza-ab';s.textContent=$quoted;(document.head||document.documentElement).appendChild(s);})();"
    }

    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Gozet")
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<AdBlockWorker>(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("adblock", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class AdBlockWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Decisions.current(applicationContext)) return Result.success()
        return if (AdBlock.update(applicationContext)) Result.success() else Result.retry()
    }
}
