package com.ege.newswidget

import org.json.JSONObject
import java.io.File

/** Runs the real loop without any cloud service, to measure it: decisions, headlines and feed behaviour go to files. */
internal object Listen {
    fun run(minutes: Int, everySeconds: Int, dir: File, categories: Boolean = false) {
        dir.mkdirs()
        val sources = Sources(Region.TURKIYE, categories)
        val desk = Desk(Region.TURKIYE)
        val engine = Engine(Region.TURKIYE, withFast = true)
        val seen = HashMap<String, Long>()
        val rounds = File(dir, "rounds.tsv").apply { writeText("at\tasked\tms\tcpu_ms\tbytes\tarticles\tdecisions\n") }
        val headlines = File(dir, "headlines.tsv"); val chosen = File(dir, "decisions.jsonl"); val front = File(dir, "front.tsv")
        val cpu = java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
        val until = System.currentTimeMillis() + minutes * 60_000L
        var first = true
        while (System.currentTimeMillis() < until) {
            val now = System.currentTimeMillis()
            val c0 = cpu.processCpuTime; val b0 = total(sources)
            val asked = sources.refresh(now)
            val outlets = sources.outlets.flatMap { it.articles }.distinctBy { it.link }.sortedByDescending { it.time }
            val top = sources.top.articles
            for (a in (top + outlets)) if (seen.putIfAbsent(a.link, now) == null)
                headlines.appendText("${now}\t${encode(a)}\n")
            front.appendText("$now\t" + top.take(10).joinToString(" ¦ ") { it.title.replace('\t', ' ') } + "\n")
            val decisions = engine.decide(top, outlets, now)
            if (!first) for (d in decisions) {
                val e = Checker.entry(d, now, seen)
                chosen.appendText("$e\n")
                println("${Replay.time(now)} ${d.level} ${e.getString("rule")} ${d.story.outlets} | ${d.story.line}")
            }
            // Öne çıkan and the categories, as the service would choose them.
            if (!first) desk.decide(top, outlets, { sources.pages() }, engine.told, now).second.forEach { println("${Replay.time(now)} ${it.story.kind} ${it.story.subject} ${it.story.outlets} | ${it.story.line}") }
            if (categories) File(dir, "pages.tsv").writeText(sources.pages().entries.joinToString("\n") { (k, v) -> "$k\t${v.size}\t${v.count { now - it.time < 4 * Source.HOUR }}" })
            first = false
            rounds.appendText("$now\t$asked\t${System.currentTimeMillis() - now}\t${(cpu.processCpuTime - c0) / 1_000_000}\t${total(sources) - b0}\t${outlets.size}\t${decisions.size}\n")
            File(dir, "feeds.tsv").writeText("name\tasked\tunchanged\tstatus\tfailures\tkb\tslowest_ms\tarticles\tetag\tmodified\tnewest\terror\n" +
                (listOf(sources.top) + sources.outlets + sources.subjectFeeds).joinToString("\n") { s ->
                    "${s.name}\t${s.asked}\t${s.unchanged}\t${s.status}\t${s.failures}\t${s.bytes / 1024}\t${s.slowest}\t${s.articles.size}\t${s.etag.isNotEmpty()}\t${s.modified.isNotEmpty()}\t${Replay.time(s.newest)}\t${s.error}" })
            File(dir, "told.json").writeText(engine.told.joinToString("\n") { it.json().toString() })
            Thread.sleep((everySeconds * 1000L - (System.currentTimeMillis() - now)).coerceAtLeast(0))
        }
    }

    private fun total(s: Sources) = s.top.bytes + (s.outlets + s.subjectFeeds).sumOf { it.bytes }
    private fun encode(a: Article) = listOf(a.title, a.link, a.source, a.time.toString(), a.summary.take(300), "", a.site).joinToString("\t") { it.replace(Regex("[\\t\\r\\n]+"), " ") }
}
