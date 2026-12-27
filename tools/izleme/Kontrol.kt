package com.ege.newswidget

import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * The second opinion. It groups headlines by how rare their words are that day and measures how fast and how widely a
 * story spread, so it knows none of the app's word lists, groups or thresholds and can catch what they miss.
 */
internal class Event(val rows: List<Row>, private val rounds: List<Round>) {
    val links = rows.mapTo(HashSet()) { it.a.link }
    private val seen = rows.map { it to at(it) }.sortedBy { it.second }
    val first = seen.first().second
    val last = seen.last().second
    /** Each outlet's first headline on it, in time order. */
    private val arrivals = seen.distinctBy { Gundem.sourceKey(it.first.a) }.map { it.second }
    val outlets = arrivals.size
    /** The most outlets that joined within any three hours. */
    val burst = arrivals.maxOf { s -> arrivals.count { it - s in 0..3 * SAAT } }
    fun joined(since: Long) = arrivals.count { it >= since }
    /** When the fourth outlet joined. */
    val spread: Long? = arrivals.getOrNull(3)
    val labelled = rows.filter { label.containsMatchIn(it.a.title.lowercase(Locale.forLanguageTag("tr"))) }.distinctBy { Gundem.sourceKey(it.a) }.size
    /** Best place in Google's top stories, and in how many collections it stood in the first ten. */
    val place = rounds.minOfOrNull { r -> r.top.indexOfFirst { it in links }.let { if (it < 0) 99 else it + 1 } } ?: 99
    val leading = rounds.count { r -> r.top.take(10).any { it in links } }
    val score = burst + (outlets - burst) * 0.3 + (11 - place).coerceAtLeast(0) * 0.4 + leading.coerceAtMost(4) * 0.5 + labelled * 0.7

    /** Big by reach alone. */
    val big get() = outlets >= 4 && (burst >= 6 || (place <= 5 && leading >= 2) || (labelled >= 3 && burst >= 4))

    /** The plainest headline: the one that shares most with the others. */
    val title: String by lazy {
        val words = rows.map { Kontrol.words(it.a.title) }
        val count = words.flatten().groupingBy { it }.eachCount()
        rows.indices.maxBy { i -> words[i].sumOf { count.getValue(it) - 1 }.toDouble() / (words[i].size + 3) - (if (rows[i].a.title.length > 110) 5 else 0) }
            .let { Breaking.cleanTitle(rows[it].a.title) }
    }

    companion object {
        private val label = Regex("""^\W*(son dakika|flaş|breaking)|son dakika\W*$""")
        /** When a phone could first have read it. */
        fun at(r: Row) = if (r.a.time in 1..r.first) r.a.time else r.first
    }
}

internal object Kontrol {
    private val split = Regex("""[^\p{L}\p{N}]+""")
    private val ending = Regex("""['’]\p{L}+""")

    fun words(title: String): Set<String> = title.lowercase(Locale.forLanguageTag("tr")).replace(ending, " ").replace("son dakika", " ")
        .split(split).filter { it.length >= 3 || it.firstOrNull()?.isDigit() == true }.mapTo(LinkedHashSet()) { it.take(5) }

    fun events(store: Store, from: Long, until: Long): List<Event> {
        val rows = store.rows.values.filter { Event.at(it) in from..until }.sortedBy(Event::at)
        val terms = rows.map { words(it.a.title) }
        val df = HashMap<String, Int>()
        terms.forEach { t -> t.forEach { df.merge(it, 1, Int::plus) } }
        fun idf(w: String) = ln((rows.size + 1.0) / df.getValue(w))
        val size = terms.map { t -> sqrt(t.sumOf { idf(it).let { x -> x * x } }) }
        val index = HashMap<String, MutableList<Int>>()
        val group = IntArray(rows.size) { it }
        val members = HashMap<Int, MutableList<Int>>()
        for (i in rows.indices) {
            val dots = HashMap<Int, Double>()
            for (w in terms[i]) { val x = idf(w); for (j in index[w].orEmpty()) if (Event.at(rows[i]) - Event.at(rows[j]) < 14 * SAAT) dots.merge(j, x * x, Double::plus) }
            // Close to at least two of a story's headlines (or to its only one), so a chain of near misses doesn't join two stories.
            val best = dots.entries.groupBy({ group[it.key] }, { it.value / (size[it.key] * size[i] + 1e-9) })
                .mapValues { (g, sims) -> val m = members.getValue(g).size; sims.sortedDescending().take(if (m >= 6) 3 else if (m >= 2) 2 else 1).let { it.sum() / (if (m >= 6) 3 else if (m >= 2) 2 else 1) } }
                .maxByOrNull { it.value }
            if (best != null && best.value >= (if (members.getValue(best.key).size == 1) 0.33 else 0.29)) group[i] = best.key
            members.getOrPut(group[i]) { mutableListOf() } += i
            terms[i].forEach { index.getOrPut(it) { mutableListOf() } += i }
        }
        // Headlines worded far apart ("yollar göle döndü", "yağış yaşamı etkiledi") end up in small groups of one event.
        // Two groups join when the words that all their headlines share are alike.
        class Part(val at: LongRange, val own: List<Int>) {
            val center: Map<String, Double> = HashMap<String, Double>().also { c ->
                own.forEach { i -> terms[i].forEach { w -> c.merge(w, idf(w) / size[i].coerceAtLeast(1e-9), Double::plus) } }
                val norm = sqrt(c.values.sumOf { it * it }); c.replaceAll { _, v -> v / norm }
            }
            fun near(o: Part) = o.at.first - at.last < 6 * SAAT && at.first - o.at.last < 6 * SAAT
            fun like(o: Part): Double { val (a, b) = if (center.size < o.center.size) center to o.center else o.center to center; return a.entries.sumOf { (w, v) -> v * (b[w] ?: 0.0) } }
        }
        fun part(own: List<Int>) = own.map { Event.at(rows[it]) }.let { t -> Part(t.min()..t.max(), own) }
        val parts = members.values.map(::part).sortedByDescending { it.own.size }.toMutableList()
        var i = 0
        while (i < parts.size && parts[i].own.size >= 2) {
            val mate = parts.indices.filter { it != i && parts[it].near(parts[i]) }.map { it to parts[i].like(parts[it]) }.maxByOrNull { it.second }
            if (mate != null && mate.second >= 0.34) {
                val joined = part(parts[i].own + parts[mate.first].own)
                parts[i] = joined; parts.removeAt(mate.first); if (mate.first < i) i--
            } else i++
        }
        val rounds = store.rounds.filter { it.at in from..until + 30 * MIN }
        return parts.map { p -> Event(p.own.map { rows[it] }, rounds) }
    }
}
