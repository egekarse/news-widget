package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** A story the server has already decided on, kept for a day so it never goes out twice. */
class Told(val id: String, val first: Long, val titles: MutableSet<String>, val keys: MutableSet<String>,
           val levels: MutableMap<Sensitivity, Long>,
           /** Chosen by the fast rule, and when the app's own rule agreed, if it ever did. */
           var fast: Boolean = false, var confirmed: Long = 0L) {
    val terms by lazy { titles.map(Breaking::words).toMutableList() }

    fun same(keys: Collection<String>, words: List<Set<String>>) =
        keys.any { it in this.keys } || words.any { w -> terms.any { Breaking.sameStory(w, it) } }

    fun learn(articles: List<Article>) {
        val known = terms // Built from the titles before new ones are added.
        for (a in articles) {
            keys += Breaking.alertKeys(a)
            if (titles.size < 24 && titles.add(Breaking.cleanTitle(a.title))) known += Breaking.words(Breaking.cleanTitle(a.title))
        }
    }

    fun json() = JSONObject().put("id", id).put("at", first).put("t", JSONArray(titles)).put("k", JSONArray(keys.toList().takeLast(80)))
        .put("s", JSONObject(levels.mapKeys { it.key.name })).put("f", fast).put("c", confirmed)

    companion object {
        fun of(o: JSONObject) = Told(o.getString("id"), o.getLong("at"), o.getJSONArray("t").mapTo(linkedSetOf()) { it.toString() },
            o.getJSONArray("k").mapTo(linkedSetOf()) { it.toString() },
            o.getJSONObject("s").let { s -> s.keySet().associateTo(mutableMapOf()) { Sensitivity.valueOf(it) to s.getLong(it) } },
            o.optBoolean("f"), o.optLong("c"))
    }
}

/** One decision: this story, to the phones that chose this frequency. */
internal class Decision(val level: Sensitivity?, val story: PushStory, val group: List<Article>, val night: Boolean, val held: Boolean, val fast: Boolean)

/** Chooses with the app's own rules. Holds no network or cloud code, so past days can be replayed through it. */
internal class Engine(private val region: Region, private val withFast: Boolean, val told: MutableList<Told> = mutableListOf()) {
    companion object {
        /** A brake for the server's own mistakes; each phone still applies its owner's hourly limit. */
        const val PER_HOUR = 6
        private const val DAY = 24 * Source.HOUR
        private val zone = ZoneId.of("Europe/Istanbul")
    }

    /**
     * A phone sees the news once in a while, the server every minute, so only the server can see how quickly
     * outlets pick a story up: several of them within minutes, at least one calling it breaking news. It doesn't
     * wait for Google's front page. Off unless FAST_RULE is on; the listening days show whether it earns its place.
     */
    internal fun fast(group: List<Article>, level: Sensitivity, now: Long): Boolean {
        val (outlets, window) = when (level) {
            Sensitivity.HIGH -> 3 to 10 * Source.MINUTE
            Sensitivity.NORMAL -> 3 to 6 * Source.MINUTE
            Sensitivity.LOW -> 5 to 15 * Source.MINUTE
        }
        // Coverage counts even where the headline itself is a teaser; a teaser is never the line that is shown.
        val reports = AlertPriority.reports(group, teasers = true).filter { now - it.time in -5 * Source.MINUTE..30 * Source.MINUTE }.sortedBy { it.time }
        if (reports.none { Breaking.isMarked(it.title) }) return false
        return reports.any { first -> Gundem.sourceCount(reports.filter { it.time - first.time in 0..window }) >= outlets }
    }

    private fun quick(outlets: List<Article>, level: Sensitivity, now: Long) =
        Breaking.cluster(outlets.filter { now - it.time in -5 * Source.MINUTE..Source.HOUR && !Gundem.filler(Breaking.cleanTitle(it.title)) })
            .filter { fast(it, level, now) }.map { AlertPriority.reports(it, teasers = true).sortedByDescending { a -> a.time } }

