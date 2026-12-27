package com.ege.newswidget

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

object Feeds {
    /** The user's own outlets, set from the settings by the app and the background jobs. */
    @Volatile var custom: Map<Region, List<Publisher>> = emptyMap()

    fun outlets(r: Region) = PUBLISHERS[r].orEmpty() + (if (r == Region.WORLD) ENGLISH_FEEDS["gundem"].orEmpty() else emptyList()) +
        custom[r].orEmpty()

    /** Every outlet the person added, in any language (Kaynaklarım). */
    fun mineOutlets() = custom.values.flatten().distinctBy { it.url }

    /**
     * Finds a news feed for a website the user typed: the feed the site itself points to, a usual
     * feed address, or else Google News for that site. Returns null if nothing has stories.
     */
    /** A found feed, and whether it has a story from the last two weeks (VG247's own feed stopped in June). */
    data class Found(val publisher: Publisher, val fresh: Boolean)

    suspend fun discover(input: String, r: Region): Publisher? = find(input, r)?.publisher

    suspend fun find(input: String, r: Region): Found? = withContext(Dispatchers.IO) {
        val host = input.trim().lowercase()
            .removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?')
            .removePrefix("www.")
        if (!host.contains('.') || host.any { it.isWhitespace() || it == '@' }) return@withContext null
        // An outlet the app already knows keeps its checked feed (GameSpot turns the usual addresses away).
        known(host)?.let { return@withContext Found(it, true) }
        var name = host
        val found = mutableListOf<String>()
        for (base in listOf("https://$host", "https://www.$host")) {
            val ok = runCatching {
                val doc = org.jsoup.Jsoup.parse(get(base), "$base/")
                found += doc.select("link[rel=alternate][type*=rss], link[rel=alternate][type*=atom]")
                    .map { it.absUrl("href") }.filter { it.startsWith("http") }
                val site = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim()
                    ?: doc.title().split(" | ", " - ", " – ", " — ").firstOrNull()?.trim()
                if (!site.isNullOrBlank() && site.length <= 40) name = site
            }.isSuccess
            if (ok) break
        }
        if (found.isEmpty()) found += listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/index.xml", "/atom.xml", "/feeds/mashup/",
            "/feeds/news/", "/rss/news.xml").map { "https://$host$it" }
        val now = System.currentTimeMillis()
        var stale: Publisher? = null
        for (u in found.distinct().take(9)) {
            // One more try on a slow answer; a feed whose newest story is weeks old (VG247's) stays a last resort.
            val stories = runCatching { parse(get(u), google = false) }.recoverCatching { parse(get(u), google = false) }.getOrNull().orEmpty()
            if (stories.isEmpty()) continue
            val newest = stories.maxOf { it.time }
            if (newest != 0L && newest < now - 14 * 24 * 3600_000L) { stale = stale ?: Publisher(name, u); continue }
            return@withContext Found(Publisher(name, u), true)
        }
        // The site's own feed is quiet or missing: Google News for the site, in whichever edition carries it.
        val (edition, recent) = searchSite("site:$host", "7d", r)
        if (recent.isNotEmpty()) Found(Publisher(name, "https://news.google.com/rss/search?q=" +
            URLEncoder.encode("site:$host when:7d", "UTF-8") + "&" + loc(edition)), true)
        else stale?.let { Found(it, false) }
    }

    /** The app's own outlet for a site, from every list, when the person types its address. */
    private fun known(host: String): Publisher? {
        val all = PUBLISHERS.values.flatten() + TRADE_FEEDS.values.flatten() + ENGLISH_FEEDS.values.flatten()
        return all.firstOrNull { p ->
            !p.url.startsWith("https://news.google.com/") &&
                runCatching { java.net.URI(p.url).host }.getOrNull()?.removePrefix("www.")?.removePrefix("feeds.")?.let { it == host } == true
        }
    }

    // shared with the server build (server/)
    private fun loc(r: Region) = "hl=${r.hl}&gl=${r.gl}&ceid=${r.ceid}"

    private fun googleUrl(r: Region, t: Topic): String {
        val search = t.keyword ?: t.queries?.let { it[r.lang] ?: it["en"] }
        return when {
            search != null ->
                "https://news.google.com/rss/search?q=" + URLEncoder.encode("$search when:2d", "UTF-8") + "&${loc(r)}"
            t.section != null -> "https://news.google.com/rss/headlines/section/topic/${t.section}?${loc(r)}"
            // No Google edition for Northern Cyprus: Turkish-language news about it.
            r == Region.KKTC && t.id == "TOP" ->
                "https://news.google.com/rss/search?q=" + URLEncoder.encode("(KKTC OR Lefkoşa OR \"Kıbrıs Türk\") when:1d", "UTF-8") + "&${loc(r)}"
            // "Top stories" for World means world news, not US news.
            r == Region.WORLD -> "https://news.google.com/rss/headlines/section/topic/WORLD?${loc(r)}"
            // Google's top stories for the country: the most popular news there.
            else -> "https://news.google.com/rss?${loc(r)}"
        }
    }

    // end shared

    /** All articles of one topic. "Latest" merges the country's own outlets, newest first. */
    private val requests = FeedRequests()

    // Keep HTTP requests concurrent but bound CPU and memory pressure during the first refresh.
    private val parseSlots = kotlinx.coroutines.sync.Semaphore(
        (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
    )
    // A cold start can queue dozens of publisher XML documents before the
    // country headlines arrive. Never put the first page behind that backlog.
    private val headlineSlot = kotlinx.coroutines.sync.Semaphore(1)
    private val outletSlots = kotlinx.coroutines.sync.Semaphore(8)

    private suspend fun rss(url: String, google: Boolean): List<Article> = Demo.content?.feed() ?:
        requests.load("$google|$url") {
            val priority = google && !url.contains("q=site%3A", ignoreCase = true)
            if (priority) {
                val xml = FeedWarmup.request { get(url, fast = true) }
                val slots = if (url.startsWith("https://news.google.com/rss?")) headlineSlot else parseSlots
                slots.withPermit { parse(xml, google = true, limit = 100) }
            } else FeedWarmup.request {
                outletSlots.withPermit {
                    val xml = get(url, fast = true)
                    parseSlots.withPermit { parse(xml, google, limit = if (google) 100 else 60) }
                }
            }
        }

    internal suspend fun fetchTopic(r: Region, t: Topic, international: Boolean = false,
                           sample: TopicSample? = null,
                           preview: ((List<Article>) -> Unit)? = null): List<Article> =
        when {
            t.id == MINE_TOPIC -> mine(preview)
            // English (davranis.md, 1): the international outlets for World, the English lists for the categories.
            r == Region.WORLD && t.id == WORLD_TOPIC -> sector(r, t, PUBLISHERS.getValue(Region.WORLD), sample, preview, english = true)
            t.id == WORLD_TOPIC -> world(international, sample, preview)
            t.id == LATEST -> fetchLatest(r, preview)
            r == Region.TURKIYE && t.id in TRADE_FEEDS -> sector(r, t, TRADE_FEEDS.getValue(t.id), sample, preview)
            r == Region.WORLD && t.id in ENGLISH_FEEDS -> sector(r, t, ENGLISH_FEEDS.getValue(t.id), sample, preview, english = true)
            else -> withContext(Dispatchers.IO) { rss(googleUrl(r, t), google = true) }
        }

    internal fun worldPublishers(international: Boolean): List<Publisher> =
        TRADE_FEEDS.getValue(WORLD_TOPIC) + if (international) outlets(Region.WORLD) else emptyList()

    // Fetch only the requested language pool. One slow or unavailable outlet must not hold up first paint.
    private suspend fun world(international: Boolean, sample: TopicSample?, preview: ((List<Article>) -> Unit)?): List<Article> = coroutineScope {
        val now = System.currentTimeMillis()
        val local = worldPublishers(false)
        val publishers = when {
            sample == null -> worldPublishers(international)
            international -> sample.select(local) + sample.select(outlets(Region.WORLD))
            else -> sample.select(local)
        }
        val feeds = publishers.map { source ->
            async(Dispatchers.IO) {
                try {
                    publisher(source).asSequence()
                        .filter { it.time == 0L || it.time in (now - 48 * 3600_000L)..(now + 900000L) }
                        .filterNot { Gundem.filler(it.title) }.take(12)
                        .map { it.copy(content = "") }.toList()
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
            }
        }.withPreview(preview = preview, checkpoint = preview.checkpoint { batches ->
            val pool = batches.flatten().distinctBy { it.link }.sortedByDescending { it.time }
            (Gundem.rank(emptyList(), pool, now) + pool).distinctBy { it.link }
        })
        check(feeds.any { it.isNotEmpty() }) { "No world feeds available" }
        withContext(Dispatchers.Default) {
            val pool = feeds.flatten().distinctBy { it.link }.sortedByDescending { it.time }
            val top = Gundem.rank(emptyList(), pool, now)
            (top + pool).distinctBy { it.link }
        }
    }


    /** The category's own Google feed alone, one download; it stays on its subject (TopicFilter, davranis.md 16). */
    internal suspend fun topicHeadlines(r: Region, t: Topic): List<Article> = withContext(Dispatchers.IO) {
        val english = r == Region.WORLD
        val search = if (english && t.id == "NATION") Topic("NATION", keyword = "Türkiye OR Turkey") else t
        rss(googleUrl(r, search), true).filter { (english || localHeadline(t.id, it)) && TopicFilter.fits(t.id, it, search = true) }
    }

    private val tradeSlots = kotlinx.coroutines.sync.Semaphore(5)

    private suspend fun sector(r: Region, t: Topic, all: List<Publisher>, sample: TopicSample?, preview: ((List<Article>) -> Unit)?,
                               english: Boolean = false) = coroutineScope {
        val publishers = sample?.select(all) ?: all
        // The English lists are each outlet's own section, so no Turkish headline check; "National" there is Türkiye in English.
        fun fits(a: Article) = english || localHeadline(t.id, a)
        val google = async(Dispatchers.IO) { runCatching { topicHeadlines(r, t) }.getOrDefault(emptyList()) }
        val now = System.currentTimeMillis()
        val direct = publishers.map { p ->
            async(Dispatchers.IO) {
                tradeSlots.withPermit {
                    runCatching { publisher(p) }.getOrDefault(emptyList()).asSequence()
                        .filter(::fits)
                        .filter { TopicFilter.fits(t.id, it, p.name) }
                        .filter { it.time in (now - 72 * 3600000L)..(now + 900000L) }

                        .take(6).map { it.copy(content = "") }.toList()
                }
            }
        }
        val feeds = (listOf(google) + direct).withPreview(preview = preview, checkpoint = preview.checkpoint(::interleave))
        check(feeds.any { it.isNotEmpty() }) { "No feeds for ${t.id}" }
        interleave(feeds)
    }

    // Keep small publishers visible alongside longer Google feeds.
    private fun interleave(feeds: List<List<Article>>) =
        (0 until feeds.maxOf { it.size }).flatMap { i -> feeds.mapNotNull { it.getOrNull(i) } }.distinctBy { it.link }

    /** Google News search, optionally limited to a time window like "1h". */
    suspend fun search(r: Region, q: String, window: String? = null): List<Article> = withContext(Dispatchers.IO) {
        Demo.content?.let { demo -> return@withContext demo.feed().filter { q.isBlank() || q.trim('"').lowercase() in it.title.lowercase() } }
        val term = if (window != null) "$q when:$window" else q
        FeedWarmup.request {
            parse(get("https://news.google.com/rss/search?q=" + URLEncoder.encode(term, "UTF-8") + "&" + loc(r)), google = true)
        }
    }

    /**
     * A site search in the Turkish edition, then the English one: Google's Turkish edition leaves out English sites
     * (Game Rant, VG247 answer only in the English one; feed check of Dec 26). Gives the edition that answered.
     */
    suspend fun searchSite(q: String, window: String? = null, first: Region = Region.TURKIYE): Pair<Region, List<Article>> {
        for (r in listOf(first, Region.TURKIYE, Region.WORLD).distinct()) {
            val got = runCatching { search(r, q, window) }.getOrDefault(emptyList())
            if (got.isNotEmpty()) return r to got
        }
        return first to emptyList()
    }

    internal suspend fun publisher(p: Publisher): List<Article> {
        val scope = p.siteScope()
        val stories = corrected(rss(p.url, google = p.url.startsWith("https://news.google.com/")), System.currentTimeMillis())
        return stories.asSequence().filter { scope == null || it.fromSite(scope) }
            .filterNot { it.title.startsWith("Mobile-Video Haber Detay") }
            .map { if (Demo.content != null) it else it.copy(source = p.name) }
            .filter { p.name != "Defence Turkey" || localHeadline("s:defense", it) }.toList()
    }

    /** Every outlet of the country at once; one that fails is skipped. */
    suspend fun fetchLatest(r: Region, preview: ((List<Article>) -> Unit)? = null): List<Article> = coroutineScope {
        val lists = outlets(r).map { p ->
            async(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    publisher(p).asSequence()
                        .filter { it.time == 0L || it.time in (now - 72 * 3600000L)..(now + 900000L) }
                        .take(50).toList()
                }.getOrDefault(emptyList())
            }
        }.withPreview(preview = preview, checkpoint = preview.checkpoint { batches ->
            batches.flatten().distinctBy { it.link }.sortedByDescending { it.time }
        })
        check(lists.any { it.isNotEmpty() }) { "No outlets answered for ${r.name}" }
        withContext(Dispatchers.Default) {
            lists.flatten().distinctBy { it.link }.sortedByDescending { it.time }
        }
    }

    /**
     * Older stories of some outlets (davranis.md, 10): the next page of each site's own feed where it has one
     * (?paged=N or ?page=N), else Google News for the site before [before]. Empty when nothing older comes.
     */
    suspend fun older(feeds: List<Publisher>, host: String, page: Int, before: Long): List<Article> = coroutineScope {
        val direct = feeds.filterNot { it.url.startsWith("https://news.google.com/") }.map { p ->
            async(Dispatchers.IO) {
                val sep = if ('?' in p.url) "&" else "?"
                for (param in listOf("paged", "page")) {
                    val got = runCatching { publisher(Publisher(p.name, p.url + sep + param + "=" + page)) }.getOrDefault(emptyList())
                        .filter { it.time in 1 until before }
                    if (got.isNotEmpty()) return@async got
                }
                emptyList()
            }
        }.awaitAll().flatten()
        if (direct.isNotEmpty() || host.isEmpty()) return@coroutineScope direct.distinctBy { it.link }
        // Google: twenty-odd stories a page, so each press goes a step further back from the oldest story shown.
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(before)
        val name = feeds.firstOrNull()?.name.orEmpty()
        // Google's Turkish edition leaves out English sites (GameRant), so the English one is asked when it has nothing.
        val q = "site:$host before:$day"
        searchSite(q).second.filter { it.time in 1 until before }.map { if (name.isEmpty()) it else it.copy(source = name) }.distinctBy { it.link }
    }

    /** Kaynaklarım: the person's own outlets in any language, newest first, the last week. */
    suspend fun mine(preview: ((List<Article>) -> Unit)? = null): List<Article> = coroutineScope {
        val now = System.currentTimeMillis()
        val lists = mineOutlets().map { p ->
            async(Dispatchers.IO) {
                runCatching { publisher(p) }.getOrDefault(emptyList()).asSequence()
                    .filter { it.time == 0L || it.time in (now - 7 * 24 * 3600000L)..(now + 900000L) }.take(50).toList()
            }
        }.withPreview(preview = preview, checkpoint = preview.checkpoint { batches ->
            batches.flatten().distinctBy { it.link }.sortedByDescending { it.time }
        })
        check(lists.any { it.isNotEmpty() }) { "No own outlets answered" }
        lists.flatten().distinctBy { it.link }.sortedByDescending { it.time }
    }

    /**
     * One page in the news language (davranis.md, 1): Türkiye, World (English) or both, the two lists taking turns.
     * Top stories keep each edition's own ranking before they mix.
     */
    suspend fun forLanguage(s: AppSettings, t: Topic, preview: ((List<Article>) -> Unit)? = null): List<Article> {
        suspend fun one(r: Region, show: ((List<Article>) -> Unit)?) =
            if (t.id == "TOP") topWithOutlets(r, show) else fetchTopic(r, t, s.international, preview = show)
        val editions = s.contentLanguage.editions
        if (editions.size == 1 || t.id == MINE_TOPIC || t.id == ForYou.ID) return one(editions.first(), preview)
        return coroutineScope {
            val lists = editions.mapIndexed { i, r ->
                async { runCatching { one(r, if (i == 0) preview else null) }.getOrDefault(emptyList()) }
            }.awaitAll()
            check(lists.any { it.isNotEmpty() }) { "No news for ${t.id}" }
            interleave(lists.filter { it.isNotEmpty() })
        }
    }

    /**
     * The country's top stories, each followed by the same story from the country's own outlets.
     * That gives the stories pictures, a free version to read, and "more outlets" on their cards.
     */
    /**
     * Gündem: only the day's important stories. Google's top list gives the order; how many of the country's own
     * outlets carry a story says how big it is. Service and search-bait headlines (exam guides, horoscopes, "is it a
     * holiday?") are left out, and so are showbiz and sports unless nearly everyone covers them. Without Google, the
     * stories several outlets carry stand in; never the outlets' raw latest list.
     */
    suspend fun topWithOutlets(r: Region, showEarly: ((List<Article>) -> Unit)? = null): List<Article> = coroutineScope {
        val shown = java.util.concurrent.atomic.AtomicBoolean()
        var top = emptyList<Article>()
        val local = async {
            val partial = mutableListOf<Article>()
            var received = 0
            val preview: ((List<Article>) -> Unit)? = if (showEarly == null) null else { batch ->
                if (!shown.get() && received < 8) {
                    partial += batch.take(18)
                    received++
                    if (received == 2 || received == 4 || received == 8) {
                        val snapshot = partial.toList()
                        launch {
                            val ranked = withContext(Dispatchers.Default) { Gundem.rank(emptyList(), snapshot) }
                            if (ranked.isNotEmpty() && shown.compareAndSet(false, true)) showEarly(ranked)
                        }
                    }
                }
            }
            val progress = if (preview != null && showEarly is FeedPreview) FeedPreview(preview) { articles ->
                val google = top
                val ranked = withContext(Dispatchers.Default) { Gundem.rank(google, articles) }
                if (ranked.isNotEmpty()) {
                    shown.set(true)
                    showEarly.update(ranked)
                }
            } else preview
            runCatching { fetchLatest(r, progress) }.getOrDefault(emptyList())
        }
        val front = runCatching { fetchTopic(r, topicOf("TOP")!!) }.getOrDefault(emptyList())
        val t = withContext(Dispatchers.Default) { fresh(front).filterNot { Gundem.filler(it.title) } }
        top = t
        if (showEarly != null && !shown.get() && t.isNotEmpty()) {
            val first = withContext(Dispatchers.Default) { Gundem.light(t) }
            if (first.isNotEmpty() && shown.compareAndSet(false, true)) showEarly(first)
        }
        // rank filters the outlet list on Default. Do not repeat that work on the UI thread.
        val o = local.await()
        withContext(Dispatchers.Default) { Gundem.rank(t, o, language = r.lang) }.ifEmpty { error("No news for ${r.name}") }
    }

    /**
     * Drops stories older than a day and a half, so a top list doesn't show yesterday's news,
     * unless that would leave fewer than [keep] stories (a quiet day or a slow outlet).
     */
    fun fresh(list: List<Article>, keep: Int = 12, hours: Int = 36): List<Article> {
        val cutoff = System.currentTimeMillis() - hours * 3_600_000L
        val f = list.filter { it.time == 0L || it.time >= cutoff }
        return if (f.size >= minOf(keep, list.size)) f else list
    }

    /** Takes articles from each topic in turn, skipping repeats. */
    /** Keeps the first headline of each story, in the original order. */
    internal fun onePerStory(list: List<Article>): List<Article> {
        val firsts = Breaking.cluster(list, keepAll = true).map { it.first() }.toSet()
        return list.filter { it in firsts }
    }

    suspend fun fetchMix(r: Region, topicIds: List<String>, count: Int, international: Boolean = false, keep: (Article) -> Boolean = { true }): List<Article> {
        // Topics download side by side, so the widget waits for the slowest feed rather than their sum.
        val lists = kotlinx.coroutines.coroutineScope {
            topicIds.mapNotNull { topicOf(it) }.map { t ->
                async { fresh(runCatching { fetchTopic(r, t, international) }.getOrDefault(emptyList()), keep = count) }
            }.awaitAll()
        }
        check(lists.any { it.isNotEmpty() }) { "No news for ${r.name}" }
        val out = LinkedHashMap<String, Article>()
        var i = 0
        // Gather extra, then keep one headline per story so the widget doesn't repeat it.
        while (out.size < count * 3 && lists.any { i < it.size }) {
            for (l in lists) {
                if (i < l.size && keep(l[i])) out.putIfAbsent(l[i].title.lowercase(), l[i])
            }
            i++
        }
        return onePerStory(out.values.toList()).take(count)
    }

    private fun get(u: String, fast: Boolean = false): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = if (fast) 4_000 else 10_000
        c.readTimeout = if (fast) 6_000 else 15_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Gozet")
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss zzz", "dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    )

    private fun parseDate(s: String, formats: MutableMap<String, SimpleDateFormat>): Long {
        // Hürriyet and Milliyet end their dates with a bare Z, which no date pattern reads.
        val t = s.trim().replace(bareZ, " GMT")
        if (t.isEmpty()) return 0L
        // ISO feeds used to throw on five RFC date patterns for every headline.
        if (t.getOrNull(4) == '-' && t.getOrNull(10) == 'T') {
            runCatching { java.time.Instant.parse(t).toEpochMilli() }.getOrNull()?.let { return it }
        }
        for (f in dateFormats) {
            runCatching { formats.getOrPut(f) { SimpleDateFormat(f, Locale.US).apply { isLenient = false } }.parse(t)?.time }
                .getOrNull()?.let { return it }
        }
        return 0L
    }

    private val bareZ = Regex("""\s+Z$""")

    /** CNN Türk labels Türkiye's time as GMT, which puts all its news three hours ahead. A feed can't report the future. */
    internal fun corrected(list: List<Article>, now: Long): List<Article> {
        val ahead = 3 * 3_600_000L
        val newest = list.maxOfOrNull { it.time } ?: return list
        return if (newest > now + 15 * 60_000L && newest - ahead <= now + 15 * 60_000L)
            list.map { if (it.time == 0L) it else it.copy(time = it.time - ahead) } else list
    }

    private val atomRoot = Regex("""<(?:[\w.-]+:)?feed(?:\s|>)""")

    // Atom uses links in href attributes and may include separate links for the
    // feed itself, the article and its media. Only alternate HTML links are news.
    private fun atom(xml: String): List<Article> {
        val doc = org.jsoup.Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val root = doc.children().firstOrNull { it.tagName().substringAfter(':') == "feed" } ?: return emptyList()
        val formats = mutableMapOf<String, SimpleDateFormat>()
        return root.children().asSequence().filter { it.tagName().substringAfter(':') == "entry" }.mapNotNull { item ->
            val fields = item.children().groupBy { it.tagName().substringAfter(':') }
            fun value(key: String): String = fields[key]?.firstOrNull()?.text().orEmpty()
            val title = flat(value("title"))
            if (title.isBlank()) return@mapNotNull null
            val links = fields["link"].orEmpty()
            val base = item.attr("xml:base").ifBlank { root.attr("xml:base") }
            val link = links.asSequence().filter {
                it.attr("rel") in setOf("", "alternate") &&
                    it.attr("type").substringBefore(';') in setOf("", "text/html", "application/xhtml+xml")
            }.mapNotNull linkNode@{ node ->
                val href = node.attr("href").trim().takeIf { it.isNotBlank() } ?: return@linkNode null
                runCatching { java.net.URI(base).resolve(href) }.getOrNull()
                    ?.takeIf { it.scheme in setOf("https", "http") && !it.host.isNullOrBlank() && it.userInfo == null }
            }.firstOrNull() ?: return@mapNotNull null
            val body = value("content")
            val desc = value("summary").ifBlank { body }
            val picture = links.firstOrNull {
                it.attr("rel") == "enclosure" && it.attr("type").startsWith("image/") && it.attr("href").startsWith("https://")
            }?.attr("href") ?: IMG.find(body + desc)?.groupValues?.get(1).orEmpty()
            val date = value("published").ifBlank { value("updated") }
            Article(title, link.toString(), "", parseDate(date, formats),
                org.jsoup.Jsoup.parseBodyFragment(desc).text().take(1200), body, picture)
        }.distinctBy { it.link }.toList()
    }

    /** Android's parser; tests put a plain JVM one with the same namespace handling here. */
    internal var pullParser: () -> XmlPullParser = { Xml.newPullParser() }

    private const val RSS1 = "http://purl.org/rss/1.0/"
    private val prefixes = mapOf(
        "http://purl.org/dc/elements/1.1/" to "dc", "http://purl.org/rss/1.0/modules/content/" to "content",
        "http://www.w3.org/2005/Atom" to "atom", "http://search.yahoo.com/mrss/" to "media",
    )

    /**
     * Android's parser reports names without their prefix, so media:title read as title and atom:link as link, and
     * Hürriyet's titles, TELE1's links and DW's dates were lost. The name is put back together from the namespace.
     */
    private fun tag(p: XmlPullParser): String {
        val ns = p.namespace.orEmpty()
        return when {
            ':' in p.name -> p.name
            ns.isEmpty() || ns == RSS1 -> p.name
            else -> (prefixes[ns] ?: "other") + ":" + p.name
        }
    }

    internal fun parse(xml: String, google: Boolean, limit: Int = Int.MAX_VALUE): List<Article> {
        // Anadolu Ajansı and Cumhuriyet start with a byte order mark, which the parser refuses.
        val text = xml.removePrefix("\uFEFF").trimStart()
        if (!google && atomRoot.containsMatchIn(text.take(4096))) return atom(text)
        val formats = mutableMapOf<String, SimpleDateFormat>()
        val p = pullParser()
        p.setInput(StringReader(normalizeFeedXml(text)))
        val out = mutableListOf<Article>()
        var inItem = false
        var title = ""; var link = ""; var source = ""; var date = ""; var desc = ""; var body = ""; var image = ""; var site = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            val name = if (ev == XmlPullParser.START_TAG || ev == XmlPullParser.END_TAG) tag(p) else ""
            if (ev == XmlPullParser.START_TAG && name == "item") {
                inItem = true; title = ""; link = ""; source = ""; date = ""; desc = ""; body = ""; image = ""; site = ""
            } else if (ev == XmlPullParser.START_TAG && inItem && name in IMAGE_TAGS) {
                val url = p.getAttributeValue(null, "url").orEmpty()
                val type = p.getAttributeValue(null, "type").orEmpty() + p.getAttributeValue(null, "medium").orEmpty()
                val isImage = type.isEmpty() || type.contains("image") || IMAGE_SUFFIX.containsMatchIn(url)
                if (image.isEmpty() && url.startsWith("https://") && isImage) image = url
            } else if (ev == XmlPullParser.START_TAG && inItem) {
                when (name) {
                    "title" -> title = p.nextText()
                    "link" -> p.nextText().takeIf { it.isNotBlank() }?.let { link = it }
                    // Milliyet gives the address only as an Atom link.
                    "atom:link" -> if (link.isBlank() && p.getAttributeValue(null, "rel").orEmpty() in setOf("", "alternate"))
                        link = p.getAttributeValue(null, "href").orEmpty()
                    "source" -> { site = p.getAttributeValue(null, "url").orEmpty(); source = p.nextText() }
                    "pubDate", "dc:date" -> if (date.isEmpty()) date = p.nextText()
                    "description" -> desc = runCatching { p.nextText() }.getOrDefault("")
                    // content:encoded is not read: Android never matched it, and TRT Haber puts only a teaser there,
                    // which the reader would show as the whole story. The reader opens the page instead.
                }
            } else if (ev == XmlPullParser.END_TAG && name == "item") {
                inItem = false
                if (title.isNotBlank() && link.isNotBlank()) {
                    val src = flat(source)
                    val t = flat(title)
                    val summary = if (google) "" else plain(desc).take(1200)
                    if (image.isEmpty() && !google) image = IMG.find(desc + body)?.groupValues?.get(1).orEmpty()
                    out += Article(if (google) cleanTitle(t, src) else t, link.trim(), src, parseDate(date, formats), summary, body, image, site)
                    if (out.size >= limit) break
                }
            }
            ev = p.next()
        }
        return out
    }

    private val IMAGE_TAGS = setOf("media:content", "media:thumbnail", "enclosure")
    private val IMG = turkishRegex("<img[^>]+src=[\"'](https://[^\"']+)[\"']")

    private val IMAGE_SUFFIX = turkishRegex("\\.(jpe?g|png|webp)")
    private val spaces = Regex("\\s+")
    private fun flat(s: String) = s.replace(spaces, " ").trim()

    fun plain(html: String): String =
        if ('<' !in html && '&' !in html) flat(html)
        else flat(htmlText(html).replace('\uFFFC', ' '))

    internal var htmlText: (String) -> String = { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString() }

    /** Google adds " - Source" to every title. */
    private fun cleanTitle(t: String, source: String): String {
        if (source.isNotEmpty() && t.endsWith(" - $source")) return t.dropLast(source.length + 3)
        val i = t.lastIndexOf(" - ")
        return if (i > 0) t.substring(0, i) else t
    }
}

