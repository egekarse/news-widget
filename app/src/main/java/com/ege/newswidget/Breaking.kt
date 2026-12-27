package com.ege.newswidget

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import java.util.concurrent.TimeUnit

object Breaking {
    private const val CHANNEL = "breaking"
    private const val WORK = "breaking_news"
    private const val HOUR = 3_600_000L

    /** Words outlets put in front of breaking headlines, in each supported language. */
    private val MARKERS = listOf(
        "son dakika", "breaking", "última hora", "ultima hora", "eilmeldung",
        "dernière minute", "derniere minute", "ultim'ora", "ultimora",
    )

    private val STOP = setOf(
        "with", "from", "that", "this", "have", "after", "over", "about", "will", "says", "said", "into", "their",
        "more", "than", "been", "were", "what", "when", "where", "which", "while", "amid", "news", "live",
        "için", "olan", "daha", "sonra", "ilgili", "yeni", "açıklama", "nedeniyle", "kadar", "gibi", "oldu", "büyük",
        "para", "como", "este", "esta", "sobre", "tras", "pero", "desde", "entre", "años",
        "nach", "eine", "einen", "nicht", "über", "sich", "wird",
        "pour", "dans", "avec", "sont", "après", "plus",
        "della", "dopo", "sono", "alla", "nella", "anche",
    )

    fun norm(s: String) = s.replace('İ', 'i').lowercase(Locale.ROOT)

    private val markerRegex by lazy {
        val label = MARKERS.joinToString("|", "(?:", ")") { Regex.escape(it) }
        Regex("""^\W*$label(?:\s*haber(?:i|leri)?)?(?:\s*[:|!\-–—.]|\s*$)|[:|\-–—]\s*$label\s*$|[\[(]$label[\])]""")
    }
    private val wordSeparator = Regex("""[^\p{L}\p{N}]+""")

    /** A breaking label, not "son dakikada" in the middle of a sentence. */
    fun isMarked(title: String) = markerRegex.containsMatchIn(norm(title).trim())

    private val parties = setOf("mhp", "chp", "dem", "akp", "bbp", "ysp", "hdp")
    private val shortNames = parties + setOf("tff", "abd", "bm", "ysk", "msb")
    private val changes = setOf("ertele", "iptal", "değişt", "seçild", "sonuçl")
    private val calendarDate = Regex("""\b\d{1,2}\s+(?:ocak|şubat|mart|nisan|mayıs|haziran|temmuz|ağustos|eylül|ekim|kasım|aralık)\b""")

    private val magnitude = Regex("""(?<![\d.:,])([3-9][.,]\d)(?:['’]l[ıi]k|\s+büyüklüğünde(?:ki)?|\s+şiddetinde)\s+(?:bir\s+)?deprem""")
    private val locationSuffix = Regex("""['’](?:da|de|ta|te|ın|in|un|ün)(?:ki)?\b""")

    // Phrases between a city and the magnitude are not place names.
    private val quakeConnectors = Regex("""\b(?:meydana\s+gelen|yaşanan|kaydedilen|gerçekleşen|hissedilen)\b""")

    // Short places such as Van disappear from the general four-letter word index.
    // Keep both place and magnitude so a longer update can match without merging two different quakes.
    private fun quakeTerms(text: String): Set<String> {
        if ("deprem" !in text) return emptySet()
        val match = magnitude.find(text) ?: return emptySet()
        val prefix = text.take(match.range.first).replace(locationSuffix, " ").replace(quakeConnectors, " ")
        val places = wordSeparator.split(prefix).filter {
            it.length >= 3 && it !in STOP && it !in setOf("son", "dakika", "canlı", "afad", "ilçesinde", "açıklarında", "merkezli", "körfezi")
        }.takeLast(2)
        if (places.isEmpty()) return emptySet()
        return places.mapTo(mutableSetOf("mag:" + match.groupValues[1].replace(',', '.'))) { "place:$it" }
    }

