package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal enum class Mode { LISTEN, VALIDATE, SEND }

/** One round: ask the feeds that are due, choose, remember, and send only when the mode says so. */
internal class Checker(private val region: Region, private val mode: Mode, private val fast: Boolean, private val store: Store, private val push: Push,
                      private val sources: Sources = Sources(region), private val desk: Desk? = null) {
    private val lock = ReentrantLock()
    private val seen = HashMap<String, Long>()
    private var told: MutableList<Told>? = null

    fun check(now: Long = System.currentTimeMillis()): JSONObject = lock.withLock { round(now) }

    private fun round(now: Long): JSONObject {
        val began = System.nanoTime()
        // Read once per server start, and again after another copy has written.
        val reading = if (told == null) java.util.concurrent.CompletableFuture.supplyAsync { store.read() } else null
        val asked = sources.refresh(now)
        val outlets = sources.outlets.flatMap { it.articles }.distinctBy { it.link }.sortedByDescending { it.time }
        val top = sources.top.articles
        problem(asked, sources.failed, top.isEmpty() && outlets.isEmpty())?.let(::println)
        (top + outlets).forEach { seen.putIfAbsent(it.link, now) }
        if (seen.size > 6000) seen.values.removeIf { now - it > 6 * Source.HOUR }
        val memory = told ?: reading!!.get().also { desk?.load(store.desk) }
        val summary = JSONObject().put("asked", asked).put("failed", sources.failed.size).put("feeds", sources.outlets.count { it.articles.isNotEmpty() }).put("mode", mode.name)
        if (sources.subjectFeeds.isNotEmpty()) summary.put("subjectsFailed", sources.subjectsFailed)
        // With no news at all there is nothing to learn or choose, and saving would make the next round look like a later one.
        if (top.isEmpty() && outlets.isEmpty()) return summary.put("skipped", "no news").put("ms", (System.nanoTime() - began) / 1_000_000)
        // The very first round ever only learns what is already out there; those stories are not news any more.
        val first = memory == null
        val engine = Engine(region, fast, memory ?: mutableListOf())
        // Until the save below succeeds, the choice doesn't count.
        told = null
        val decisions = engine.decide(top, outlets, now)
        // Öne çıkan and the categories start with the round after the first.
        val (changed, more) = if (desk == null || first) false to emptyList() else desk.decide(top, outlets, { sources.pages(now) }, engine.told, now)
        // A new version may choose stories the old one had left out, up to an hour late. They are remembered, not told.
        val late = if (store.updated) decisions.filterTo(HashSet()) { d -> now - d.group.minOf { it.time } > LATE } else emptySet()
        if (late.isNotEmpty()) summary.put("late", late.size)
        if ((decisions.isNotEmpty() || first || store.updated || changed) && !store.save(engine.told, desk?.json() ?: store.desk ?: JSONObject())) return summary.put("skipped", "another copy saved first")
        told = engine.told
        val live = if (first) emptyList() else decisions.filterNot { it.held || it in late } + more
        // The "would have sent" list: one log line for each choice, with what is needed to judge it.
        if (!first) for (d in decisions - late + more) println(entry(d, now, seen).put("mode", mode.name).put("severity", "NOTICE").put("message", "karar: ${d.story.line}"))
        var sent = 0
        if (mode != Mode.LISTEN) for (d in live) {
            val result = push.send(d)
            if (result == "ok") sent++
            println(JSONObject().put("severity", if (result == "ok") "INFO" else "ERROR").put("message", "push ${d.story.id} ${d.level ?: d.story.kind} $result"))
        }
        return summary.put("chosen", live.size).put("sent", sent).put("ms", (System.nanoTime() - began) / 1_000_000)
    }

    companion object {
        private const val LATE = 15 * Source.MINUTE

        /** One line for all feeds that failed in this round, with the reasons. An error when the server has no news at all. */
        fun problem(asked: Int, failed: List<Source>, silent: Boolean): JSONObject? = if (failed.isEmpty()) null else JSONObject()
            .put("severity", if (silent) "ERROR" else "WARNING").put("silent", silent)
            .put("message", (if (silent) "Hiçbir kaynaktan haber alınamıyor. " else "") + "$asked kaynaktan ${failed.size} tanesi okunamadı: " +
                failed.groupBy { it.error.take(120) }.entries.sortedByDescending { it.value.size }
                    .joinToString("; ") { (why, s) -> "$why ×${s.size} (${s.take(4).joinToString { it.name }}${if (s.size > 4) " …" else ""})" })

        fun entry(d: Decision, now: Long, seen: Map<String, Long>): JSONObject = JSONObject().put("line", d.story.line).put("kind", d.story.kind.name).put("subject", d.story.subject).put("level", d.level?.name ?: "")
            .put("rule", if (d.fast) "fast" else "app").put("outlets", d.story.outlets).put("front", d.story.front).put("night", d.night)
            .put("held", d.held).put("category", d.story.category).put("bytes", PushStory.size(d.story.data()))
            .put("published", d.group.minOf { it.time }).put("decided", now)
            .put("articles", JSONArray(d.group.sortedBy { it.time }.map {
                JSONObject().put("source", it.source).put("title", it.title).put("published", it.time).put("seen", seen[it.link] ?: now)
            }).toString())
    }
}
