package com.ege.newswidget

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

object Feeds {
    private fun url(r: Region, t: Topic): String {
        val loc = "hl=${r.hl}&gl=${r.gl}&ceid=${r.ceid}"
        val search = t.keyword ?: t.queries?.let { it[r.lang] ?: it["en"] }
        return when {
            search != null ->
                "https://news.google.com/rss/search?q=" + URLEncoder.encode("$search when:2d", "UTF-8") + "&$loc"
            t.section != null -> "https://news.google.com/rss/headlines/section/topic/${t.section}?$loc"
            // "Top stories" for World means world news, not US news.
            r == Region.WORLD -> "https://news.google.com/rss/headlines/section/topic/WORLD?$loc"
            else -> "https://news.google.com/rss?$loc"
        }
    }

    /** All articles of one topic, newest feed order. */
    fun fetchTopic(r: Region, t: Topic): List<Article> = parse(get(url(r, t)))

    /** Takes articles from each topic in turn, skipping repeats. */
    fun fetchMix(r: Region, topicIds: List<String>, count: Int): List<Article> {
        val lists = topicIds.mapNotNull { topicOf(it) }.map { t ->
            runCatching { fetchTopic(r, t) }.getOrDefault(emptyList())
        }
        check(lists.any { it.isNotEmpty() }) { "No news for ${r.label}" }
        val out = LinkedHashMap<String, Article>()
        var i = 0
        while (out.size < count && lists.any { i < it.size }) {
            for (l in lists) {
                if (i < l.size) out.putIfAbsent(l[i].title.lowercase(), l[i])
                if (out.size >= count) break
            }
            i++
        }
        return out.values.toList()
    }

    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Headlines")
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
    }

    private fun parse(xml: String): List<Article> {
        val p = Xml.newPullParser()
        p.setInput(StringReader(xml))
        val out = mutableListOf<Article>()
        var inItem = false
        var title = ""; var link = ""; var source = ""; var date = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "item") {
                inItem = true; title = ""; link = ""; source = ""; date = ""
            } else if (ev == XmlPullParser.START_TAG && inItem) {
                when (p.name) {
                    "title" -> title = p.nextText()
                    "link" -> link = p.nextText()
                    "source" -> source = p.nextText()
                    "pubDate" -> date = p.nextText()
                }
            } else if (ev == XmlPullParser.END_TAG && p.name == "item") {
                inItem = false
                if (title.isNotBlank() && link.isNotBlank()) {
                    val src = flat(source)
                    val time = runCatching { dateFormat.get()!!.parse(date.trim())?.time }.getOrNull() ?: 0L
                    out += Article(cleanTitle(flat(title), src), link.trim(), src, time)
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun flat(s: String) = s.replace(Regex("\\s+"), " ").trim()

    /** "Title - Source" -> "Title" */
    private fun cleanTitle(t: String, source: String): String {
        if (source.isNotEmpty() && t.endsWith(" - $source")) return t.dropLast(source.length + 3)
        val i = t.lastIndexOf(" - ")
        return if (i > 0) t.substring(0, i) else t
    }
}
