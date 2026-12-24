package com.ege.newswidget

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Replays saved Türkiye feeds (Dump feeds workflow, replay-data branch) through Gündem and the digest.
 * Runs only when REPLAY_DIR is set; prints what each pick would have been at 12:00 and 21:00 Istanbul time.
 */
class DigestReplayTest {
    @Test fun replay() {
        val dir = System.getenv("REPLAY_DIR")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val ist = SimpleDateFormat("d MMM HH:mm", Locale("tr")).apply { timeZone = TimeZone.getTimeZone("Europe/Istanbul") }
        val out = StringBuilder()
        for (top in dir!!.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted()) {
            val stamp = top.name.removeSuffix("-top.tsv")
            val taken = fmt.parse(stamp)!!.time
            val front = decode(top.readText())
            val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
            // The digest times on the day the feeds were saved, and the evening before, that the saved items can cover.
            val day = ist.timeZone.let { tz -> java.util.Calendar.getInstance(tz).apply { timeInMillis = taken } }
            val times = listOf(-1 to 21, 0 to 12, 0 to 21).map { (d, h) ->
                (day.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_YEAR, d); set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, 0)
                }.timeInMillis
            }.filter { it <= taken + 15 * 60_000L }
            for (now in times) {
                val t = front.filter { it.time == 0L || it.time <= now }.filterNot { Gundem.filler(it.title) }
                val o = outlets.filter { it.time <= now }
                val ranked = Gundem.rank(t, o, now)
                val digest = Digest.choose(ranked, AppSettings(onboarded = true), now)
                out.append("== ").append(ist.format(now)).append(" (feeds ").append(stamp).append(")\n")
                digest.forEach { out.append("  • ").append(it.line).append("   [").append(it.article.source).append(", ")
                    .append(Gundem.sourceCount(it.related)).append(" kaynak]\n") }
                out.append("  Gündem ilk 8: ").append(ranked.take(8).joinToString(" | ") { Breaking.cleanTitle(it.title) }).append('\n')
            }
            // Breaking alerts every 5 minutes around midday on the day the feeds were saved.
            val noon = (day.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 11); set(java.util.Calendar.MINUTE, 55) }.timeInMillis
            out.append("== Son dakika adayları\n")
            for (now in (noon..taken step 5 * 60_000L)) {
                val t = front.filter { it.time == 0L || it.time <= now }
                val o = outlets.filter { it.time <= now }
                val c = Breaking.candidates(t, o, emptyList(), AppSettings(onboarded = true), now)
                out.append("  ").append(ist.format(now)).append(": ")
                    .append(if (c.isEmpty()) "-" else c.joinToString(" | ") { Breaking.cleanTitle(it.first().title) }).append('\n')
            }
        }
        println(out)
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
    }
}
