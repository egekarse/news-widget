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
                print("${time(now)} ${d.level.name.padEnd(6)} ${d.story.outlets} kaynak${if (d.story.front) " ön sayfa" else ""}${if (d.night) " gece" else ""}${if (d.held) " TUTULDU" else ""}${if (d.fast) " HIZ" else ""} | ${d.story.line}")
            }
            now += Source.MINUTE
        }
        return out
    }
}
