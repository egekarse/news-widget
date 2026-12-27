package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * News watch (docs/HABER-IZLEME.md): what the app's feeds said through the day, in small text files. The files don't
 * depend on where the collecting runs, so it can move from GitHub to Ege's Google server without touching the rest.
 */
internal val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")
private val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ISTANBUL)
internal fun hhmm(t: Long): String = clock.format(Instant.ofEpochMilli(t))
internal fun dayOf(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ISTANBUL).toLocalDate()
internal fun LocalDate.start(): Long = atStartOfDay(ISTANBUL).toInstant().toEpochMilli()
internal const val MIN = 60_000L
internal const val SAAT = 60 * MIN

/** One headline, when the watch first and last saw it in a feed. */
internal class Row(val a: Article, val first: Long, var last: Long, val order: Int = 0)

/** One collection: Google's top list in its order, and how each outlet's feed answered. */
internal class Round(val at: Long, val top: List<String>, val feeds: List<FeedState>)
internal class FeedState(val name: String, val count: Int, val newest: Long, val error: String)

internal class Store(private val dir: File) {
    val rows = LinkedHashMap<String, Row>()
    val rounds = mutableListOf<Round>()

    /** Headlines only: no summaries, texts or pictures. "1" at the end says the feed gave a summary, which Gündem's order looks at. */
    fun read(from: LocalDate, to: LocalDate): Store {
        var day = from
        while (!day.isAfter(to)) {
            for (f in lines("$day.haber.tsv")) if (f.size >= 8) {
                val a = Article(f[4], f[5], f[3], f[2].toLong() * 1000, summary = if (f[7] == "1") "·" else "", site = f[6])
                rows[a.link] = Row(a, f[0].toLong() * 1000, f[1].toLong() * 1000, rows.size)
            }
            val tops = lines("$day.ilk.tsv").associate { it[0].toLong() to it.drop(1).filter(String::isNotEmpty) }
            val feeds = lines("$day.kaynak.tsv").filter { it.size >= 5 }.groupBy { it[0].toLong() }
            for (at in (tops.keys + feeds.keys).sorted()) rounds += Round(at * 1000, tops[at].orEmpty(),
                feeds[at].orEmpty().map { FeedState(it[1], it[2].toInt(), it[3].toLong() * 1000, it[4]) })
            day = day.plusDays(1)
        }
        return this
    }

    private fun lines(name: String) = File(dir, name).takeIf { it.exists() }?.readLines().orEmpty().filter { it.isNotBlank() }.map { it.split('\t') }

    fun add(round: Round, articles: List<Article>) {
        for (a in articles) rows[a.link]?.let { it.last = round.at } ?: run { rows[a.link] = Row(a, round.at, round.at, rows.size) }
        rounds += round
    }

    /** Writes the days from [from] on, and removes files older than [keep] days, except the [cases] that rules are tested on. */
    fun write(from: LocalDate, keep: Long = 14, cases: Set<LocalDate> = emptySet()) {
        dir.mkdirs()
        fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim()
        rows.values.groupBy { dayOf(it.first) }.filterKeys { !it.isBefore(from) }.forEach { (day, list) ->
            File(dir, "$day.haber.tsv").writeText(list.joinToString("") { r ->
                listOf(r.first / 1000, r.last / 1000, r.a.time / 1000, clean(r.a.source), clean(r.a.title), r.a.link, r.a.site, if (r.a.summary.isBlank()) 0 else 1)
                    .joinToString("\t") + "\n" })
        }
        rounds.groupBy { dayOf(it.at) }.filterKeys { !it.isBefore(from) }.forEach { (day, list) ->
            File(dir, "$day.ilk.tsv").writeText(list.joinToString("") { r -> (listOf(r.at / 1000) + r.top).joinToString("\t") + "\n" })
            File(dir, "$day.kaynak.tsv").writeText(list.joinToString("") { r ->
                r.feeds.joinToString("") { listOf(r.at / 1000, it.name, it.count, it.newest / 1000, clean(it.error)).joinToString("\t") + "\n" } })
        }
        val oldest = dayOf(System.currentTimeMillis()).minusDays(keep)
        dir.listFiles().orEmpty().forEach { f ->
            val day = runCatching { LocalDate.parse(f.name.take(10)) }.getOrNull()
            if (day != null && day.isBefore(oldest) && day !in cases && day.plusDays(1) !in cases) f.delete()
        }
    }
}

