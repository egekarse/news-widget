package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.URI

internal object Editorial {
    private val sentences = Regex("(?<=[.!?])\\s+")
    private val fragment = Regex("^(ve |ancak |bunun|böylece |o ise |bu (durum|karar|gelişme)|ayrıca |dolayısıyla )|https?://|devamı|tıkla|detaylar|haberimizde|sponsorlu", RegexOption.IGNORE_CASE)
    fun candidates(a: Article, text: String, max: Int = 105): List<String> {
        val original = Breaking.norm(a.title).trimEnd('.')
        return sentences.split(text.take(6000)).map { it.trim() }.filter {
            it.length in 32..max && it.endsWith('.') && !it.endsWith("..") &&
                it.first().isUpperCase() && !fragment.containsMatchIn(it) &&
                !Gundem.filler(it) && !Gundem.vague(it) && !original.contains(Breaking.norm(it.dropLast(1)))
        }.distinct().take(12)
    }

    // Only public editorial pages of built-in outlets, never user-entered URLs or search terms.
    private val domains by lazy {
        (PUBLISHERS[Region.TURKIYE].orEmpty() + TRADE_FEEDS.values.flatten()).map {
            URI(it.url).host.removePrefix("www.").removePrefix("feeds.").removePrefix("rss.")
        }.toSet()
    }
    fun allowed(link: String): Boolean = runCatching {
        val u = URI(link)
        u.scheme == "https" && u.userInfo == null && u.host.removePrefix("www.") in domains
    }.getOrDefault(false)

    private val lock = Mutex()
    private val results = mutableMapOf<String, String?>()
    suspend fun headline(ctx: Context, a: Article): String? = withContext(Dispatchers.IO) {
        if (!AiSummary.enabled || !Gundem.vague(a.title)) return@withContext null
        val key = AiSummary.key("headline", a.link) + a.title.hashCode()
        lock.withLock {
            if (key in results) return@withLock results[key]
            val prefs = ctx.getSharedPreferences("headline_budget", Context.MODE_PRIVATE)
            val day = System.currentTimeMillis() / 86400000
            val used = if (prefs.getLong("day", -1) == day) prefs.getInt("used", 0) else 0
            if (used >= 3 || !AiSummary.enabled) return@withLock null
            val link = if (URI(a.link).host == "news.google.com") GoogleLinks.decode(a.link) else a.link
            if (link == null || !allowed(link)) return@withLock null
            val article = ArticleText.original(a.copy(link = link)) ?: return@withLock null
            val body = article.paragraphs.joinToString("\n").take(6000)
            val options = candidates(a, body)
            if (options.isEmpty()) return@withLock null
            prefs.edit().putLong("day", day).putInt("used", used + 1).apply()
            val selected = AiSummary.selectHeadline(body, options)
            if (results.size >= 100) results.clear()
            results[key] = selected
            selected
        }
    }
}