    // "36 bin 521 lira", "36.521 TL" and "36521" are the same figure; years are not amounts.
    private val thousands = Regex("""(?<![\d.,])(\d{1,3})\s*bin\s*(\d{3})(?!\d)""")
    private val grouped = Regex("""(?<![\d.,])\d{1,3}(?:[.,]\d{3})+(?!\d)""")
    private val plain = Regex("""(?<![\d.,])\d{4,}(?![\d.,])""")
    private fun amounts(text: String): Set<String> = buildSet {
        thousands.findAll(text).forEach { add("num:" + (it.groupValues[1].toInt() * 1000 + it.groupValues[2].toInt())) }
        grouped.findAll(text).forEach { add("num:" + it.value.filter(Char::isDigit).trimStart('0')) }
        plain.findAll(text).forEach { m -> m.value.toLongOrNull()?.takeUnless { it in 1900..2099 }?.let { add("num:$it") } }
    }

    // The stage of a running story: a meeting, a rumour and the announcement are different alerts.
    private val stages = listOf(
        "announced" to Regex("belli oldu|açıklandı|açıkladı|lira oldu|liraya yükseldi|olarak belirlendi"),
        "meeting" to Regex("toplan"),
        "rumor" to Regex("kulis|iddia"),
    )

    private val death = Regex(
        """\b(?:öldü|ölümü|hayatını kaybetti|hayatını kaybeden|yaşamını yitirdi|hayata gözlerini yumdu|aramızdan ayrıldı|""" +
            """vefat|dies|died|dead at|passes away|passed away|muere|murió|fallece|falleció|ist tot|gestorben|verstorben|""" +
            """est mort|décédé|décès|è morto|è morta|overleden|avliden)\b"""
    )

    /** Keep short organisation names as anchors, even when the rest of the title is rephrased. */
    fun words(title: String): Set<String> {
        val text = norm(title)
        val words = wordSeparator.split(text).asSequence()
            .filter { (it.length >= 4 || it in shortNames) && it !in STOP }
            .map { if (it.startsWith("kurultay")) "kongre" else it.take(6) }.toMutableSet()
        words += quakeTerms(text)
        words += amounts(text)
        for ((kind, pattern) in stages) if (pattern.containsMatchIn(text)) words += "ev:$kind"
        // A death is worded many ways ("öldü", "hayatını kaybetti", "yaşamını yitirdi", "dies at 96").
        // The phrase counts once, so two different people's deaths don't look alike through its words.
        val deaths = death.findAll(text).toList()
        if (deaths.isNotEmpty()) {
            words += "act:death"
            for (m in deaths) wordSeparator.split(m.value).forEach { words -= it.take(6) }
        }
        if ("kongre" in words) {
            val date = calendarDate.find(text)?.value
            if ("tarihi" in words || date != null) words += "kongre-date"
            if (date != null) words += "date:$date"
        }
        return words
    }

    /** Whether two headlines look like the same story. */
    fun sameStory(a: Article, b: Article): Boolean {
        return sameStory(words(a.title), words(b.title))
    }

    internal fun sameStory(wa: Set<String>, wb: Set<String>) =
        wa.size >= 2 && wb.size >= 2 && similar(wa, wb)

