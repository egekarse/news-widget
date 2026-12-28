package com.ege.newswidget

import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.util.Calendar
import java.util.TimeZone

internal enum class Kind(val tr: String) { BREAKING("Son dakika"), TOPIC("Takip ettiklerim"), HIGHLIGHT("Öne çıkan"), DIGEST("Günün Özeti") }

internal class Sent(val kind: Kind, val at: Long, val line: String, val source: String, val outlets: Int, val links: Set<String>)

/** The stored news as a phone would have downloaded it at one moment. */
internal class View(private val store: Store) {
    private val rounds = store.rounds.sortedBy { it.at }

    fun at(t: Long): Pair<List<Article>, List<Article>> {
        val before = rounds.lastOrNull { it.at <= t }
        val after = rounds.firstOrNull { it.at > t }
        val seenBy = (after ?: before)?.at ?: return emptyList<Article>() to emptyList()
        val goneAfter = (before ?: after)!!.at
        val rows = store.rows.values.filter { r ->
            (r.a.time <= t + 5 * MIN) && r.first <= seenBy && r.last >= goneAfter &&
                // Published before the last look but not in the feed then: it came later, with an older time on it.
                (r.first <= t || before == null || r.a.time > before.at)
        }
        val here = rows.associateBy { it.a.link }
        val near = listOfNotNull(before, after).filter { it.top.isNotEmpty() }.minByOrNull { kotlin.math.abs(it.at - t) }
        val top = near?.top.orEmpty().mapNotNull { here[it]?.a }
        return top to rows.map { it.a }.sortedByDescending { it.time }
    }
}

/**
 * A phone with the app's default settings, living through the stored days. Every choice is the app's own function
 * (Breaking.candidates and prepareAlerts, Highlights.due and pick, Digest.choose). Only what surrounds them, the bodies of
 * BreakingWorker.scan, HighlightWorker and DigestWorker, is repeated here, because those need an Android phone;
 * tools/izleme/esas.sh notices when one of the three changes.
 */
