package com.ege.newswidget

import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** With REPLAY_DIR and REPLAY_BREAK=word@HHMM-HHMM: every 5 minutes, the story with that word and each step of AlertPriority.select. */
class BreakingWhyTest {
    @Test fun why() {
        val dir = System.getenv("REPLAY_DIR")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val (word, span) = System.getenv("REPLAY_BREAK")?.split("@") ?: return
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val ist = SimpleDateFormat("HH:mm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("Europe/Istanbul") }
        val top = dir.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted().last()
        val stamp = top.name.removeSuffix("-top.tsv")
        val front = decode(top.readText()); val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
        val day = java.util.Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply { timeInMillis = fmt.parse(stamp)!!.time }
        fun at(hhmm: String) = (day.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, hhmm.take(2).toInt()); set(java.util.Calendar.MINUTE, hhmm.drop(2).toInt()) }.timeInMillis
        val (from, to) = span.split("-").map(::at)
        val s = AppSettings(onboarded = true)
        val out = StringBuilder()
        for (now in from..to step 5 * 60_000L) {
            val t = front.filter { it.time == 0L || it.time <= now }; val o = outlets.filter { it.time <= now }
            val frontLinks = t.take(10).map { it.link }.toSet()
            val eligible = (t + o).distinctBy { it.link }.filter { it.time in (now - 3_600_000L)..(now + 300_000L) && it.link.isNotBlank() }
            val sent = Breaking.candidates(t, o, emptyList(), s, now).filter { g -> g.any { word in Breaking.norm(it.title) } }
            out.append("== ").append(ist.format(now)).append(if (sent.isNotEmpty()) "  ALERT: " + kotlinx.coroutines.runBlocking { Breaking.alertLine(sent.first(), Region.TURKIYE) }?.second else "  no alert").append('\n')
            for (g in Breaking.cluster(eligible, keepAll = true).filter { g -> g.any { word in Breaking.norm(it.title) } }) {
                out.append("  grup ").append(g.size).append(", kaynak ").append(Gundem.sourceCount(g)).append('\n')
                g.forEach { a -> val c = Breaking.cleanTitle(a.title); val n = Breaking.norm(c)
                    out.append("    ").append(ist.format(a.time)).append(' ').append(a.source)
                        .append(" decisive=").append(AlertPriority.decisive(a.title)).append(" official=").append(AlertPriority.official(a.title))
                        .append(" major=").append(AlertPriority.major.containsMatchIn(n)).append(" local=").append(AlertPriority.local(c))
                        .append(" everyday=").append(AlertPriority.publicTopic.containsMatchIn(n)).append(" marked=").append(Breaking.isMarked(a.title))
                        .append(" front=").append(a.link in frontLinks).append(" usable=").append(Breaking.usableLine(c))
                        .append(" class=").append(Classify.of(a)).append(" filler=").append(Gundem.filler(c))
                        .append(" | ").append(a.title.take(110)).append('\n') }
            }
        }
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
        println(out)
    }
}
