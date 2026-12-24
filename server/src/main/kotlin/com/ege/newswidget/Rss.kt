package com.ege.newswidget

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.text.SimpleDateFormat
import java.util.Locale

/** Reads the same fields from a feed as the app's Feeds.parse, minus pictures and full texts. */
object Rss {
    private val spaces = Regex("\\s+")
    private fun flat(s: String) = s.replace(spaces, " ").trim()
    private val formats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    )

    fun date(s: String): Long {
        // Hürriyet and Milliyet end their dates with a bare Z.
        val t = s.trim().replace(Regex("\\s+Z$"), " GMT")
        if (t.isEmpty()) return 0L
        if (t.getOrNull(4) == '-' && t.getOrNull(10) == 'T') runCatching { return java.time.Instant.parse(t).toEpochMilli() }
        for (f in formats) runCatching { return SimpleDateFormat(f, Locale.US).apply { isLenient = false }.parse(t)!!.time }
        return 0L
    }

    private fun Element.child(name: String) = children().firstOrNull { it.tagName() == name }

    /** CNN Türk labels Türkiye's time as GMT, which puts its news three hours ahead. A feed can't report the future. */
    fun corrected(list: List<Article>, now: Long): List<Article> {
        val ahead = 3 * 3_600_000L
        val newest = list.maxOfOrNull { it.time } ?: return list
        return if (newest > now + 15 * 60_000L && newest - ahead <= now + 15 * 60_000L) list.map { if (it.time == 0L) it else it.copy(time = it.time - ahead) } else list
    }

    fun parse(xml: String, google: Boolean, limit: Int): List<Article> {
        val doc = Jsoup.parse(normalizeFeedXml(xml.trimStart()), "", Parser.xmlParser())
        val items = doc.getElementsByTag("item")
        if (items.isEmpty()) return doc.getElementsByTag("entry").asSequence().take(limit).mapNotNull { e ->
            val link = e.children().firstOrNull { it.tagName() == "link" && it.attr("rel") in setOf("", "alternate") }?.attr("href").orEmpty()
            val title = flat(e.child("title")?.wholeText().orEmpty())
            if (title.isBlank() || !link.startsWith("http")) null
            else Article(title, link, "", date((e.child("published") ?: e.child("updated"))?.text().orEmpty()), summary(e.child("summary")))
        }.toList()
        return items.asSequence().take(limit).mapNotNull { e ->
            val source = e.child("source")
            val src = flat(source?.wholeText().orEmpty())
            val title = flat(e.child("title")?.wholeText().orEmpty())
            // Milliyet gives the address only as an Atom link.
            val link = e.child("link")?.wholeText().orEmpty().trim().ifEmpty { e.child("atom:link")?.attr("href").orEmpty().trim() }
            if (title.isBlank() || link.isBlank()) null
            else Article(if (google) unsigned(title, src) else title, link, src,
                date((e.child("pubDate") ?: e.child("dc:date"))?.text().orEmpty()),
                if (google) "" else summary(e.child("description")), site = source?.attr("url").orEmpty())
        }.toList()
    }

    private fun summary(e: Element?): String {
        val html = e?.wholeText().orEmpty()
        return if (html.isBlank()) "" else flat(Jsoup.parseBodyFragment(html.take(6000)).text()).take(600)
    }

    /** Google adds " - Source" to every title. */
    private fun unsigned(t: String, source: String): String {
        if (source.isNotEmpty() && t.endsWith(" - $source")) return t.dropLast(source.length + 3)
        val i = t.lastIndexOf(" - ")
        return if (i > 0) t.substring(0, i) else t
    }
}
