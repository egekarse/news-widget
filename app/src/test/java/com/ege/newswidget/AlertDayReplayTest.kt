package com.ege.newswidget

import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * With REPLAY_DIR: every saved day's feeds, replayed every 10 minutes from 09:00 to the moment they were saved,
 * as one phone that keeps what it sent. Lists each Son dakika and Öne çıkan that would have gone out, so a rule
 * change shows both what it adds and what noise it brings (Ege, Dec 27: the Antalya flood).
 */
class AlertDayReplayTest {
    @Test fun day() {
        val dir = System.getenv("REPLAY_DIR")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val tz = TimeZone.getTimeZone("Europe/Istanbul")
        val ist = SimpleDateFormat("d MMM HH:mm", Locale("tr")).apply { timeZone = tz }
        val out = StringBuilder()
        for (top in dir.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted()) {
            val stamp = top.name.removeSuffix("-top.tsv")
            val taken = fmt.parse(stamp)!!.time
            val front = decode(top.readText()); val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
            val start = java.util.Calendar.getInstance(tz).apply { timeInMillis = taken
                set(java.util.Calendar.HOUR_OF_DAY, 9); set(java.util.Calendar.MINUTE, 0) }.timeInMillis
            var s = AppSettings(onboarded = true)
            out.append("== ").append(stamp).append('\n')
            for (now in start..taken step 10 * 60_000L) {
                val t = front.filter { it.time == 0L || it.time <= now }; val o = outlets.filter { it.time <= now }
                val alerts = Breaking.candidates(t, o, emptyList(), s, now).take(2)
                alerts.forEach { g -> out.append("  ").append(ist.format(now)).append(" SON DAKİKA ").append(Breaking.cleanTitle(g.first().title))
                    .append("   [").append(Gundem.sourceCount(g)).append(" kaynak]\n") }
                if (alerts.isNotEmpty()) s = s.copy(notified = s.notified + alerts.flatten().flatMap(Breaking::alertKeys))
                val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = now }
                if (Highlights.due(s.highlightTimes, cal)) {
                    val ranked = Gundem.rank(t.filterNot { Gundem.filler(it.title) }, o, now)
                    Highlights.pick(ranked, s, now)?.let { e ->
                        out.append("  ").append(ist.format(now)).append(" ÖNE ÇIKAN ").append(e.line)
                            .append("   [").append(Gundem.sourceCount(e.related)).append(" kaynak]\n")
                        s = s.copy(digestSeen = s.digestSeen + (e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct(),
                            highlightTimes = s.highlightTimes + now)
                    }
                }
            }
        }
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
        println(out)
    }
}
