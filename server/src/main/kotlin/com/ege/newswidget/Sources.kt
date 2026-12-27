package com.ege.newswidget

import java.io.ByteArrayInputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** One feed: what it last said, and when it may be asked again. */
class Source(val name: String, val url: String, val scope: String? = null, /** A category page's feed is asked this often. */ val every: Long = 0L) {
    val google = url.startsWith("https://news.google.com/")
    /** Google's searches for one outlet lag behind and would be many requests to one host. */
    private val base = if (every > 0) every else if (!google) MINUTE else if (scope == null) 2 * MINUTE else 5 * MINUTE
    @Volatile var etag = ""
    @Volatile var modified = ""
    @Volatile var hash = 0
    @Volatile var next = 0L
    @Volatile var failures = 0
    @Volatile var status = 0
    @Volatile var articles = emptyList<Article>()
    @Volatile var error = ""
    var asked = 0; var unchanged = 0; var bytes = 0L; var slowest = 0L; var newest = 0L

    fun due(now: Long) = now >= next

    /** Asking sooner than the publisher's own cache allows returns the same page, so wait it out, up to five minutes. */
    fun succeeded(now: Long, fresh: Long) {
        failures = 0
        error = ""
        next = now + maxOf(base, minOf(fresh, 5 * MINUTE)) - SLACK
    }

    /** 1, 2, 4 … 30 minutes; an hour when the site says no. A Retry-After always wins. */
    fun failed(now: Long, code: Int, retryAfter: Long) {
        failures++
        status = code
        if (code != 0) error = "HTTP $code"
        val wait = if (code in setOf(401, 403, 404, 410, 451)) HOUR else (MINUTE shl minOf(failures - 1, 5)).coerceAtMost(30 * MINUTE)
        next = now + maxOf(wait, retryAfter) - SLACK
    }

    companion object {
        const val MINUTE = 60_000L
        const val HOUR = 3_600_000L
        // The schedule is not exact to the second; without this a feed would skip every other round.
        private const val SLACK = 5_000L
    }
}

