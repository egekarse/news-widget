package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject

internal enum class Mode { LISTEN, VALIDATE, SEND }

/** One round: ask the feeds that are due, choose, remember, and send only when the mode says so. */
internal class Checker(private val region: Region, private val mode: Mode, private val fast: Boolean, private val store: Store, private val push: Push) {
    val sources = Sources(region)
    private val seen = HashMap<String, Long>()
    private var saved = 0L

    @Synchronized fun check(now: Long = System.currentTimeMillis()): JSONObject {
        val began = System.nanoTime()
        val state = java.util.concurrent.CompletableFuture.supplyAsync { store.read() }
        val asked = sources.refresh(now)
        val outlets = sources.outlets.flatMap { it.articles }.distinctBy { it.link }.sortedByDescending { it.time }
        val top = sources.top.articles
        (top + outlets).forEach { seen.putIfAbsent(it.link, now) }
        if (seen.size > 6000) seen.values.removeIf { now - it > 6 * Source.HOUR }
        val memory = state.get()
        val engine = Engine(region, fast, memory.told)
        val decisions = engine.decide(top, outlets, now)
        val answers = sources.outlets.count { it.articles.isNotEmpty() }
        val summary = JSONObject().put("asked", asked).put("feeds", answers).put("mode", mode.name)
        // The very first round only learns what is already out there; its stories are not news any more.
        val live = decisions.filterNot { memory.fresh || it.held }
        if (decisions.isNotEmpty() || now - saved > 10 * Source.MINUTE) {
            val rows = if (memory.fresh) emptyList() else decisions.map { row(it, now) }
            if (!store.save(engine.told, rows, now)) return summary.put("skipped", "another copy saved first")
            saved = now
            rows.forEach { println(JSONObject(it.second.toMap()).put("severity", "NOTICE").put("message", "karar: " + it.second.getString("line"))) }
        }
        var sent = 0
        if (mode != Mode.LISTEN && !memory.paused) for (d in live) {
            val result = push.send(d)
            if (result == "ok") sent++
            println(JSONObject().put("severity", if (result == "ok") "INFO" else "ERROR").put("message", "push ${d.story.id} ${d.level} $result"))
        }
        return summary.put("chosen", live.size).put("sent", sent).put("paused", memory.paused).put("ms", (System.nanoTime() - began) / 1_000_000)
    }

    /** One line of the "would have sent" list, with what is needed to judge it later. */
    private fun row(d: Decision, now: Long) = "${d.story.id}_${d.level.name}" to entry(d, now, seen).put("mode", mode.name)

    companion object {
        fun entry(d: Decision, now: Long, seen: Map<String, Long>): JSONObject = JSONObject().put("line", d.story.line).put("level", d.level.name)
            .put("rule", if (d.fast) "fast" else "app").put("outlets", d.story.outlets).put("front", d.story.front).put("night", d.night)
            .put("held", d.held).put("category", d.story.category).put("bytes", PushStory.size(d.story.data()))
            .put("published", d.group.minOf { it.time }).put("decided", now)
            .put("articles", JSONArray(d.group.sortedBy { it.time }.map {
                JSONObject().put("source", it.source).put("title", it.title).put("published", it.time).put("seen", seen[it.link] ?: now)
            }).toString())
    }
}
