package com.ege.newswidget

import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * With REPLAY_DIR: the digest's candidates with their scores (the formula mirrored from Digest.choose), the three
 * lines without the accident and crime limit (Digest.balanced), and the three the digest now sends.
 */
class DigestBalanceTest {
    private fun isIncident(line: String) = Digest.incident(line)

    @Test fun replay() {
        val dir = System.getenv("REPLAY_DIR")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val ist = SimpleDateFormat("d MMM HH:mm", Locale("tr")).apply { timeZone = TimeZone.getTimeZone("Europe/Istanbul") }
        val out = StringBuilder()
        for (top in dir.listFiles { f -> f.name.endsWith("-top.tsv") }!!.sorted()) {
            val stamp = top.name.removeSuffix("-top.tsv")
            val taken = fmt.parse(stamp)!!.time
            val front = decode(top.readText()); val outlets = decode(File(dir, "$stamp-outlets.tsv").readText())
            val day = java.util.Calendar.getInstance(ist.timeZone).apply { timeInMillis = taken }
            val times = (listOf(-1 to 21, 0 to 12).map { (d, h) ->
                (day.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_YEAR, d); set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, 0)
                }.timeInMillis
            } + taken).filter { it <= taken }.distinct()
            for (now in times) {
                val t = front.filter { it.time == 0L || it.time <= now }.filterNot { Gundem.filler(it.title) }
                val ranked = Gundem.rank(t, outlets.filter { it.time <= now }, now)
                val s = AppSettings(onboarded = true)
                val all = Digest.choose(ranked, s, now, limit = 8)
                val since = maxOf(now - 12 * 3600_000L, s.lastDigestAt - 30 * 60_000L)
                out.append("== ").append(ist.format(now)).append(" (feeds ").append(stamp).append(")\n")
                all.take(8).forEach { e ->
                    val fresh = e.related.mapNotNull { it.time.takeIf { x -> x > 0L } }.minOrNull()?.let { it > since } ?: false
                    val cov = Gundem.sourceCount(e.related).coerceAtMost(6)
                    val variants = e.related.distinctBy { Breaking.norm(Breaking.cleanTitle(it.title)) }.size.coerceAtMost(minOf(3, cov))
                    val rel = when { cov > 1 && Gundem.publicOutcome(e.line) -> 5; Gundem.highImpact(e.line) -> 1; else -> 0 }
                    out.append("  ").append((if (fresh) 6 else 0) + cov + variants + rel)
                        .append(" = yeni ").append(if (fresh) 6 else 0).append(" + kaynak ").append(cov)
                        .append(" + başlık ").append(variants).append(" + sonuç ").append(rel)
                        .append(if (isIncident(e.line)) "  [olay]" else "").append(" | ").append(e.line).append('\n')
                }
                System.getenv("REPLAY_TOPIC")?.let { word ->
                    val wide = Digest.choose(ranked, s, now, limit = 40)
                    val common = Digest.commonWords(wide)
                    out.append("  common: ").append(common.sorted().joinToString(" ")).append('\n')
                    val hits = wide.filter { word in Breaking.norm(it.line) }
                    hits.forEach { e -> out.append("  [").append(e.line).append("]\n")
                        e.related.forEach { r -> out.append("      ").append(r.source).append(": ").append(r.title).append("  ")
                            .append(Breaking.words(Breaking.cleanTitle(r.title)).sorted().joinToString(",")).append('\n') } }
                    for (i in hits.indices) for (j in i + 1 until hits.size)
                        out.append("  sameTopic ").append(i).append('-').append(j).append(": ").append(Digest.sameTopic(hits[i], hits[j], common)).append('\n')
                }
                out.append("  Sınırsız: ").append(Digest.oneLinePerTopic(all, 3).joinToString(" | ") { it.line }).append('\n')
                out.append("  Gönderilen: ").append(Digest.choose(ranked, s, now, digest = true).joinToString(" | ") { it.line }).append('\n')
            }
        }
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
        println(out)
    }
}
