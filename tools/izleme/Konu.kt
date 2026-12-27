package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.time.LocalDate

/** One headline of a category's page. [google]: from the category's own Google feed, otherwise from its trade outlets. */
internal class TopicRow(val topic: String, val google: Boolean, val a: Article, val first: Long, var last: Long)

/**
 * The categories a reader can choose, as their pages read them. In a file of their own (GÜN.konu.tsv), since the
 * phone with default settings doesn't download them.
 */
internal class TopicStore(private val dir: File) {
    val rows = LinkedHashMap<String, TopicRow>()
    private fun key(topic: String, link: String) = "$topic $link"

    fun read(from: LocalDate, to: LocalDate): TopicStore {
        var day = from
        while (!day.isAfter(to)) {
            File(dir, "$day.konu.tsv").takeIf { it.exists() }?.readLines().orEmpty().map { it.split('\t') }.filter { it.size >= 8 }.forEach { f ->
                rows[key(f[2], f[6])] = TopicRow(f[2], f[3] == "g", Article(f[7], f[6], f[5], f[4].toLong() * 1000, site = f.getOrElse(8) { "" }), f[0].toLong() * 1000, f[1].toLong() * 1000)
            }
            day = day.plusDays(1)
        }
        return this
    }

    fun add(at: Long, topic: String, google: Boolean, list: List<Article>) = list.forEach { a ->
        rows[key(topic, a.link)]?.let { it.last = at } ?: run { rows[key(topic, a.link)] = TopicRow(topic, google, a, at, at) }
    }

    fun write(from: LocalDate) {
        fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim()
        rows.values.groupBy { dayOf(it.first) }.filterKeys { !it.isBefore(from) }.forEach { (day, list) ->
            File(dir, "$day.konu.tsv").writeText(list.joinToString("") { r ->
                listOf(r.first / 1000, r.last / 1000, r.topic, if (r.google) "g" else "y", r.a.time / 1000, clean(r.a.source), r.a.link, clean(r.a.title), r.a.site)
                    .joinToString("\t") + "\n" })
        }
    }
}

/**
 * A category's Google feed at one moment. Hours before the first collection are filled in from the headlines'
 * publishing times, so an early hour can lack a story that Google had already dropped by then.
 */
internal class TopicView(store: TopicStore) {
    private val rows = store.rows.values.filter { it.google }.groupBy { it.topic }
    private val start = store.rows.values.minOfOrNull { it.first } ?: 0L
    fun at(topic: String, t: Long): List<Article> = rows[topic].orEmpty().filter { r ->
        r.a.time <= t && (t < start || r.first <= t + 30 * MIN) && r.last >= minOf(t, start) - 2 * SAAT && localHeadline(topic, r.a) }.map { it.a }
}

/** Reads each category's Google feed and its trade outlets with the app's own code; a few at a time, so Google isn't rushed. */
internal fun collectTopics(store: TopicStore, now: Long): String = runBlocking {
    val slots = Semaphore(3)
    fun kept(a: Article) = a.copy(link = short(a.link), content = "", image = "", summary = "")
    coroutineScope {
        PRESET_TOPICS.filter { it.section != null || it.queries != null }.map { t ->
            async {
                slots.withPermit {
                    suspend fun front() = Feeds.topicHeadlines(Region.TURKIYE, t)
                    val google = runCatching { front() }.recoverCatching { kotlinx.coroutines.delay(5_000); front() }
                    val page = runCatching { Feeds.fetchTopic(Region.TURKIYE, t) }.getOrDefault(emptyList())
                    val mine = google.getOrDefault(emptyList()).map(::kept)
                    val links = mine.mapTo(HashSet()) { it.link }
                    synchronized(store) {
                        store.add(now, t.id, true, mine)
                        store.add(now, t.id, false, page.map(::kept).filter { it.link !in links && it.time > now - 72 * SAAT })
                    }
                    "${t.id} ${mine.size}+${page.size}" + (google.exceptionOrNull()?.let { " (${it.message})" } ?: "")
                }
            }
        }.awaitAll().joinToString(", ")
    }
}
