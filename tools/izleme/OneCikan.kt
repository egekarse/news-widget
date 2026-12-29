package com.ege.newswidget

import java.time.LocalDate

/**
 * The feed's top story over the stored days (Ege, Dec 29: the hour should be fluid): today's rule (most outlets in two
 * hours) next to Featured.choose with a few balances, on a phone that refreshes Gündem every 15 minutes.
 * Usage: IzlemeKt onecikan DATA
 */
internal object OneCikan {
    /** The rule of 1031, kept here to compare. */
    fun old(stories: List<List<Article>>, now: Long): List<Article>? {
        if (stories.size < 2) return stories.firstOrNull()
        val usable = stories.filterNot { Gundem.filler(Breaking.cleanTitle(it.first().title)) }
        fun outlets(story: List<Article>, window: Long) = Gundem.sourceCount(story.filter { it.time > 0L && now - it.time in 0..window })
        fun best(window: Long, least: Int) = usable.map { it to outlets(it, window) }.filter { it.second >= least }
            .maxWithOrNull(compareBy<Pair<List<Article>, Int>> { it.second }.thenBy { p -> p.first.maxOf { it.time } })?.first
        return best(2 * SAAT, 3) ?: best(24 * SAAT, 2) ?: stories.first()
    }

    class Step(val t: Long, val story: List<Article>)

    private fun title(s: List<Article>) = Breaking.cleanTitle(s.first().title).take(70)
    private fun same(a: List<Article>, b: List<Article>) = a.any { x -> b.any { it.link == x.link } }

    /** Consecutive steps on the same story. */
    private fun stints(steps: List<Step>): List<Pair<Step, Long>> {
        val out = mutableListOf<Pair<Step, Long>>()
        var start = steps.firstOrNull() ?: return out
        for (i in 1 until steps.size) if (!same(steps[i].story, steps[i - 1].story)) {
            out += start to steps[i].t - start.t; start = steps[i]
        }
        out += start to steps.last().t + 15 * MIN - start.t
        return out
    }

    private fun summary(name: String, steps: List<Step>): String {
        val s = stints(steps)
        val minutes = s.map { it.second / MIN }.sorted()
        // A story that comes back within an hour after losing the top: the flicker the balance should avoid.
        val back = (2 until s.size).count { i -> same(s[i].first.story, s[i - 2].first.story) && s[i - 1].second <= SAAT }
        return "%-26s değişim %3d  süre: ortanca %4d dk, en uzun %4d dk  1 saat içinde geri dönen %2d"
            .format(name, s.size - 1, minutes.getOrElse(minutes.size / 2) { 0 }, minutes.maxOrNull() ?: 0, back)
    }

