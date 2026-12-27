package com.ege.newswidget

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Plays saved feeds minute by minute, as if each headline appeared at the time its outlet gave it. */
internal object Replay {
    private val clock = DateTimeFormatter.ofPattern("dd MMM HH:mm").withZone(ZoneId.of("Europe/Istanbul"))
    fun time(t: Long): String = clock.format(Instant.ofEpochMilli(t))

    fun read(file: String) = File(file).readLines().mapNotNull { l ->
        val f = l.split('\t')
        if (f.size < 4) null else Article(f[0], f[1], f[2], f[3].toLongOrNull() ?: 0L, f.getOrElse(4) { "" }, site = f.getOrElse(6) { "" })
    }

    fun run(top: List<Article>, outlets: List<Article>, hours: Int, print: (String) -> Unit = ::println): List<Pair<Long, Decision>> {
        val engine = Engine(Region.TURKIYE, withFast = true)
        val end = (top + outlets).maxOf { it.time }
        val out = mutableListOf<Pair<Long, Decision>>()
        var now = end - hours * Source.HOUR
        while (now <= end + Source.MINUTE) {
            // The saved front page is one moment's; its order is used for the whole period.
            for (d in engine.decide(top.filter { it.time <= now }, outlets.filter { it.time <= now }, now)) {
                out += now to d
                print("${time(now)} ${d.level!!.name.padEnd(6)} ${d.story.outlets} kaynak${if (d.story.front) " ön sayfa" else ""}${if (d.night) " gece" else ""}${if (d.held) " TUTULDU" else ""}${if (d.fast) " HIZ" else ""} | ${d.story.line}")
            }
            now += Source.MINUTE
        }
        return out
    }

