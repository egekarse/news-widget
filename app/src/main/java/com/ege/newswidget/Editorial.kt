package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.URI

internal object Editorial {
    /** The in-app browser's summary of a site's own page: off, because the page's text isn't the feed's (copyright review, Dec 30). */
    const val BROWSER_SUMMARY = false

    private val sentences = Regex("(?<=[.!?])\\s+")
    private val fragment = turkishRegex("^(ve |ancak |bunun|böylece |o ise |bu (durum|karar|gelişme)|ayrıca |dolayısıyla )|https?://|devamı|tıkla|detaylar|haberimizde|sponsorlu")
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

    // The browser may contain a logged-in session. Only allow a separate,
    // cookie-free fetch of the original built-in article without query tokens.
    private val browserHosts by lazy {
        (PUBLISHERS.values.flatten() + TRADE_FEEDS.values.flatten()).mapNotNull {
            URI(it.url).host?.removePrefix("www.")?.removePrefix("feeds.")?.removePrefix("rss.")
        }.toSet() - "news.google.com"
    }

    internal fun browserArticle(start: String, page: String, article: String?): Boolean = runCatching {
        val uri = URI(page)
        page == start && page == article && uri.scheme == "https" && uri.userInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null && uri.port == -1 &&
            uri.host?.removePrefix("www.") in browserHosts && uri.path.length > 1
    }.getOrDefault(false)

    private const val NONE = "-"
    private val lock = Mutex()
    private val results = mutableMapOf<String, String?>()
    suspend fun headline(ctx: Context, a: Article): String? = withContext(Dispatchers.IO) {
        if (!AiSummary.enabled || !Gundem.vague(a.title)) return@withContext null
        val key = AiSummary.key("headline", a.link) + a.title.hashCode()
        lock.withLock {
            if (key in results) return@withLock results[key]
            // One choice per story for everyone, like the summaries, so the cost follows stories, not phones.
            val shared = AiSummary.key("h", a.link)
            AiSummary.readShared(shared)?.let { cached ->
                val hit = cached.takeIf { it != NONE }
                results[key] = hit
                return@withLock hit
            }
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
            val answer = AiSummary.selectHeadline(body, options) ?: return@withLock null
            AiSummary.publishShared(shared, answer.ifEmpty { NONE })
            val selected = answer.ifEmpty { null }
            if (results.size >= 100) results.clear()
            results[key] = selected
            selected
        }
    }
}