    fun run(data: java.io.File): String = buildString {
        val dir = java.io.File(data, "kayit")
        val days = dir.listFiles().orEmpty().filter { it.name.endsWith(".haber.tsv") }
            .mapNotNull { runCatching { LocalDate.parse(it.name.take(10)) }.getOrNull() }.distinct().sorted()
        val balances = listOf(
            "önerilen" to Featured.BALANCE,
            "yarılanma 45 dk" to Featured.BALANCE.copy(half = 45 * MIN),
            "yarılanma 90 dk" to Featured.BALANCE.copy(half = 90 * MIN),
            "geçmek kolay (1,1 kat)" to Featured.BALANCE.copy(ratio = 1.1f, extra = 0.2f),
            "geçmek zor (1,5 kat)" to Featured.BALANCE.copy(ratio = 1.5f, extra = 1f),
            "sakin saatte 2 saat" to Featured.BALANCE.copy(rest = 0.25f),
            "sakin saatte 5 saat" to Featured.BALANCE.copy(rest = 0.03f),
            "hafızasız" to null,
        )
        for (d in days) {
            val store = Store(dir).read(d.minusDays(1), d)
            val rounds = store.rounds.filter { dayOf(it.at) == d }.sortedBy { it.at }
            if (rounds.isEmpty()) continue
            val view = View(store)
            val from = (rounds.first().at / (15 * MIN) + 1) * 15 * MIN; val to = rounds.last().at
            val lists = generateSequence(from) { it + 15 * MIN }.takeWhile { it <= to }.mapNotNull { t ->
                val (top, outlets) = view.at(t)
                val ranked = Gundem.rank(top.filterNot { Gundem.filler(it.title) }, outlets, t, "tr")
                if (ranked.isEmpty()) null else t to SortMode.TOP.orderStories(Breaking.cluster(ranked.distinctBy { it.link }, keepAll = true))
            }.toList()
            appendLine("===== $d  (${hhmm(from)}-${hhmm(to)}, ${lists.size} yenileme)")
            val oldSteps = lists.mapNotNull { (t, g) -> old(g, t)?.let { Step(t, it) } }
            appendLine(summary("bugünkü kural (2 saat)", oldSteps))
            val results = balances.map { (name, b) ->
                var held = emptySet<String>()
                name to lists.map { (t, g) ->
                    val c = Featured.choose(g, t, if (b == null) emptySet() else held, b ?: Featured.BALANCE)
                    held = c.held; Step(t, c.stories.first())
                }
            }
            for ((name, steps) in results) appendLine(summary(name, steps))
            val chosen = results.first().second
            appendLine("-- önerilen dengede başa gelenler (başladığı saat, kaldığı süre, o andaki ağırlık / 6 saatte yazan kaynak)")
            for ((st, len) in stints(chosen)) appendLine("  ${hhmm(st.t)}  %4d dk  %4.1f / %2d  ${title(st.story)}"
                .format(len / MIN, Featured.weight(st.story, st.t), Gundem.sourceCount(st.story.filter { st.t - it.time in 0..6 * SAAT })))
            appendLine("-- bugünkü kuralla başa gelenler")
            for ((st, len) in stints(oldSteps)) appendLine("  ${hhmm(st.t)}  %4d dk  ${title(st.story)}".format(len / MIN))
            appendLine("-- ikisinin ayrıldığı saatler (tam saatler)")
            for (i in chosen.indices) {
                val n = chosen[i]; val o = oldSteps.firstOrNull { it.t == n.t } ?: continue
                if (n.t % SAAT == 0L && !same(n.story, o.story)) appendLine("  ${hhmm(n.t)}  bugün: ${title(o.story)}\n         yeni:  ${title(n.story)}")
            }
        }
        // Small categories: the same balance on the stored category pages.
        val topics = runCatching { TopicStore(dir).read(days.first(), days.last()) }.getOrNull() ?: return@buildString
        val pages = TopicView(topics)
        for (topic in listOf("SPORTS", "TECHNOLOGY", "s:gaming", "s:aviation")) for (d in days.takeLast(2)) {
            val from = d.start() + 7 * SAAT; val to = minOf(d.start() + 24 * SAAT, days.last().plusDays(1).start())
            var held = emptySet<String>()
            val steps = generateSequence(from) { it + 30 * MIN }.takeWhile { it < to }.mapNotNull { t ->
                val g = Breaking.cluster(pages.at(topic, t).distinctBy { it.link }, keepAll = true)
                if (g.size < 2) null else Featured.choose(g, t, held).also { held = it.held }.stories.first().let { Step(t, it) }
            }.toList()
            if (steps.isEmpty()) continue
            appendLine(summary("$topic $d", steps))
            appendLine(summary("  bugünkü kuralla", generateSequence(from) { it + 30 * MIN }.takeWhile { it < to }.mapNotNull { t ->
                val g = Breaking.cluster(pages.at(topic, t).distinctBy { it.link }, keepAll = true)
                if (g.size < 2) null else old(g, t)?.let { Step(t, it) } }.toList()))
            stints(steps).take(8).forEach { (st, len) -> appendLine("    ${hhmm(st.t)} %4d dk  %4.1f  ${title(st.story)}".format(len / MIN, Featured.weight(st.story, st.t))) }
        }
    }
}