class Sources(val top: Source, val outlets: List<Source>, private val deadline: Long = 9_000,
              /** Each category's own Google feed, then its trade outlets, as the app's pages read them. */
              private val subjects: Map<String, List<Source>> = emptyMap()) {
    constructor(region: Region, categories: Boolean = false) : this(
        Source("Google", "https://news.google.com/rss?hl=${region.hl}&gl=${region.gl}&ceid=${region.ceid}"),
        PUBLISHERS.getValue(region).map { Source(it.name, it.url, it.siteScope()) },
        subjects = if (categories) subjects(region) else emptyMap(),
    )
    val subjectFeeds = subjects.values.flatten().distinct()
    private var spread = false

    /** A category's page: the same filters and mix as the app's Feeds.sector. */
    fun page(topic: String, now: Long): List<Article> {
        val feeds = subjects[topic].orEmpty()
        val lists = feeds.mapIndexed { i, s ->
            val google = i == 0
            s.articles.filter { localHeadline(topic, it) && TopicFilter.fits(topic, it, if (google) it.source else s.name, search = google) }
                .filter { google || it.time > now - 72 * Source.HOUR }.let { if (google) it else it.take(6) }
        }
        return (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy { it.link }
    }
    fun pages(now: Long) = subjects.keys.associateWith { page(it, now) }

    private val executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()
    private val http = HttpClient.newBuilder().executor(executor).followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(4)).build()

    /** The feeds that gave no answer, or no usable one, in the last round. */
    var failed = emptyList<Source>()
        private set
    var subjectsFailed = 0
        private set

    /** Asks every feed that is due, all at once. A slow one keeps its last answer; the check never waits for it. */
    fun refresh(now: Long): Int {
        // The categories' many feeds take turns instead of all coming due in the same minute.
        if (!spread) { spread = true; subjectFeeds.forEachIndexed { i, s -> s.next = now + i * SUBJECT_EVERY / subjectFeeds.size } }
        val due = (listOf(top) + outlets + subjectFeeds).filter { it.due(now) }
        val jobs = due.map { s -> CompletableFuture.runAsync({ load(s, now) }, executor).orTimeout(if (s.every > 0) SUBJECT_WAIT else deadline, TimeUnit.MILLISECONDS) }
        due.zip(jobs).forEach { (s, job) ->
            try { job.join() } catch (e: Exception) { s.error = (e.cause ?: e).toString().take(200); s.failed(now, 0, 0) }
        }
        failed = due.filter { it.failures > 0 && it.every == 0L }
        subjectsFailed = due.count { it.failures > 0 && it.every > 0 }
        return due.size
    }

    private fun load(s: Source, now: Long) {
        val request = HttpRequest.newBuilder(URI(s.url)).timeout(Duration.ofSeconds(8))
            .header("User-Agent", "Mozilla/5.0 (compatible; Gozet/1.0; +https://gozet.web.app)")
            .header("Accept", "application/rss+xml, application/xml;q=0.9, */*;q=0.5").header("Accept-Encoding", "gzip")
        if (s.etag.isNotEmpty()) request.header("If-None-Match", s.etag)
        if (s.modified.isNotEmpty()) request.header("If-Modified-Since", s.modified)
        val began = System.nanoTime()
        s.asked++
        val r = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray())
        s.slowest = maxOf(s.slowest, (System.nanoTime() - began) / 1_000_000)
        s.status = r.statusCode()
        val cache = r.headers().firstValue("cache-control").orElse("")
        val age = r.headers().firstValue("age").orElse("0").toLongOrNull() ?: 0L
        val fresh = Regex("""(?:s-maxage|max-age)=(\d+)""").findAll(cache).maxOfOrNull { it.groupValues[1].toLong() } ?: 0L
        val wait = ((fresh - age) * 1000).coerceAtLeast(0)
        s.bytes += r.body().size
        when (r.statusCode()) {
            304 -> { s.unchanged++; s.succeeded(now, wait) }
            200 -> {
                val raw = r.body().let { if (it.size > 2 && it[0] == 0x1f.toByte() && it[1] == 0x8b.toByte()) GZIPInputStream(ByteArrayInputStream(it)).readNBytes(8_000_000) else it }
                val hash = raw.contentHashCode()
                if (hash == s.hash) s.unchanged++ else {
                    val list = Rss.parse(text(raw, r.headers().firstValue("content-type").orElse("")), s.google, if (s.google) 100 else 60)
                    check(list.isNotEmpty()) { "empty feed" }
                    s.articles = Rss.corrected(list, now).filter { s.scope == null || it.fromSite(s.scope) }
                        .map { if (s === top || s.name.startsWith("Google ")) it else it.copy(source = s.name) }
                        .filter { it.time in (now - 72 * Source.HOUR)..(now + 15 * Source.MINUTE) }.take(if (s === top) 100 else 50)
                    s.hash = hash
                    s.newest = s.articles.maxOfOrNull { it.time } ?: 0L
                }
                s.etag = r.headers().firstValue("etag").orElse("")
                s.modified = r.headers().firstValue("last-modified").orElse("")
                s.succeeded(now, wait)
            }
            else -> s.failed(now, r.statusCode(), (r.headers().firstValue("retry-after").orElse("").toLongOrNull() ?: 0L) * 1000)
        }
    }

    companion object {
        const val SUBJECT_EVERY = 15 * Source.MINUTE
        /** The check waits, and is billed, until the slowest answer; a category's outlet gets another try in the next turn. */
        private const val SUBJECT_WAIT = 4_000L

        private fun subjects(region: Region): Map<String, List<Source>> {
            val known = HashMap<String, Source>() // An outlet in two categories is asked once.
            return PRESET_TOPICS.filter { it.section != null || it.queries != null }.associate { t ->
                t.id to (listOf(Source("Google ${t.id}", Feeds.googleUrl(region, t), every = SUBJECT_EVERY)) +
                    TRADE_FEEDS[t.id].orEmpty().map { p -> known.getOrPut(p.url) { Source(p.name, p.url, p.siteScope(), SUBJECT_EVERY) } })
            }
        }
    }

    private fun text(raw: ByteArray, type: String): String {
        val name = Regex("""charset=["']?([\w-]+)""", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)
            ?: Regex("""encoding=["']([\w-]+)""").find(String(raw, 0, minOf(raw.size, 200), Charsets.ISO_8859_1))?.groupValues?.get(1)
        return String(raw, runCatching { charset(name!!) }.getOrDefault(Charsets.UTF_8))
    }
}
