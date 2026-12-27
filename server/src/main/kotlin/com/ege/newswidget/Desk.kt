package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** Chooses a category's big story from its page. The rule itself is the app's; until the app has it, there is none. */
internal fun interface CategoryRule {
    /** [times]: when this category's earlier ones went out; [seen]: the keys of everything it already told. */
    fun pick(topic: String, page: List<Article>, times: List<Long>, seen: Set<String>, now: Long): Digest.Entry?
}

/**
 * Öne çıkan and the categories. Öne çıkan is chosen as a phone with the app's default settings would: the app's own
 * functions (Highlights.due and pick, Digest.choose) with the history such a phone would have. Because the limits are the
 * same for everyone, the server keeps to them too, and each phone then applies its owner's own history and choices.
 */
internal class Desk(private val region: Region, private val rule: CategoryRule? = null,
                    /** Another rhythm only for comparing with the phone's half-hourly check (Replay.day). */
                    private val every: Long = STEP, private val shift: Long = 0) {
    private var digestSeen = emptyList<String>()
    private var lastDigestAt = 0L
    private var highlightTimes = emptyList<Long>()
    private class Subject(var times: List<Long> = emptyList(), var seen: List<String> = emptyList())
    private val subjects = HashMap<String, Subject>()
    private var step = 0L

    fun json(): JSONObject = JSONObject().put("seen", JSONArray(digestSeen)).put("digest", lastDigestAt).put("times", JSONArray(highlightTimes))
        .put("subjects", JSONObject(subjects.mapValues { JSONObject().put("t", JSONArray(it.value.times)).put("s", JSONArray(it.value.seen)) }))

    fun load(o: JSONObject?) {
        digestSeen = o?.optJSONArray("seen").orEmpty().map { it.toString() }
        lastDigestAt = o?.optLong("digest") ?: 0L
        highlightTimes = o?.optJSONArray("times").orEmpty().map { (it as Number).toLong() }
        subjects.clear()
        o?.optJSONObject("subjects")?.let { s -> for (k in s.keySet()) s.getJSONObject(k).let { v ->
            subjects[k] = Subject(v.getJSONArray("t").map { (it as Number).toLong() }, v.getJSONArray("s").map { it.toString() }) } }
    }
    private fun JSONArray?.orEmpty(): Iterable<Any> = this ?: emptyList()

    /** The default phone's history: the breaking stories sent at the Normal frequency, the digests and Öne çıkan. */
    private fun phone(told: List<Told>) = told.filter { Sensitivity.NORMAL in it.levels }.sortedBy { it.first }.let { sent ->
        AppSettings(Sensitivity.NORMAL, sent.flatMap { it.keys + it.titles.map(Breaking::norm) }, digestSeen, lastDigestAt, highlightTimes,
            sent.map { it.levels.getValue(Sensitivity.NORMAL) })
    }

    /** True when the history changed and has to be saved, with what should go out. */
    fun decide(top: List<Article>, outlets: List<Article>, pages: () -> Map<String, List<Article>>, told: List<Told>, now: Long): Pair<Boolean, List<Decision>> {
        // Five-minute steps are enough for stories of the day, and keep the server's work small.
        if ((now - shift) / every == step) return false to emptyList()
        step = (now - shift) / every
        val clock = Calendar.getInstance(ZONE).apply { timeInMillis = now }
        val minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE)
        var changed = false
        val out = mutableListOf<Decision>()
        val ranked by lazy { Gundem.rank(top.filterNot { Gundem.filler(it.title) }, outlets, now, region.lang) }
        // Günün Özeti stays on the phone. Its usual hours are followed here only to know what most phones already said.
        if (DIGESTS.any { minute in it until it + 30 } && now - lastDigestAt > 60 * Source.MINUTE) {
            val lines = Digest.choose(ranked, phone(told), now, language = region.lang, digest = true)
            if (lines.isNotEmpty()) {
                digestSeen = (digestSeen + lines.flatMap { it.related }.flatMap(Breaking::alertKeys) + lines.map { Breaking.norm(it.line) }).distinct().takeLast(KEPT)
                lastDigestAt = now; changed = true
            }
        }
        val s = phone(told)
        val ordinary = Highlights.due(s.highlightTimes, clock, alerts = s.alertTimes)
        if (ordinary || Highlights.bigDue(s.highlightTimes, clock, others = s.alertTimes + s.lastDigestAt)) {
            val e = Highlights.pick(ranked, s, now, language = region.lang, big = !ordinary, fresh = Highlights.minFresh(s.highlightTimes, clock))
            if (e != null) {
                digestSeen = (digestSeen + e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct().takeLast(KEPT)
                highlightTimes = (highlightTimes + now).filter { now - it < 2 * DAY }
                changed = true
                out += decision(e, now, PushKind.HIGHLIGHT)
            }
        }
        if (rule != null) for ((topic, page) in pages()) {
            val had = subjects.getOrPut(topic) { Subject() }
            val e = rule.pick(topic, page, had.times, had.seen.toHashSet(), now) ?: continue
            had.times = (had.times + now).filter { now - it < 2 * DAY }
            had.seen = (had.seen + e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct().takeLast(KEPT)
            changed = true
            out += decision(e, now, PushKind.CATEGORY, topic)
        }
        return changed to out
    }

    private fun decision(e: Digest.Entry, now: Long, kind: PushKind, topic: String = ""): Decision {
        // Like a breaking story: the shown headline first, then one per outlet, direct links before Google's long ones.
        val rest = e.related.sortedWith(compareBy<Article> { "news.google.com" in it.link }.thenByDescending { it.time })
        val id = kind.code + java.lang.Long.toString(now / 1000, 36) + "-" + AiSummary.key("e", e.article.link).take(6)
        return Decision(null, PushStory(id, region, PushStory.category(e.line), now, Gundem.sourceCount(e.related), false, e.line,
            (listOf(e.article) + rest).distinctBy(Gundem::sourceKey), kind, Highlights.freshOutlets(e, now), topic), e.related, false, false, false)
    }

    companion object {
        const val STEP = 5 * Source.MINUTE
        private const val DAY = 24 * Source.HOUR
        private const val KEPT = 100 // As many as the phone keeps.
        private val DIGESTS = listOf(12 * 60, 21 * 60)
        private val ZONE = TimeZone.getTimeZone("Europe/Istanbul")
    }
}