    /**
     * A day of the news watch (branch haber-takibi, folder kayit) through Son dakika and Öne çıkan, and how much later a
     * phone that looks every half hour finds the same Öne çıkan stories. The view of a moment is the one of tools/izleme.
     */
    fun day(dir: File, day: String) {
        class Row(val a: Article, val first: Long, val last: Long)
        val rows = File(dir, "$day.haber.tsv").readLines().map { it.split('\t') }.filter { it.size >= 7 }
            .map { f -> Row(Article(f[4], f[5], f[3], f[2].toLong() * 1000, site = f[6]), f[0].toLong() * 1000, f[1].toLong() * 1000) }
        val rounds = File(dir, "$day.ilk.tsv").readLines().map { it.split('\t') }.associate { it[0].toLong() * 1000 to it.drop(1) }.toSortedMap()
        fun view(t: Long): Pair<List<Article>, List<Article>> {
            val before = rounds.keys.lastOrNull { it <= t }; val after = rounds.keys.firstOrNull { it > t }
            val here = rows.filter { r -> r.a.time <= t && r.first <= (after ?: before!!) && r.last >= (before ?: after!!) &&
                (r.first <= t || before == null || r.a.time > before) }
            val links = here.associateBy { it.a.link }
            val near = listOfNotNull(before, after).filter { rounds.getValue(it).isNotEmpty() }.minByOrNull { kotlin.math.abs(it - t) }
            return rounds[near].orEmpty().mapNotNull { links[it]?.a } to here.map { it.a }.sortedByDescending { it.time }
        }
        val start = java.time.LocalDate.parse(day).atStartOfDay(ZoneId.of("Europe/Istanbul")).toInstant().toEpochMilli()
        val end = minOf(rounds.lastKey(), start + 24 * Source.HOUR - 1)
        // Each category's own Google feed: which stories it had is known from the evening, when it was read, and their times are the outlets'.
        val feeds = File(dir, "$day.konu.tsv").takeIf { it.exists() }?.readLines().orEmpty().map { it.split('\t') }.filter { it.size >= 8 && it[3] == "g" }
            .groupBy({ it[2] }, { f -> Article(f[7], f[6], f[5], f[4].toLong() * 1000, site = f.getOrElse(8) { "" }) })
        fun subjects(t: Long) = feeds.mapValues { (_, l) -> l.filter { it.time <= t } }
        fun play(every: Long, shift: Long): List<Pair<Long, Decision>> {
            val engine = Engine(Region.TURKIYE, withFast = false); val desk = Desk(Region.TURKIYE, every = every, shift = shift)
            val out = mutableListOf<Pair<Long, Decision>>()
            var now = start
            while (now <= end) {
                val (top, all) = view(now)
                engine.decide(top, all, now).filter { it.level == Sensitivity.NORMAL }.forEach { out += now to it }
                desk.decide(top, all, { if (every == Desk.STEP) subjects(now) else emptyMap() }, engine.told, now).second.forEach { out += now to it }
                now += Desk.STEP
            }
            return out
        }
        val began = System.nanoTime(); val server = play(Desk.STEP, 0)
        println("Sunucunun günü ${(System.nanoTime() - began) / 1_000_000_000} sn")
        server.forEach { (t, d) -> println("SUNUCU ${time(t)} ${d.story.kind} ${d.story.subject} ${d.story.outlets} yayın, son 4 saatte ${d.story.fresh}, ${PushStory.size(d.story.data())} bayt, ${PushStory.parse(d.story.data())?.articles?.size} başlık | ${d.story.line}") }
        for (shift in listOf(5L, 15L, 25L)) play(30 * Source.MINUTE, shift * Source.MINUTE).filter { it.second.story.kind == PushKind.HIGHLIGHT }.forEach { (t, d) ->
            val links = d.group.mapTo(HashSet()) { it.link }
            val same = server.firstOrNull { (_, s) -> s.group.any { it.link in links } }
            println("TELEFON +$shift ${time(t)} | ${d.story.line} | " + (same?.let { "sunucudan ${(t - it.first) / 60_000} dk sonra" } ?: "sunucuda yok"))
        }
        // The phone's own check of its categories: every 15 minutes, each category once an hour (BreakingWorker).
        for (choice in listOf(listOf("SPORTS"), listOf("s:gaming"), listOf("WORLD", "s:economy", "BUSINESS", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS", "ENTERTAINMENT"))) {
            val others = server.filter { it.second.story.kind != PushKind.CATEGORY }
            val byServer = mutableListOf<Pair<Long, Decision>>()
            val chosen = choice.map { id -> PRESET_TOPICS.first { it.id == id } }
            fun clock(t: Long) = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Istanbul")).apply { timeInMillis = t }
            // What this reader would get of the server's: their limits, as PushStory.asTopic applies them.
            val had = mutableListOf<String>()
            for ((t, d) in server) if (d.story.subject in choice && TopicAlerts.open(d.story.subject, choice.size, had, clock(t)) && TopicAlerts.due(had, clock(t), true)) { had += "$t|${d.story.subject}"; byServer += t to d }
            println("== ${choice.joinToString()}"); byServer.forEach { (t, d) -> println("SUNUCU ${time(t)} ${d.story.subject} ${d.story.outlets} | ${d.story.line}") }
            for (shift in listOf(2L, 7L, 12L)) {
                val sent = mutableListOf<String>(); val seen = mutableListOf<String>(); val read = HashMap<String, Long>(); var now = start + shift * Source.MINUTE
                while (now <= end) {
                    val before = others.filter { it.first <= now }
                    val s = AppSettings(notified = seen + before.flatMap { it.second.group.flatMap(Breaking::alertKeys) })
                    if (TopicAlerts.due(sent, clock(now), true, before.map { it.first })) {
                        val next = TopicAlerts.next(chosen, sent, read, clock(now)); next.forEach { read[it.id] = now }
                        val (top, all) = view(now)
                        if (next.isNotEmpty()) TopicAlerts.pick(next.associateWith { subjects(now)[it.id].orEmpty() }, top + all, s, now)?.let { (topic, e) ->
                            sent += "$now|${topic.id}"; seen += e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)
                            val links = e.related.mapTo(HashSet()) { it.link }
                            val same = byServer.firstOrNull { (_, d) -> d.group.any { it.link in links } }
                            println("TELEFON +$shift ${time(now)} ${topic.id} | ${e.line} | " + (same?.let { "sunucudan ${(now - it.first) / 60_000} dk sonra" } ?: "sunucuda yok"))
                        }
                    }
                    now += 15 * Source.MINUTE
                }
            }
        }
    }
}
