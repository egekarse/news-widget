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
            // On builds that have them: the ordinary limit and the extra slots for much bigger stories.
            val variants = System.getenv("REPLAY_VARIANTS")?.split(",") ?: listOf("asis")
            for (v in variants) {
            var s = AppSettings(onboarded = true)
            val sentLinks = HashSet<String>(); val alertAt = mutableListOf<Long>()
            out.append("== ").append(stamp).append(" [").append(v).append("]\n")
            for (now in start..taken step 10 * 60_000L) {
                val t = front.filter { it.time == 0L || it.time <= now }; val o = outlets.filter { it.time <= now }
                // One alert per story, as the phone's own check of earlier lines does.
                val alerts = Breaking.candidates(t, o, emptyList(), s, now).filter { g -> g.none { it.link in sentLinks } }.take(2)
                alerts.forEach { g -> sentLinks += g.map { it.link } }
                alerts.forEach { g -> out.append("  ").append(ist.format(now)).append(" SON DAKİKA ").append(Breaking.cleanTitle(g.first().title))
                    .append("   [").append(Gundem.sourceCount(g)).append(" kaynak]\n") }
                if (alerts.isNotEmpty()) { s = s.copy(notified = s.notified + alerts.flatten().flatMap(Breaking::alertKeys)); alertAt += now }
                val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = now }
                val perDay = if (v.startsWith("3")) 3 else 5
                val late = v.contains("six")
                val ordinary = if (v == "asis") Highlights.due(s.highlightTimes, cal)
                    else Highlights.due(s.highlightTimes, cal, perDay, if (late) alertAt else emptyList())
                val big = !ordinary && v.contains("big") && Highlights.bigDue(s.highlightTimes, cal, perDay, alertAt)
                if (ordinary || big) {
                    val ranked = Gundem.rank(t.filterNot { Gundem.filler(it.title) }, o, now)
                    (if (v == "asis") Highlights.pick(ranked, s, now) else Highlights.pick(ranked, s, now, big = big, fresh = if (late) Highlights.minFresh(s.highlightTimes, cal) else 0))?.let { e ->
                        out.append("  ").append(ist.format(now)).append(if (big) " ÖNE ÇIKAN (büyük) " else " ÖNE ÇIKAN ").append(e.line)
                            .append("   [").append(Gundem.sourceCount(e.related)).append(" kaynak")
                        if (v != "asis") out.append(", son 4 saatte ").append(Highlights.freshOutlets(e, now))
                        out.append("]\n")
                        s = s.copy(digestSeen = s.digestSeen + (e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line)).distinct(),
                            highlightTimes = s.highlightTimes + now)
                    }
                }
            }
            }
        }
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
        println(out)
    }
}
