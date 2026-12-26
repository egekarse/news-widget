package com.ege.newswidget

import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/** Save only the publisher identity, never article bodies, across rotation. */
internal data class Outlet(val name: String, val host: String, val region: Region) : java.io.Serializable {
    fun matches(article: Article): Boolean {
        val domain = article.outletHost()
        if (host.isNotEmpty() && domain.isNotEmpty()) {
            return host == domain || domain.endsWith(".$host") || host.endsWith(".$domain")
        }
        return name.equals(article.source.trim(), ignoreCase = true)
    }

    fun feeds(custom: Map<Region, List<Publisher>>): List<Publisher> {
        // A brand can have several sections, or different editions in different countries.
        val byRegion = Region.entries.associateWith { PUBLISHERS[it].orEmpty() + custom[it].orEmpty() }
        val editions = byRegion.mapValues { (_, list) -> list.filter { it.name.equals(name, true) } }
        val regional = editions[region].orEmpty().ifEmpty {
            editions.values.firstOrNull { it.isNotEmpty() }.orEmpty()
        }
        val trade = (TRADE_FEEDS.values.flatten() + ENGLISH_FEEDS.values.flatten()).filter { it.name.equals(name, true) }
        val named = (regional + trade).distinctBy { it.url }
        if (named.isNotEmpty()) return named
        // Google News sometimes supplies a different spelling for the same publisher.
        if (host.isEmpty() || host == "news.google.com") return emptyList()
        val sameHost = (byRegion[region].orEmpty() + byRegion.values.flatten() + TRADE_FEEDS.values.flatten() + ENGLISH_FEEDS.values.flatten())
            .filter { (it.siteScope() ?: outletHost(it.url)) == host }.distinctBy { it.url }
        return sameHost.takeIf { rows -> rows.map { it.name }.distinct().size == 1 }.orEmpty()
    }

    /** The next older page of this outlet (davranis.md, 10). */
    suspend fun older(page: Int, before: Long) = Feeds.older(feeds(Feeds.custom), host.takeIf { it != "news.google.com" }.orEmpty(), page, before)
        .map { if (it.source == name) it else it.copy(source = name) }

    suspend fun latest(): List<Article> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val direct = feeds(Feeds.custom).map { feed ->
            async {
                try {
                    Feeds.publisher(feed).filter { it.time == 0L || it.time in (now - 7 * 86400000L)..(now + 900000L) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { emptyList() }
            }
        }.awaitAll().flatten()
        val items = direct.ifEmpty {
            // Only send a site query to Google News. Never request a feed from a story-supplied URL.
            val query = if (host.isNotEmpty()) "site:$host" else "\"" + name.replace("\"", "") + "\""
            Feeds.searchSite(query, "7d", region).second.filter(::matches)
        }
        items.distinctBy { it.link }.sortedByDescending { it.time }.take(100)
            .map { if (it.source == name) it else it.copy(source = name) }
    }
}

// shared with the server build (server/)
private fun outletHost(url: String): String = runCatching {
    val uri = URI(url)
    if (uri.scheme !in listOf("http", "https") || uri.userInfo != null) return ""
    uri.host?.lowercase()?.removePrefix("www.")?.trimEnd('.')
        ?.takeIf { '.' in it && it != "news.google.com" && it.any(Char::isLetter) }.orEmpty()
}.getOrDefault("")

/** The site a saved feed belongs to: its own host, or the site: of a Google News search feed. */
internal fun Publisher.siteHost(): String = outletHost(url).ifEmpty {
    Regex("site:([A-Za-z0-9.-]+)").find(java.net.URLDecoder.decode(url, "UTF-8"))?.groupValues?.get(1)?.lowercase()?.removePrefix("www.").orEmpty()
}

internal fun Article.outletHost() = outletHost(site).ifEmpty { outletHost(link) }

// end shared

internal fun Article.outlet(feed: String, home: Region): Outlet {
    val scope = feed.removePrefix("search|").removePrefix("track|").substringBefore('|')
    val region = Region.entries.find { it.name == scope } ?: suggestedRegion(site.ifBlank { link }) ?: home
    return Outlet(source.trim(), outletHost(), region)
}

// shared with the server build (server/)
/** Search publisher names locally as the user types, including Turkish names on an ASCII keyboard. */
internal fun outletQuery(text: String) = buildString {
    for (letter in Breaking.norm(text)) when (letter) {
        'ç' -> append('c')
        'ğ' -> append('g')
        'ı' -> append('i')
        'ö' -> append('o')
        'ş' -> append('s')
        'ü' -> append('u')
        else -> if (letter.isLetterOrDigit()) append(letter)
    }
}

// end shared

internal fun outletDirectory(region: Region, custom: Map<Region, List<Publisher>>): List<Publisher> {
    val sections = when (region) {
        Region.TURKIYE -> TRADE_FEEDS.values.flatten()
        Region.WORLD -> ENGLISH_FEEDS.values.flatten()
        else -> emptyList()
    }
    // Every outlet the person added, whichever list it went into (search in own outlets, Halit).
    return (custom.values.flatten() + PUBLISHERS[region].orEmpty() + sections)
        .distinctBy { it.name }.sortedBy { outletQuery(it.name) }
}