// Only foreground screens request an intermediate ranking. Alerts and widgets
// always wait for the complete set, and a fast refresh never waits for a timer.
internal class FeedPreview(
    private val first: (List<Article>) -> Unit,
    val update: suspend (List<Article>) -> Unit,
) : (List<Article>) -> Unit {
    override fun invoke(batch: List<Article>) = first(batch)
}

private fun ((List<Article>) -> Unit)?.checkpoint(
    rank: (List<List<Article>>) -> List<Article>,
): (suspend (List<List<Article>>) -> Unit)? {
    val screen = this as? FeedPreview ?: return null
    return { batches -> screen.update(withContext(Dispatchers.Default) { rank(batches) }) }
}

// Deliver completed batches in the caller context. Keep publisher order for the final ranking.
internal suspend fun <T> List<kotlinx.coroutines.Deferred<List<T>>>.withPreview(
    checkpoint: (suspend (List<List<T>>) -> Unit)? = null,
    preview: ((List<T>) -> Unit)?,
): List<List<T>> = coroutineScope {
    if (preview == null) return@coroutineScope this@withPreview.awaitAll()
    val batches = MutableList<List<T>>(size) { emptyList() }
    val completed = kotlinx.coroutines.channels.Channel<Pair<Int, List<T>>>(capacity = size)
    for ((i, job) in this@withPreview.withIndex()) launch { completed.send(i to job.await()) }
    var interim: kotlinx.coroutines.Job? = null
    var ready = 0
    repeat(this@withPreview.size) {
        val (index, batch) = completed.receive()
        synchronized(batches) { batches[index] = batch }
        if (batch.isNotEmpty()) {
            preview(batch)
            ready++
            if (ready == 2 && checkpoint != null) {
                interim = launch {
                    kotlinx.coroutines.delay(650)
                    checkpoint(synchronized(batches) { batches.toList() })
                }
            }
        }
    }
    interim?.cancel()
    batches
}