/** Google's addresses are long and lead nowhere by themselves; a short mark keeps them apart. */
internal fun short(link: String): String = if (!link.startsWith("https://news.google.com/")) link else
    "https://news.google.com/" + java.security.MessageDigest.getInstance("SHA-256").digest(link.toByteArray()).take(9)
        .joinToString("") { "%02x".format(it) }

/**
 * A computer's Java asks a little differently from a phone's: it doesn't follow a 308 redirect (NTV) and names file types
 * it accepts (Euronews answers 406). Such a feed is asked once more without that, and read by the app's own parser.
 */
private suspend fun plain(p: Publisher, failure: Throwable, now: Long): List<Article> {
    if (failure.message !in setOf("HTTP 308", "HTTP 307", "HTTP 406")) throw failure
    val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var url = java.net.URL(p.url)
        repeat(4) {
            val c = url.openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 5_000; c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Gozet"); c.setRequestProperty("Accept", "application/rss+xml, application/xml;q=0.9, */*;q=0.5")
            c.setRequestProperty("Accept-Encoding", "gzip")
            val code = c.responseCode
            if (code == 200) return@withContext (if (c.contentEncoding == "gzip") java.util.zip.GZIPInputStream(c.inputStream) else c.inputStream)
                .bufferedReader().use { it.readText() }
            check(code in 301..308) { "HTTP $code" }
            url = java.net.URL(url, c.getHeaderField("Location"))
        }
        error("yönlendirme bitmiyor")
    }
    return Feeds.corrected(Feeds.parse(text, google = false, limit = 60), now).map { it.copy(source = p.name) }
}

/** Reads what the app reads for its notifications, with the app's own code: Google's top stories and Türkiye's outlets. */
internal fun collect(store: Store, now: Long = System.currentTimeMillis()): Round = runBlocking {
    Feeds.pullParser = { KXmlParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) } }
    Feeds.htmlText = { org.jsoup.Jsoup.parse(it).text() }
    val region = Region.TURKIYE
    var top = runCatching { Feeds.fetchTopic(region, topicOf("TOP")!!) }
    // Google sometimes tells a shared address to slow down ("HTTP 429").
    for (wait in listOf(4_000L, 12_000L)) if (top.isFailure) { kotlinx.coroutines.delay(wait); top = runCatching { Feeds.fetchTopic(region, topicOf("TOP")!!) } }
    runCatching { Feeds.fetchLatest(region) }
    // The same feeds once more, from the app's 45-second memory, to know how each outlet answered. A failed one is asked again.
    val outlets = coroutineScope { Feeds.outlets(region).map { p -> async { p to runCatching { Feeds.publisher(p) }.recoverCatching { plain(p, it, now) } } }.awaitAll() }
    val states = outlets.map { (p, r) -> FeedState(p.name, r.getOrNull()?.size ?: 0, r.getOrNull()?.maxOfOrNull { it.time } ?: 0L,
        r.exceptionOrNull()?.let { (it.message ?: it.javaClass.simpleName).take(80) }.orEmpty()) }
    fun kept(a: Article) = a.copy(link = short(a.link), content = "", image = "", summary = if (a.summary.isBlank()) "" else "·")
    val front = top.getOrDefault(emptyList()).map(::kept)
    // As Feeds.fetchLatest keeps them: three days, fifty per outlet.
    val latest = outlets.flatMap { (_, r) -> r.getOrDefault(emptyList()).filter { it.time == 0L || it.time in (now - 72 * SAAT)..(now + 15 * MIN) }.take(50).map(::kept) }
    val round = Round(now, front.map { it.link }, listOf(FeedState("Google", front.size, front.maxOfOrNull { it.time } ?: 0L,
        top.exceptionOrNull()?.let { (it.message ?: it.javaClass.simpleName).take(80) }.orEmpty())) + states)
    store.add(round, (front + latest).distinctBy { it.link })
    round
}