    // Procedural phrases frequently recur across unrelated cases on the same day.
    private val boilerplate = setOf("yasa", "dışı", "bahis", "operas", "gözalt", "soruşt", "tutukl",
        "şüphel", "merkez", "açıkla", "dakika", "kararı", "resmi", "gazete", "yayıml", "gelişm",
        "bugün", "hakkın", "yöneti", "kredi", "yakala", "saldır", "ilinde", "ilçesi", "meydan",
        "tarihi", "belli", "kongre-date", "yapıla", "olağan", "yaşınd")
    private fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a == b) return true
        val common = a.intersect(b)
        if (a.any { it.startsWith("mag:") } && b.any { it.startsWith("mag:") }) {
            return common.any { it.startsWith("mag:") } && common.any { it.startsWith("place:") }
        }
        // A date announcement can appear as "MHP'de kurultay tarihi" or "MHP kongresi 7 Şubat'ta".
        // Don't conflate a different organiser, a postponement or the actual election with that announcement.
        if ("kongre" in common) {
            val organisers = a.intersect(parties)
            val other = b.intersect(parties)
            if (organisers.isNotEmpty() && other.isNotEmpty() && organisers != other) return false
            if (a.intersect(changes) != b.intersect(changes)) return false
            val firstDate = a.firstOrNull { it.startsWith("date:") }
            val secondDate = b.firstOrNull { it.startsWith("date:") }
            if (firstDate != null && secondDate != null && firstDate != secondDate) return false
            if ("kongre-date" in common && organisers.isNotEmpty() && organisers == other) return true
        }
        val stageA = a.filterTo(HashSet()) { it.startsWith("ev:") }
        val stageB = b.filterTo(HashSet()) { it.startsWith("ev:") }
        if (stageA.isNotEmpty() && stageB.isNotEmpty() && stageA.none { it in stageB }) return false
        val amountA = a.filterTo(HashSet()) { it.startsWith("num:") }
        val amountB = b.filterTo(HashSet()) { it.startsWith("num:") }
        if (amountA.isNotEmpty() && amountB.isNotEmpty() && amountA.none { it in amountB }) return false
        val core = common.count { it !in boilerplate && !it.startsWith("ev:") && !it.startsWith("num:") }
        if (core >= 1 && amountA.any { it in amountB }) return true
        if (core < 2) return false
        val ratio = common.size.toDouble() / (a.size + b.size - common.size)
        return common.size >= 4 || (common.size >= 3 && ratio >= 0.2) || ratio >= 0.33
    }

    private fun coreOverlap(a: Set<String>, b: Set<String>) =
        a.intersect(b).count { it !in boilerplate && !it.startsWith("ev:") && !it.startsWith("num:") }

    /**
     * Whether a headline joins a story. Outlets reword a story many ways, so it may match any headline already
     * in the group, as long as it still shares two real words with the story's first headline. That keeps a
     * chain of loosely related headlines about one person from turning into one story.
     */
    internal fun joins(terms: Set<String>, group: List<Set<String>>): Boolean {
        val anchor = group.first()
        if (similar(terms, anchor)) return true
        return coreOverlap(terms, anchor) >= 2 && group.drop(1).any { similar(terms, it) }
    }

    /** Groups headlines that look like the same story, in order. With keepAll, odd ones stand alone. */
    fun cluster(items: List<Article>, keepAll: Boolean = false): List<List<Article>> {
        val groups = mutableListOf<MutableList<Article>>()
        val members = mutableListOf<MutableList<Set<String>>>()
        val byWord = HashMap<String, MutableSet<Int>>()
        for (article in items) {
            val terms = words(article.title)
            if (terms.size < 2 && !keepAll) continue
            // A match shares at least two terms with the group. Check only plausible groups,
            // in original order so ties still go to the first matching story.
            val hits = HashMap<Int, Int>()
            if (terms.size >= 2) for (term in terms) {
                for (index in byWord[term].orEmpty()) hits[index] = (hits[index] ?: 0) + 1
            }
            val match = hits.asSequence().filter { it.value >= 2 && joins(terms, members[it.key]) }
                .minOfOrNull { it.key }
            val index = match ?: groups.size
            if (match != null) {
                groups[match].add(article)
                members[match].add(terms)
            } else {
                groups.add(mutableListOf(article))
                members.add(mutableListOf(terms))
            }
            if (terms.size >= 2) for (term in terms) byWord.getOrPut(term) { mutableSetOf() }.add(index)
        }
        return groups
    }

    // phone-only: the server build (server/) leaves this block out
    // Bound concurrent keyword searches across all followed countries.
    private val keywordSlots = kotlinx.coroutines.sync.Semaphore(3)
    internal val checking = Mutex()

    // end phone-only

    internal fun follows(title: String, word: String): Boolean {
        val term = norm(word).trim()
        if (term.isBlank()) return false
        val text = norm(title)
        var start = text.indexOf(term)
        while (start >= 0) {
            if (text.getOrNull(start - 1)?.isLetterOrDigit() != true &&
                text.getOrNull(start + term.length)?.isLetterOrDigit() != true) return true
            start = text.indexOf(term, start + 1)
        }
        return false
    }

    // phone-only: the server build (server/) leaves this block out
    /** [keep] gets the headlines this read, so the chosen categories' check needn't download them again. */
    suspend fun find(r: Region, s: AppSettings, now: Long, keep: (List<Article>) -> Unit = {}): List<List<Article>> = coroutineScope {
        val top = async { runCatching { Feeds.fetchTopic(r, topicOf("TOP")!!) }.getOrDefault(emptyList()) }
        val outlets = async { runCatching { Feeds.fetchLatest(r) }.getOrDefault(emptyList()) }
        val searches = s.alertWords.distinct().map { word ->
            async {
                keywordSlots.withPermit {
                    runCatching { Feeds.search(r, "\"$word\"", "1h") }.getOrDefault(emptyList())
                        .filter { follows(it.title, word) }.take(2)
                }
            }
        }
        keep(top.await() + outlets.await())
        candidates(top.await(), outlets.await(), searches.awaitAll().flatten(), s, now, r.lang)
    }

    // end phone-only

    internal fun alertKeys(a: Article): List<String> =
        listOf(norm(a.title).trim(), "url:" + AiSummary.key("alert", a.link))

    internal fun recentStories(s: AppSettings): List<Set<String>> =
        (s.notified.filterNot { it.startsWith("url:") }.takeLast(80) +
            s.digestSeen.filterNot { it.startsWith("url:") }.takeLast(12))
            .map { words(cleanTitle(it)) }

    internal fun candidates(top: List<Article>, outlets: List<Article>, tracked: List<Article>,
                            s: AppSettings, now: Long, language: String = "tr"): List<List<Article>> {
        val followed = tracked.map { it.link }.toSet()
        val front = top.take(if (s.sensitivity == Sensitivity.LOW) 6 else 10).map { it.link }.toSet()
        val eligible = (top + outlets + tracked).distinctBy { it.link }.filter {
            it.time >= s.alertsFrom && it.time in (now - HOUR)..(now + 5 * 60000L) && it.link.isNotBlank() && (if (it.link in followed) s.allows(it) else s.shows(it)) &&
                (it.link in followed || !Gundem.filler(cleanTitle(it.title)))
        }
        return cluster(eligible, keepAll = true).mapNotNull { group ->
            val matches = group.filter { a -> a.link in followed && (s.alertWords.isEmpty() || s.alertWords.any { follows(a.title, it) }) }
            val selection = matches.ifEmpty { AlertPriority.select(group, front, s, now, language) }
            selection.takeIf { it.isNotEmpty() }?.sortedByDescending { it.time }
        }
    }

    // phone-only: the server build (server/) leaves this block out
    @Volatile private var lastCheck = 0L
    // Resolve only the available slots, then fill gaps left by unusable or repeated lines.
    internal suspend fun prepareAlerts(
        stories: List<List<Article>>, room: Int, settings: AppSettings,
        resolve: suspend (List<Article>) -> Pair<Article, String>?,
    ): List<Pair<List<Article>, String>> = coroutineScope {
        val lines = (settings.notified + settings.digestSeen).toMutableSet()
        val result = mutableListOf<Pair<List<Article>, String>>()
        val queue = stories.take(room + 4).iterator()
        while (result.size < room && queue.hasNext()) {
            val batch = List(room - result.size) { if (queue.hasNext()) queue.next() else null }.filterNotNull()
            batch.map { story -> async {
                try {
                    resolve(story)?.let { (source, line) ->
                        (listOf(source) + story.filter { it.link != source.link }) to line
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { null }
            } }.awaitAll().filterNotNull().forEach { pair ->
                val (story, line) = pair
                if (line.isNotBlank() && settings.showsStory(story, story.first().copy(title = line)) &&
                    lines.add(norm(line))) result += pair
            }
        }
        result
    }

    fun checkNow(context: Context) {
        if (lastCheck != 0L && android.os.SystemClock.elapsedRealtime() - lastCheck < 90_000L) return
        lastCheck = android.os.SystemClock.elapsedRealtime()
        val request = androidx.work.OneTimeWorkRequestBuilder<BreakingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniqueWork("breaking_now", androidx.work.ExistingWorkPolicy.KEEP, request)
    }

    // end phone-only

    private val PREFIX = turkishRegex(
        "^\\s*(son dak[iİIı]ka|fla[sşŞ]|breaking( news)?|[úuÚU]ltima hora|eilmeldung|derni[eèÈ]re minute|ultim'?ora)\\s*(haber(i|leri)?)?\\s*[:|!\\-–—.]*\\s*")

    /** The headline without its "SON DAKİKA |" label. */
    fun cleanTitle(t: String): String = t.replace(PREFIX, "").trim().ifBlank { t }

    private val BAIT = turkishRegex("""\b(işte detaylar|merak edilen|haberimizde|bakın ne|neler söyledi|ne dedi|you won't|here's why)\b|(?:tarihi belli oldu|tarihi açıklandı|açıklaması|açıklama yaptı|açıklamalarda bulundu|detaylar)[.!…]*$|…$|\.{2,}$|\?""")

    private val unavailable = turkishRegex(
        """(?:metin|içerik|haber) (?:bulunamad|bulunmad|yok|sağlanmad|oluşturulam)|(?:no|missing) (?:article )?(?:text|content)|unable to summar|cannot summari|access denied|404 not found""")

    internal fun usableLine(line: String, headline: Boolean = true) = line.isNotBlank() &&
        !BAIT.containsMatchIn(line) && !unavailable.containsMatchIn(line) && !Gundem.filler(line) &&
        (!headline || !Gundem.vague(line))

    // phone-only: the server build (server/) leaves this block out
    suspend fun alertLine(story: List<Article>, home: Region): Pair<Article, String>? {
        var first: Pair<Article, String>? = null
        var stated: Pair<Article, String>? = null
        var teaser: Pair<Article, String>? = null
        for (a in story) {
            val title = cleanTitle(a.title)
            if (!usableLine(title)) continue
            // "Korkutan patlama: Valilik'ten açıklama geldi" says that something happened, not what: last resort.
            if (Digest.teaser(title)) { if (teaser == null) teaser = a to title; continue }
            if (Gundem.publicOutcome(title)) return a to title
            if (stated == null && AlertPriority.statesRegulation(title)) stated = a to title
            if (first == null) first = a to title
        }
        (stated ?: first)?.let { return it }
        teaser?.let { t -> story.firstNotNullOfOrNull { a -> bestSentence(a, a.summary, 165).takeIf { it.isNotBlank() && !Digest.teaser(it) }?.let { a to it } }
            ?.let { return it }; return t }
        // Keep the notification link and attribution tied to the selected sentence.
        for (a in story) {
            val line = bestSentence(a, a.summary, 165)
            if (line.isNotBlank()) return a to line
        }
        val a = story.firstOrNull() ?: return null
        return kotlinx.coroutines.withTimeoutOrNull(3500L) {
            val (source, result) = ArticleText.loadBest(a, emptyList(), home)
            val body = (result as? ReadResult.Text)?.paragraphs?.take(5) ?: return@withTimeoutOrNull null
            bestSentence(source, body.joinToString(" "), 165).takeIf { it.isNotBlank() }?.let { source to it }
        }
    }

    // end phone-only

    /**
     * The sentence that says the most: numbers, names and amounts count for it; questions and
     * teaser phrases count against it.
     */
    fun bestSentence(a: Article, text: String, max: Int = 95): String {
        val title = norm(cleanTitle(a.title))
        val clean = text.replace(PREFIX, "").replace(Regex("\\s+"), " ").trim()
        return Regex("(?<=[.!?])(?<!\\d\\.)\\s+").split(clean).map { it.trim() }
            // Only whole sentences short enough for a notification line; nothing is cut.
            .filter { it.length in 25..max && !title.contains(norm(it)) && it.last() in ".!”" && usableLine(it, headline = false) }
            .maxByOrNull { s ->
                val digits = Regex("\\d+").findAll(s).count()
                val names = s.split(' ').drop(1).count { w -> w.firstOrNull()?.isUpperCase() == true }
                val money = turkishRegex("lira|tl|dolar|euro|avro|%|yüzde|milyon|milyar").containsMatchIn(s)
                digits * 2 + names + (if (money) 2 else 0) + words(s).intersect(words(title)).size * 3
            }
            .orEmpty()
    }

    // phone-only: the server build (server/) leaves this block out
    fun schedule(context: Context) {
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val req = PeriodicWorkRequestBuilder<BreakingWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        WorkManager.getInstance(context).cancelUniqueWork("breaking_now")
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal suspend fun notify(context: Context, story: List<Article>, gist: String = "", following: Boolean = false, feedback: Boolean = false,
                                followed: String? = null) {
        val a = story.first()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.breaking_news), NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, a.link.hashCode(), OpenArticle.intent(context, a, reader = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val line = gist.ifBlank { cleanTitle(a.title) }
        // One format for every kind (Ege, Dec 27): the kind as the title, the whole headline as the text, no outlet.
        // A followed story's title is the word itself, as the person wrote it, with a capital first letter.
        val title = followed?.takeIf { following && it.isNotBlank() }?.let(NoticeFormat::wordTitle)
            ?: context.getString(R.string.breaking_news)
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line)
            .setStyle(Notification.BigTextStyle().bigText(line))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis()) // When the alert went out, not when the outlet published it.
            .setShowWhen(true)
            .brand(context)
        context.postNotice(a.link.hashCode(), n, if (following) NoticeKind.FOLLOWING else NoticeKind.BREAKING,
            listOf(a to line), feedback)
    }
    // end phone-only
}

