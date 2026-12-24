package com.ege.newswidget

import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * With REPLAY_DIR: the digest's candidates with their scores (the formula mirrored from Digest.choose), and the three
 * lines with and without a proposed balance rule: at most one accident or crime story among the three, unless it
 * is carried by five or more outlets or names three or more dead.
 */
class DigestBalanceTest {
    private val incident = Regex(
        """kaza|devril|çarpış|şarampole|yaralı|cinayet|öldürül|bıçakl|silahlı saldırı|kurşunla|yangın|patlama|""" +
            """hayatını kaybetti|cansız bedeni|boğul|göçük|enkaz"""
    )
    private val toll = Regex("""(?<!\d)(?:[3-9]|[1-9]\d+) (?:\p{L}+ )?(?:öl|hayatını kaybet)|(?:can kaybı|ölü sayısı) (?:[3-9]|[1-9]\d+)""")

    internal fun isIncident(line: String) = AlertPriority.disaster(line) || incident.containsMatchIn(Breaking.norm(line))
    private fun strong(e: Digest.Entry) = Gundem.sourceCount(e.related) >= 5 || toll.containsMatchIn(Breaking.norm(e.line))

    internal fun balanced(entries: List<Digest.Entry>): List<Digest.Entry> {
        val out = mutableListOf<Digest.Entry>(); val later = mutableListOf<Digest.Entry>()
        for (e in entries) {
            if (out.size < 3 && isIncident(e.line) && !strong(e) && out.any { isIncident(it.line) }) later += e else out += e
        }
        return out + later
    }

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
                val all = Digest.choose(ranked, s, now, digest = true, limit = 8)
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
                out.append("  Şimdiki üçlü: ").append(all.take(3).joinToString(" | ") { it.line }).append('\n')
                out.append("  Önerilen kuralla: ").append(balanced(all).take(3).joinToString(" | ") { it.line }).append('\n')
            }
        }
        System.getenv("REPLAY_OUT")?.let { File(it).writeText(out.toString()) }
        println(out)
    }
}
