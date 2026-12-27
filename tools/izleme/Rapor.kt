package com.ege.newswidget

import java.time.LocalDate

/** Puts the replay and the second opinion side by side and writes the day's summary, short enough for a model to read cheaply. */
internal class Rapor(private val store: Store, private val day: LocalDate, private val until: Long, private val version: String = "", private val warning: String = "") {
    private val view = View(store)
    private val start = day.start()
    // The phone lives through the day before too, so the day starts with a real history.
    private val phone = Phone(view, maxOf(start - 24 * SAAT, store.rows.values.minOfOrNull { Event.at(it) } ?: start)).run(until)
    private val why = Why(view, phone)
    /** From here on, yesterday evening is carried over into today's report. */
    private val evening = start - 3 * SAAT - 15 * MIN
    val sent = phone.sent.filter { it.at >= start }
    /** Headlines by address, in lower case. */
    val titles = store.rows.mapValues { it.value.a.title.lowercase(java.util.Locale.forLanguageTag("tr")) }
    val events = Kontrol.events(store, start - 12 * SAAT, until)
    private val byLink = events.flatMap { e -> e.links.map { it to e } }.toMap()

    /** The event most of a notification's headlines belong to. */
    private fun event(s: Sent): Event? = s.links.mapNotNull(byLink::get).groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun others(e: Event) = e.rows.map { Breaking.cleanTitle(it.a.title) }.filter { it != e.title }.distinct().take(2)
    private fun reach(e: Event) = "${e.outlets} yayın (en hızlı 3 saatte ${e.burst})" + (if (e.place <= 34) ", Google'da en iyi ${e.place}. sıra" else ", Google'da yok") +
        (if (e.labelled > 0) ", ${e.labelled} yayında son dakika etiketi" else "")