// phone-only: the server build (server/) leaves this block out
class BreakingWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Decisions.current(applicationContext)) return Result.success()
        return try {
            scan()
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            android.util.Log.w("Breaking", "Scan failed: " + failure.javaClass.simpleName)
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    private suspend fun scan(): Result {
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        Feeds.custom = s.customMap()
        AiSummary.enabled = s.aiSummary
        ServerPush.sync(ctx, s)
        if (!s.onboarded || !s.breaking || !channelAllowed(ctx, "breaking")) return Result.success()
        val now = System.currentTimeMillis()
        val national = java.util.concurrent.ConcurrentHashMap<Region, List<Article>>()
        val groups = coroutineScope {
            s.breakingRegions.distinct().map { r -> async { Breaking.find(r, s, now) { national[r] = it } } }.awaitAll()
        }
        // Only now the lock: a server alert must not wait for the feeds above. What was shown meanwhile counts as told.
        val sent = Breaking.checking.withLock {
            val latest = ctx.appStore.data.first().appSettings()
            AlertDelivery.deliver(ctx, s.copy(notified = latest.notified, digestSeen = latest.digestSeen, alertTimes = latest.alertTimes), groups, now)
        }
        if (sent == 0) topics(ctx, national, now)
        return Result.success()
    }

    /** The chosen categories' big stories, as "Takip ettiklerim" under the category's name ([TopicAlerts]). */
    private suspend fun topics(ctx: Context, national: Map<Region, List<Article>>, now: Long) {
        val before = ctx.appStore.data.first().appSettings()
        val cal = java.util.Calendar.getInstance()
        fun open(s: AppSettings) = s.onboarded && s.breaking &&
            TopicAlerts.due(s.topicAlerts, cal, s.quietNights, s.alertTimes + s.highlightTimes + s.lastDigestAt)
        if (!open(before)) return
        val checks = ctx.getSharedPreferences("topic_checks", Context.MODE_PRIVATE)
        val chosen = TopicAlerts.chosen(before.topics)
        val next = TopicAlerts.next(chosen, before.topicAlerts, chosen.associate { it.id to checks.getLong(it.id, 0L) }, cal)
        if (next.isEmpty()) return
        val pages = coroutineScope {
            national.keys.flatMap { r -> next.map { t -> async { Triple(r, t, runCatching { Feeds.topicHeadlines(r, t) }.getOrNull()) } } }.awaitAll()
        }.filter { it.third != null }
        checks.edit().apply { pages.forEach { putLong(it.second.id, now) } }.apply()
        Breaking.checking.withLock {
            val s = ctx.appStore.data.first().appSettings()
            if (!open(s)) return
            val still = TopicAlerts.chosen(s.topics).mapTo(HashSet()) { it.id }
            val preferences = ctx.notificationPreferences(s.personalize)
            val (topic, entry) = pages.filter { it.second.id in still }.groupBy { it.first }.firstNotNullOfOrNull { (r, list) ->
                TopicAlerts.pick(list.associate { it.second to it.third.orEmpty() }, national[r].orEmpty(), s, now, preferences, r.lang)
            } ?: return
            ctx.editApp {
                it.copy(notified = it.notified + (entry.related.flatMap(Breaking::alertKeys) + Breaking.norm(entry.line)).distinct(),
                    topicAlerts = (it.topicAlerts + "$now|${topic.id}").takeLast(10))
            }
            Breaking.notify(ctx, listOf(entry.article) + entry.related.filter { it.link != entry.article.link }, entry.line, following = true,
                feedback = s.personalize, followed = topic.label(ctx))
        }
    }
}

