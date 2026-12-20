package com.ege.newswidget

import java.net.URI
import java.util.Base64

/** A share carries only the public article URL. The fragment stays off the Hosting server.
 * The receiving reader takes the title from the actual page, never from the sender. */
internal object ArticleLinks {
    private const val MAX_TOKEN = 2048
    private val publishers by lazy {
        (PUBLISHERS.values.flatten() + TRADE_FEEDS.values.flatten()).associate { p ->
            (p.siteScope() ?: URI(p.url).host.lowercase().removePrefix("www.")) to p.name
        }
    }

    private fun publisher(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val domain = uri.host?.lowercase() ?: return null
        if (uri.scheme != "https" || uri.rawAuthority != uri.host || uri.rawPath.length < 2 ||
            uri.rawFragment != null || url.contains('\\')) return null
        if (domain == "news.google.com") {
            return "Google News".takeIf { uri.path.matches(Regex("/(?:rss/)?articles/[a-zA-Z0-9_-]+")) }
        }
        return publishers[domain.removePrefix("www.")]
    }

    fun share(url: String, host: String = BuildConfig.ARTICLE_HOST): String {
        if (host.isEmpty() || url.length > MAX_TOKEN) return url
        val link = url.substringBefore('#')
        if (publisher(link) == null) return url
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(link.toByteArray())
        return if (token.length <= MAX_TOKEN) "https://$host/h#$token" else url
    }

    fun parse(link: String, host: String = BuildConfig.ARTICLE_HOST): Article? {
        val prefix = "https://$host/h#"
        if (host.isEmpty() || !link.startsWith(prefix) || link.length > prefix.length + MAX_TOKEN) return null
        val url = runCatching {
            Base64.getUrlDecoder().decode(link.substring(prefix.length)).decodeToString(throwOnInvalidSequence = true)
        }.getOrNull() ?: return null
        val outlet = publisher(url) ?: return null
        return Article("", url, outlet, 0L)
    }
}