    fun text(): String {
        val out = StringBuilder()
        val rounds = store.rounds.filter { it.at in start..until }.map { it.at }.sorted()
        val gap = (listOf(maxOf(start + 7 * SAAT, rounds.firstOrNull() ?: until)) + rounds + until).filter { it >= start + 7 * SAAT }.sorted().zipWithNext { a, b -> b - a }.maxOrNull() ?: 0L
        out.append("# Haber takibi $day\n\n")
        out.append("son_toplama: ${rounds.lastOrNull()?.let(::hhmm) ?: "yok"}\ntoplama_sayisi: ${rounds.size}\nen_uzun_ara_dk: ${gap / MIN}\n")
        out.append("okunan_baslik: ${store.rows.values.count { Event.at(it) in start..until }}\nkural_surumu: $version\n")
        if (warning.isNotEmpty()) out.append("uyari: $warning\n")

        val told = phone.sent.filter { it.at >= start - 12 * SAAT }.groupBy(::event)
        // Yesterday's report was read around 21:45, sometimes from a collection an hour older: what began after that belongs
        // here, and so does an older story that grew today.
        val today = events.filter { it.first >= evening || it.joined(start) >= 4 }
        val big = today.filter { it.big }.sortedByDescending { it.score }
        val aside = big.filter { e -> e.rows.count { Classify.of(it.a) != null } * 2 >= e.rows.size }
        val service = (big - aside.toSet()).filter { e -> e.rows.count { Gundem.filler(Breaking.cleanTitle(it.a.title)) } * 2 >= e.rows.size }
        val missed = (big - aside.toSet() - service.toSet()).filter { e -> told[e].orEmpty().none { it.kind != Kind.DIGEST } }
        out.append("buyuk_haber: ${big.size}, bildirimi_giden: ${big.count { told[it].orEmpty().any { s -> s.kind != Kind.DIGEST } }}, bilerek_disarida: ${aside.size} spor/magazin, ${service.size} hizmet haberi\n")

        out.append("\n## Kaçan olabilir\n")
        if (missed.isEmpty()) out.append("yok\n")
        missed.take(8).forEachIndexed { i, e ->
            val digest = told[e].orEmpty().firstOrNull()
            out.append("${i + 1}. ${e.title}\n   ilk haber ${hhmm(e.first)}" + (e.spread?.let { ", 4. yayın ${hhmm(it)}" } ?: "") + "; ${reach(e)}\n")
            others(e).forEach { out.append("   benzer: $it\n") }
            out.append("   durum: " + (if (digest == null) "hiçbir bildirimde yok" else "yalnızca ${hhmm(digest.at)} özetinde") + "\n")
            out.append("   son dakika: ${why.breaking(e.links, e.first, minOf(until, e.first + 10 * SAAT))}\n")
            out.append("   öne çıkan: ${why.highlight(e.links, e.first, minOf(until, e.first + 10 * SAAT))}\n")
        }
        if (missed.size > 8) out.append("(${missed.size - 8} haber daha)\n")

        out.append("\n## Giden bildirimler\n")
        if (sent.isEmpty()) out.append("yok\n")
        for (s in sent) {
            val e = event(s)
            out.append("${hhmm(s.at)} ${s.kind.tr} | ${s.line} | o an ${s.outlets} yayın, toplam ${e?.outlets ?: s.outlets}\n")
        }

        val carried = phone.sent.filter { it.at in evening until start }
        if (carried.isNotEmpty()) out.append("\n## Dün akşam giden (dünkü raporda yer almadıysa)\n" + carried.joinToString("") { "${hhmm(it.at)} ${it.kind.tr} | ${it.line}\n" })

        fun section(title: String, lines: List<String>) { out.append("\n## $title\n"); out.append(if (lines.isEmpty()) "yok\n" else lines.take(6).joinToString("") { "- $it\n" }) }
        val alerts = sent.filter { it.kind != Kind.DIGEST }
        // An hour after it went out the story should have spread; one that never did was probably not worth it.
        section("Gereksiz olabilir (hiç yayılmadı)", alerts.filter { s -> until - s.at > SAAT }.mapNotNull { s -> event(s)?.takeIf { it.outlets <= 4 && it.place > 10 }?.let { "${hhmm(s.at)} ${s.kind.tr}: ${s.line} (${reach(it)})" } })
        section("Aynı olay birden fazla", told.filterKeys { it != null }.values.filter { l -> l.count { it.kind != Kind.DIGEST } > 1 || l.count { it.kind == Kind.DIGEST } > 1 }
            .map { l -> l.joinToString(" / ") { "${hhmm(it.at)} ${it.kind.tr}: ${it.line}" } })
        section("Geç giden", alerts.mapNotNull { s ->
            val e = event(s) ?: return@mapNotNull null
            val late = s.at - maxOf(e.spread ?: return@mapNotNull null, start + 7 * SAAT)
            if (e.big && late >= (if (s.kind == Kind.BREAKING) 60 else 120) * MIN) "${hhmm(s.at)} ${s.kind.tr}: ${s.line} (4. yayından ${late / MIN} dk sonra)" else null
        })
        section("Kaynaklar", feeds(rounds.toSet()))
        return out.toString()
    }

    /** Outlets whose feed fails or stands still, told apart from those that never answered this collector. */
    private fun feeds(today: Set<Long>): List<String> {
        val all = store.rounds.flatMap { r -> r.feeds.map { Triple(it.name, r.at, it) } }.groupBy { it.first }
        val names = Feeds.outlets(Region.TURKIYE).map { it.name }.toSet() + "Google"
        return all.filterKeys { it in names }.mapNotNull { (name, list) ->
            val now = list.filter { it.second in today }.sortedBy { it.second }
            val recent = now.takeLast(6).ifEmpty { return@mapNotNull null }
            val newest = recent.maxOf { it.third.newest }
            when {
                recent.all { it.third.count == 0 } -> name + (if (list.any { it.third.count > 0 }) " durdu" else " bu sunucuya hiç açılmıyor") + ": ${recent.last().third.error.ifEmpty { "boş akış" }}"
                newest > 0 && recent.last().second - newest > 24 * SAAT -> "$name: en yeni haberi ${(recent.last().second - newest) / SAAT} saat önce"
                now.count { it.third.count == 0 } * 3 > now.size && now.size >= 6 -> "$name: bugün ${now.size} denemenin ${now.count { it.third.count == 0 }} tanesinde okunamadı"
                else -> null
            }
        }
    }
}