internal object AlertDelivery {
    /**
     * The one way a breaking alert reaches the screen, whether the phone found the story or the server sent it:
     * same history, quiet nights, hourly limit, votes and muted words. Call it holding [Breaking.checking]. Returns how many.
     */
    suspend fun deliver(ctx: Context, s: AppSettings, groups: List<List<List<Article>>>, now: Long, pushed: PushStory? = null): Int {
        val seen = (s.notified + s.digestSeen).toHashSet()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val quiet = s.quietNights && (hour >= 23 || hour < 7)
        val fresh = mutableListOf<List<Article>>()
        // Stories already alerted, so the same story from another outlet doesn't alert again.
        val recent = Breaking.recentStories(s).toMutableList()
        for (region in groups) {
            for (story in region) {
                val keys = story.flatMap(Breaking::alertKeys)
                if (keys.any { it in seen }) continue
                val terms = story.map { Breaking.words(Breaking.cleanTitle(it.title)) }
                if (terms.none { words -> recent.any { Breaking.sameStory(words, it) } }) {
                    recent.addAll(terms)
                    fresh += story
                    seen += keys
                }
            }
        }
        // Prioritise time-sensitive developments and followed terms before routine syndication.
        // At night stories are only marked as seen, so the morning doesn't start with old alerts.
        val sentLastHour = s.alertTimes.count { now - it < 3_600_000L }
        val room = (s.alertsPerHour - sentLastHour).coerceAtLeast(0)
        val preferences = ctx.notificationPreferences(s.personalize && !quiet && room > 0 && fresh.isNotEmpty())
        val send = if (quiet) emptyList() else fresh.filter { preferences.allows(it, s) }
            .sortedWith(compareByDescending<List<Article>> { st ->
                st.any { a -> AlertPriority.decisive(a.title) }
            }.thenByDescending { st -> st.any { AlertPriority.isCritical(it.title) } }
                .thenByDescending { st -> preferences.score(st.first().title) }
                .thenByDescending { st -> st.any { Gundem.highImpact(it.title) } }
                .thenByDescending { st -> Gundem.sourceCount(st).coerceAtMost(4) }
                .thenByDescending { st -> st.maxOf { it.time } })
        val prepared = Breaking.prepareAlerts(send, room, s) {
            if (pushed != null) it.first() to pushed.line else Breaking.alertLine(it, s.home)
        }
        val latest = ctx.appStore.data.first().appSettings()
        if (!latest.onboarded || latest.alertsFrom != s.alertsFrom || !latest.breaking || !channelAllowed(ctx, "breaking") ||
            latest.alertWords != s.alertWords || latest.singleBreaking != s.singleBreaking ||
            latest.personalize != s.personalize || latest.sensitivity != s.sensitivity || latest.breakingRegions != s.breakingRegions) return 0
        val seenLines = (latest.notified + latest.digestSeen).toMutableSet()
        val eligible = prepared.filter { (story, line) ->
            val source = story.first()
            latest.showsStory(story) && latest.showsStory(story, source.copy(title = line)) && seenLines.add(Breaking.norm(line))
        }
            .take((latest.alertsPerHour - latest.alertTimes.count { now - it < 3_600_000L }).coerceAtLeast(0))
        val posted = eligible.map { it.first }
        // Rate-limited stories remain eligible until they expire.
        val handled = if (quiet) fresh else posted
        if (handled.isNotEmpty()) {
            ctx.editApp {
                it.copy(
                    notified = it.notified + handled.flatten().flatMap(Breaking::alertKeys) +
                        eligible.map { (_, line) -> Breaking.norm(line) }.filterNot { it in seen },
                    alertTimes = (it.alertTimes + posted.map { now }).filter { t -> now - t < 6 * 3_600_000L },
                )
            }
        }
        // Persist first: a worker stopped immediately after notify must not replay the alert.
        for ((story, line) in eligible) {
            val word = NoticeFormat.matchedWord(story, latest.alertWords)
            Breaking.notify(ctx, story, line, word != null, latest.personalize, followed = word)
        }
        return posted.size
    }
}
// end phone-only