    fun decide(top: List<Article>, outlets: List<Article>, now: Long): List<Decision> {
        told.removeAll { now - it.first > DAY }
        val night = PushStory.quiet(Instant.ofEpochMilli(now).atZone(zone).hour)
        return Sensitivity.entries.reversed().flatMap { level ->
            val settings = AppSettings(level)
            val front = top.take(if (level == Sensitivity.LOW) 6 else 10).mapTo(HashSet()) { it.link }
            val chosen = Breaking.candidates(top, outlets, emptyList(), settings, now, region.lang).sortedWith(order).map { it to false }
            (chosen + if (withFast) quick(outlets, level, now).map { it to true } else emptyList()).mapNotNull { (group, fast) ->
                val keys = group.flatMap(Breaking::alertKeys)
                val known = told.firstOrNull { it.same(keys, group.map { a -> Breaking.words(Breaking.cleanTitle(a.title)) }) }
                if (known != null && level in known.levels) {
                    known.learn(group)
                    if (known.fast && !fast && known.confirmed == 0L) known.confirmed = now
                    return@mapNotNull null
                }
                // No usable headline yet: look again in the next round.
                val (lead, line) = line(group) ?: return@mapNotNull null
                val story = known ?: Told(java.lang.Long.toString(now / 1000, 36) + "-" + AiSummary.key("e", lead.link).take(6),
                    now, linkedSetOf(), linkedSetOf(), mutableMapOf(), fast).also { told += it }
                story.learn(group)
                val held = !AlertPriority.decisive(lead.title) && told.count { t -> t.levels[level]?.let { now - it in 0 until Source.HOUR } == true } >= PER_HOUR
                story.levels[level] = now
                // The headline that is shown first, then one per outlet; direct links before Google's long ones.
                val rest = group.sortedWith(compareBy<Article> { "news.google.com" in it.link }.thenByDescending { it.time })
                val articles = (listOf(lead) + rest).distinctBy(Gundem::sourceKey)
                Decision(level, PushStory(story.id, region, PushStory.category(line), now, Gundem.sourceCount(group),
                    group.any { it.link in front }, line, articles), group, night, held, fast)
            }
        }
    }

    // The same order in which the phone spends its hourly allowance.
    private val order = compareByDescending<List<Article>> { st -> st.any { AlertPriority.decisive(it.title) } }
        .thenByDescending { st -> st.any { AlertPriority.isCritical(it.title) } }
        .thenByDescending { st -> st.any { Gundem.highImpact(it.title) } }
        .thenByDescending { st -> Gundem.sourceCount(st).coerceAtMost(4) }
        .thenByDescending { st -> st.maxOf { it.time } }

    /** Like Breaking.alertLine: a whole headline, or a whole sentence from a feed's own summary. */
    private fun line(story: List<Article>): Pair<Article, String>? {
        val lines = story.map { it to Breaking.cleanTitle(it.title) }.filter { Breaking.usableLine(it.second) }
        val (teasers, usable) = lines.partition { Digest.teaser(it.second) }
        usable.firstOrNull { Gundem.publicOutcome(it.second) }?.let { return it }
        usable.firstOrNull { AlertPriority.statesRegulation(it.second) }?.let { return it }
        usable.firstOrNull()?.let { return it }
        // "Korkutan patlama: Valilik'ten açıklama geldi" says that something happened, not what: last resort.
        teasers.firstOrNull()?.let { t -> return story.firstNotNullOfOrNull { a ->
            Breaking.bestSentence(a, a.summary, 165).takeIf { it.isNotBlank() && !Digest.teaser(it) }?.let { a to it } } ?: t }
        for (a in story) Breaking.bestSentence(a, a.summary, 165).takeIf { it.isNotBlank() }?.let { return a to it }
        return null
    }
}