internal class Phone(private val view: View, private val from: Long, private val language: String = "tr",
                     topics: List<String>? = null, private val pages: TopicView? = null) {
    var s = AppSettings(onboarded = true, alertsFrom = from).let { if (topics == null) it else it.copy(topics = topics) }
        private set
    val sent = mutableListOf<Sent>()
    /** The settings and history before each step, for asking later why a story did not go out. */
    val history = java.util.TreeMap<Long, AppSettings>()

    fun calendar(t: Long): Calendar = Calendar.getInstance(TimeZone.getTimeZone(ISTANBUL)).apply { timeInMillis = t }

    fun run(until: Long): Phone {
        var t = (from / (15 * MIN) + 1) * 15 * MIN
        while (t <= until) {
            history[t] = s
            val (top, outlets) = view.at(t)
            if (top.isNotEmpty() || outlets.isNotEmpty()) {
                breaking(top, outlets, t)
                if (pages != null) topics(outlets + top, pages, t)
                val c = calendar(t); val minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                val gundem by lazy { ranked(top, outlets, t) }
                if (minute in s.digestTimes) digest(gundem, t)
                if (minute % 30 == 0) highlight(gundem, t)
            }
            t += 15 * MIN
        }
        return this
    }

    /** Feeds.topWithOutlets on stored news. */
    fun ranked(top: List<Article>, outlets: List<Article>, t: Long) =
        Gundem.rank(top.filterNot { Gundem.filler(it.title) }, outlets, t, language)

    // The history lengths AppPrefs keeps.
    private fun keep(next: AppSettings) { s = next.copy(notified = next.notified.takeLast(600), digestSeen = next.digestSeen.takeLast(100)) }

    /** BreakingWorker.scan */
    private fun breaking(top: List<Article>, outlets: List<Article>, now: Long) = runBlocking {
        val seen = (s.notified + s.digestSeen).toHashSet()
        val hour = calendar(now).get(Calendar.HOUR_OF_DAY)
        val quiet = s.quietNights && (hour >= 23 || hour < 7)
        val fresh = mutableListOf<List<Article>>()
        val recent = Breaking.recentStories(s).toMutableList()
        for (story in Breaking.candidates(top, outlets, emptyList(), s, now, language)) {
            val keys = story.flatMap(Breaking::alertKeys)
            if (keys.any { it in seen }) continue
            val terms = story.map { Breaking.words(Breaking.cleanTitle(it.title)) }
            if (terms.none { words -> recent.any { Breaking.sameStory(words, it) } }) { recent.addAll(terms); fresh += story; seen += keys }
        }
        val room = (s.alertsPerHour - s.alertTimes.count { now - it < SAAT }).coerceAtLeast(0)
        val send = if (quiet) emptyList() else fresh.sortedWith(compareByDescending<List<Article>> { st -> st.any { AlertPriority.decisive(it.title) } }
            .thenByDescending { st -> st.any { AlertPriority.isCritical(it.title) } }.thenByDescending { st -> st.any { Gundem.highImpact(it.title) } }
            .thenByDescending { st -> Gundem.sourceCount(st).coerceAtMost(4) }.thenByDescending { st -> st.maxOf { it.time } })
        val prepared = Breaking.prepareAlerts(send, room, s) { story ->
            // With no usable headline the app opens the story's page; the replay has no pages, so it leaves the story out.
            if (story.none { Breaking.usableLine(Breaking.cleanTitle(it.title)) }) null else Breaking.alertLine(story, Region.TURKIYE)
        }
        val handled = if (quiet) fresh else prepared.map { it.first }
        if (handled.isNotEmpty()) keep(s.copy(
            notified = s.notified + handled.flatten().flatMap(Breaking::alertKeys) + prepared.map { (_, line) -> Breaking.norm(line) }.filterNot { it in seen },
            sentStories = s.sentStories + prepared.map { (_, line) -> "$now|${Breaking.norm(line)}" },
            alertTimes = (s.alertTimes + prepared.map { now }).filter { now - it < 6 * SAAT }))
        for ((story, line) in prepared) sent += Sent(Kind.BREAKING, now, line, story.first().source, Gundem.sourceCount(story), story.mapTo(HashSet()) { it.link })
    }

    private val topicRead = HashMap<String, Long>()
    /** Category pages downloaded, for the data they cost. */
    var topicReads = 0
        private set

    /** BreakingWorker.topics */
    private fun topics(national: List<Article>, pages: TopicView, now: Long) {
        val cal = calendar(now)
        if (now in s.alertTimes || !TopicAlerts.due(s.topicAlerts, cal, s.quietNights, s.alertTimes + s.highlightTimes + s.lastDigestAt)) return
        val next = TopicAlerts.next(TopicAlerts.chosen(s.topics), s.topicAlerts, topicRead, cal)
        next.forEach { topicRead[it.id] = now; topicReads++ }
        val (topic, e) = TopicAlerts.pick(next.associateWith { pages.at(it.id, now) }, national, s, now, language = language) ?: return
        keep(s.copy(notified = s.notified + (e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct(),
            sentStories = s.sentStories + "$now|${Breaking.norm(e.line)}",
            topicAlerts = (s.topicAlerts + "$now|${topic.id}").takeLast(10)))
        sent += Sent(Kind.TOPIC, now, "[${topic.id}] ${e.line}", e.article.source, Gundem.sourceCount(e.related), e.related.mapTo(HashSet()) { it.link })
    }

    /** Every digest and Öne çıkan decision with what went in, for the same rule in another app: kind, time, list, settings, whether big, outlets, lines. */
    var watch: ((Kind, Long, List<Article>, AppSettings, Boolean, Int, List<String>) -> Unit)? = null

    /** HighlightWorker */
    private fun highlight(gundem: List<Article>, now: Long) {
        val cal = calendar(now)
        val ordinary = Highlights.due(s.highlightTimes, cal, alerts = s.alertTimes + s.lastDigestAt)
        if (!ordinary && !Highlights.bigDue(s.highlightTimes, cal, others = s.alertTimes + s.lastDigestAt)) return
        val fresh = Highlights.minFresh(s.highlightTimes, cal)
        val e = Highlights.pick(gundem, s, now, language = language, big = !ordinary, fresh = fresh)
        watch?.invoke(Kind.HIGHLIGHT, now, gundem, s, !ordinary, fresh, listOfNotNull(e?.line))
        if (e == null) return
        keep(s.copy(notified = s.notified + (e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct(),
            sentStories = s.sentStories + "$now|${Breaking.norm(e.line)}",
            highlightTimes = (s.highlightTimes + now).filter { now - it < 48 * SAAT }))
        sent += Sent(Kind.HIGHLIGHT, now, e.line, e.article.source, Gundem.sourceCount(e.related), e.related.mapTo(HashSet()) { it.link })
    }

    /** DigestWorker */
    private fun digest(gundem: List<Article>, now: Long) {
        val list = Digest.choose(gundem, s, now, language = language, digest = true)
        watch?.invoke(Kind.DIGEST, now, gundem, s, false, 0, list.map { it.line })
        if (list.isEmpty()) return
        val keys = list.flatMap { it.related }.flatMap(Breaking::alertKeys) + list.map { Breaking.norm(it.line) }
        keep(s.copy(lastDigestAt = now, digestSeen = s.digestSeen + keys.distinct()))
        for (e in list) sent += Sent(Kind.DIGEST, now, e.line, e.article.source, Gundem.sourceCount(e.related), e.related.mapTo(HashSet()) { it.link })
    }
}

/**
 * Why a story did not go out. Nothing here knows the rules: the app's own functions are asked again with one thing
 * changed ("had it been on Google's first page", "with two more outlets"), and the change that helps is the reason.
 */
internal class Why(private val view: View, private val phone: Phone) {
    // The same moments are asked about for every story.
    private class Hour(val top: Set<String>, val all: List<Article>, val groups: List<List<Article>>)
    private val hours = HashMap<Long, Hour>()
    private fun hour(t: Long, s: AppSettings) = hours.getOrPut(t) {
        val (top, outlets) = view.at(t)
        val all = (top + outlets).distinctBy { it.link }.filter { it.time in (t - SAAT)..(t + 5 * MIN) && s.shows(it) }
        Hour(top.take(10).mapTo(HashSet()) { it.link }, all, Breaking.cluster(all.filterNot { Gundem.filler(Breaking.cleanTitle(it.title)) }, keepAll = true))
    }
    private class Row30(val gundem: List<Article>, val list: List<Digest.Entry>, val clean: List<Digest.Entry>)
    private val halves = HashMap<Long, Row30>()
    private fun half(t: Long, s: AppSettings) = halves.getOrPut(t) {
        val (top, outlets) = view.at(t)
        val gundem = phone.ranked(top, outlets, t)
        Row30(gundem, Digest.choose(gundem, s, t, language = "tr", limit = 60), Digest.choose(gundem, AppSettings(onboarded = true), t, language = "tr", limit = 60))
    }

    fun breaking(links: Set<String>, from: Long, until: Long): String {
        class Look(val t: Long, val s: AppSettings, val group: List<Article>, val front: Set<String>, val parts: Int, val filler: Int, val all: Int)
        val looks = phone.history.subMap(from, true, until, true).mapNotNull { (t, s) ->
            val hour = hour(t, s)
            val mine = hour.all.filter { it.link in links }
            val groups = hour.groups.filter { g -> g.any { it.link in links } }
            val best = groups.maxByOrNull { Gundem.sourceCount(it) } ?: return@mapNotNull null
            Look(t, s, best, hour.top, groups.size, mine.count { Gundem.filler(Breaking.cleanTitle(it.title)) }, Gundem.sourceCount(mine))
        }
        if (looks.isEmpty()) return "bir saatlik pencerede hiç uygun başlık yoktu"
        fun passes(l: Look, group: List<Article> = l.group, front: Set<String> = l.front) = AlertPriority.select(group, front, l.s, l.t, "tr").isNotEmpty()
        looks.firstOrNull { passes(it) }?.let { l ->
            val hour = phone.calendar(l.t).get(Calendar.HOUR_OF_DAY)
            return when {
                hour >= 23 || hour < 7 -> "kurala uydu ama gece sessizliğindeydi (${hhmm(l.t)})"
                l.s.alertTimes.count { l.t - it < SAAT } >= l.s.alertsPerHour -> "kurala uydu ama saatlik sınır doluydu (${hhmm(l.t)})"
                else -> "kurala uydu ama daha önce giden bir haberle aynı sayıldı ya da kullanılabilir başlığı yoktu (${hhmm(l.t)})"
            }
        }
        val l = looks.maxBy { Gundem.sourceCount(it.group) * 100 + it.group.count { a -> a.link in it.front } * 10 }
        val n = Gundem.sourceCount(l.group)
        val base = l.group.firstOrNull { Breaking.usableLine(Breaking.cleanTitle(it.title)) && Classify.of(it) == null }
        val everyone = l.group.mapTo(HashSet(l.front)) { it.link }
        fun more(k: Int, g: List<Article> = l.group) = g + (1..k).map { i -> (base ?: g.first()).let { it.copy(title = "${it.title} ek$i deneme$i", link = "x$i", source = "Deneme $i") } }
        fun known(g: List<Article>) = g.map { it.copy(title = Breaking.cleanTitle(it.title) + ", köprü çöktü") }
        val onFront = l.group.any { it.link in l.front }
        val needs = buildList {
            if (!onFront && passes(l, front = everyone)) add("Google'ın ilk 10 haberinde olsaydı")
            (1..4).firstOrNull { passes(l, more(it)) }?.let { add("aynı saatte $it yayın daha verseydi") }
            if (passes(l, known(l.group))) add("konusu kuralın kelime listesinde olsaydı")
            if (isEmpty()) {
                (1..4).firstOrNull { passes(l, more(it), everyone + (1..4).map { i -> "x$i" }) }?.let { add("Google'ın ilk 10'unda olup $it yayın daha verseydi") }
                if (passes(l, known(l.group), everyone)) add("Google'ın ilk 10'unda olup konusu kelime listesinde olsaydı")
            }
        }
        val sports = l.group.count { Classify.of(it) != null }
        return "en çok ${hhmm(l.t)} kontrolünde yaklaştı: bir saatte $n yayın, " + (if (onFront) "Google'ın ilk 10'unda" else "Google'ın ilk 10'unda değil") +
            (if (l.all > n) "; uygulama haberi ${l.parts} ayrı habere böldü (toplam ${l.all} yayın)" else "") +
            (if (l.filler > 0) "; ${l.filler} başlık dolgu sayıldı" else "") +
            (if (sports * 2 >= l.group.size) "; spor ya da magazin sayıldı, bilerek dışarıda" else "") +
            (if (base == null) "; hiçbir başlığı bildirime uygun bulunmadı" else "") +
            (if (needs.isNotEmpty()) ". Giderdi: " + needs.joinToString(", ya da ") else "")
    }

    /** Every half hour, how the story stood for Öne çıkan: outlets in its group and in the last four hours, its place, and what was open. */
    fun steps(links: Set<String>, from: Long, until: Long): List<String> = phone.history.subMap(from, true, until, true).filterKeys { it % (30 * MIN) == 0L }.mapNotNull { (t, s) ->
        val cal = phone.calendar(t)
        if (cal.get(Calendar.HOUR_OF_DAY) !in 9..21) return@mapNotNull null
        val now = half(t, s)
        val groups = now.list.filter { e -> e.related.any { it.link in links } }
        val free = when {
            Highlights.due(s.highlightTimes, cal, alerts = s.alertTimes + s.lastDigestAt) -> "açık (en az ${Highlights.minFresh(s.highlightTimes, cal)})"
            Highlights.bigDue(s.highlightTimes, cal, others = s.alertTimes + s.lastDigestAt) -> "yalnız büyük (en az ${Highlights.BIG_OUTLETS})"
            else -> "kapalı"
        }
        "${hhmm(t)} $free | " + if (groups.isEmpty()) "listede yok" else groups.joinToString(" + ") { e ->
            "${now.list.indexOf(e) + 1}. sıra, ${Gundem.sourceCount(e.related)} yayın, son 4 saatte ${Highlights.freshOutlets(e, t)}${if (Digest.weakIncident(e)) ", zayıf olay" else ""}: ${e.line.take(50)}" }
    }

    fun highlight(links: Set<String>, from: Long, until: Long): String {
        val steps = phone.history.subMap(from, true, until, true).filterKeys { it % (30 * MIN) == 0L }
        var ranked = false; var listed = false; var weak = 0; var few = false; var place = Int.MAX_VALUE; var ahead = ""; var blocked = false; var idle = Int.MAX_VALUE; var used = emptyList<Long>()
        for ((t, s) in steps) {
            val hour = phone.calendar(t).get(Calendar.HOUR_OF_DAY)
            if (hour !in 9..21) continue
            val now = half(t, s)
            if (now.gundem.none { it.link in links }) continue
            ranked = true
            val all = now.list
            val mine = all.firstOrNull { e -> e.related.any { it.link in links } }
            if (mine == null) {
                if (now.clean.any { e -> e.related.any { it.link in links } }) blocked = true
                continue
            }
            listed = true
            val outletsNow = Gundem.sourceCount(mine.related)
            if (Digest.weakIncident(mine)) { weak = maxOf(weak, outletsNow); continue }
            if (outletsNow < 3) { few = true; continue }
            val free = Highlights.due(s.highlightTimes, phone.calendar(t), alerts = s.alertTimes + s.lastDigestAt)
            val row = all.filterNot(Digest::weakIncident)
            val i = row.indexOf(mine)
            if (!free) { if (i < idle) { idle = i; used = s.highlightTimes.filter { dayOf(it) == dayOf(t) } }; continue }
            if (i < place) { place = i; ahead = row.firstOrNull()?.line.orEmpty() }
        }
        return when {
            !ranked -> "Gündem listesine girmedi"
            place in 1..59 -> "sırada en iyi ${place + 1}. oldu, önünde: $ahead"
            weak > 0 -> "kaza ya da afet haberi olarak zayıf sayıldı ($weak yayın; 5 yayın veya 3 can kaybı gerekiyor)"
            blocked && !listed -> "daha önce giden bir haberle aynı sayıldı"
            !listed -> "bildirime uygun başlığı yoktu"
            idle < Int.MAX_VALUE -> "o saatlerde yeni bir Öne çıkan gönderilemiyordu (o gün ${used.joinToString { hhmm(it) }} gitmişti); yer olsaydı sırada ${idle + 1}. olurdu"
            few -> "gönderilebilir saatlerde 3 yayına ulaşmamıştı"
            else -> "seçilmedi"
        }
    }
}
