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
    // The digest's own call. The replay workflow removes the marked argument when it runs main, which lacks it.
    private fun choose(ranked: List<Article>, s: AppSettings, now: Long): List<Digest.Entry> =
        Digest.choose(ranked, s, now /*DIGEST*/, digest = true)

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
                val digest = choose(ranked, AppSettings(onboarded = true), now)
                out.append("== ").append(ist.format(now)).append(" (feeds ").append(stamp).append(")\n")
                digest.forEach { out.append("  • ").append(it.line).append("   [").append(it.article.source).append(", ")
                    .append(Gundem.sourceCount(it.related)).append(" kaynak]\n") }
                // As on phones that already showed the first line, or the first two, in another notification.
                for (k in 1..2) {
                    val shown = digest.take(k).flatMap { e -> e.related.flatMap(Breaking::alertKeys) + Breaking.norm(e.line) }
                    out.append("  (ilk ").append(k).append(" satır önceden gösterilmişse) ")
                        .append(choose(ranked, AppSettings(onboarded = true, digestSeen = shown), now).joinToString(" | ") { it.line }).append('\n')
                }
                Highlights.pick(ranked, AppSettings(onboarded = true), now)?.let {
                    out.append("  Öne çıkan: ").append(it.line).append("   [").append(Gundem.sourceCount(it.related)).append(" kaynak]\n") }
                // As on a phone that already sent the bus crash, the İmamoğlu case and Yanardağ as breaking alerts.
                val sent = ranked.filter { Breaking.norm(it.title).let { t -> ("van" in t && "otobüs" in t) || "imamoğlu'na bir dava" in t || "yanardağ" in t } }
                    .flatMap(Breaking::alertKeys)
                val after = choose(ranked, AppSettings(onboarded = true, notified = sent), now)
                out.append("  (otobüs, İmamoğlu ve Yanardağ son dakika olarak gönderilmişse)\n")
                after.forEach { out.append("  • ").append(it.line).append("   [").append(it.article.source).append("]\n") }
                // As on a phone that got the noon digest from the same feeds, the way the phone keeps it.
                if (ist.format(now).endsWith("21:00") || now == taken) {
                    val noon = (day.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0) }.timeInMillis
                    if (noon < now) {
                        val nr = Gundem.rank(front.filter { it.time == 0L || it.time <= noon }.filterNot { Gundem.filler(it.title) },
                            outlets.filter { it.time <= noon }, noon)
                        val first = choose(nr, AppSettings(onboarded = true), noon)
                        val keys = first.flatMap { it.related }.flatMap(Breaking::alertKeys) + first.map { Breaking.norm(it.line) }
                        val evening = choose(ranked, AppSettings(onboarded = true, digestSeen = keys.distinct(), lastDigestAt = noon), now)
                        out.append("  (öğlen özetini almış telefon: ").append(first.joinToString(" | ") { it.line }).append(")\n")
                        evening.forEach { out.append("  • ").append(it.line).append("   [").append(it.article.source).append("]\n") }
                    }
                }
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
        // Why a story did or didn't alert: its group and each report's checks at one time.
        System.getenv("REPLAY_WHY")?.split("@")?.let { (word, hhmm) ->
            for (top in dir.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted()) {
                val stamp = top.name.removeSuffix("-top.tsv")
                val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
                val cal = java.util.Calendar.getInstance(ist.timeZone).apply { timeInMillis = fmt.parse(stamp)!!.time
                    set(java.util.Calendar.HOUR_OF_DAY, hhmm.take(2).toInt()); set(java.util.Calendar.MINUTE, hhmm.drop(2).toInt()) }
                val now = cal.timeInMillis
                val o = outlets.filter { it.time <= now && it.time >= now - 3_600_000L }
                for (g in Breaking.cluster(o, keepAll = true).filter { g -> g.any { word in Breaking.norm(it.title) } }) {
                    out.append("== Neden ").append(ist.format(now)).append(", grup ").append(g.size).append('\n')
                    g.forEach { a -> out.append("  ").append(a.source).append(" | ").append(java.text.SimpleDateFormat("HH:mm").apply { timeZone = ist.timeZone }.format(a.time))
                        .append(" class=").append(Classify.of(a)).append(" usable=").append(Breaking.usableLine(Breaking.cleanTitle(a.title)))
                        .append(" key=").append(Gundem.sourceKey(a)).append(" | ").append(a.title.take(80)).append('\n') }
                }
            }
        }
        // Every 10 minutes over the saved 48 hours: which stories would have sent a breaking alert.
        out.append("== Son dakika, 48 saat\n")
        for (top in dir.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted()) {
            val stamp = top.name.removeSuffix("-top.tsv")
            val taken = fmt.parse(stamp)!!.time
            val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
            val sent = HashSet<String>()
            for (now in (taken - 48 * 3_600_000L..taken step 10 * 60_000L)) {
                val o = outlets.filter { it.time <= now }
                for (g in Breaking.candidates(emptyList(), o, emptyList(), AppSettings(onboarded = true), now)) {
                    val line = kotlinx.coroutines.runBlocking { Breaking.alertLine(g, Region.TURKIYE) }?.second ?: Breaking.cleanTitle(g.first().title)
                    if (g.none { Breaking.alertKeys(it).any(sent::contains) }) out.append("  ").append(ist.format(now)).append(": ").append(line).append('\n')
                    g.flatMapTo(sent, Breaking::alertKeys)
                }
            }
        }
        println(out)
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
    }
}
