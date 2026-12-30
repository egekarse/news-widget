package com.ege.newswidget

import java.io.File
import java.time.LocalDate

/**
 * The news watch's commands (docs/HABER-IZLEME.md). <veri> is the folder with kayit/ and rapor/.
 *   topla <veri>                  read the feeds once, add them to the store and rewrite today's report
 *   rapor <veri> [gün] [saat]     write a day's report again, as of an hour if given
 *   oynat <veri> [gün]            print every notification the rules would send over the stored days (or one)
 *   olay <veri> <gün> <kelime>    print a story's headlines, for a test case, and why it went out or not
 *   telefon <veri> <gün> <konular> what a phone with these categories would have sent ("SPORTS,s:gaming"; ";" between phones)
 *   buyuk <veri> <gün> <saat> <saat> [n]  the biggest stories by outlets between two hours
 *   ornek <veri> <gün> <dosya>    the day's digest and Öne çıkan decisions with their input, as test cases for the iPhone app
 *   konu <veri> [gün] [n]         each category's biggest stories by outlets, for choosing how many outlets it needs
 *   boyut <veri>                  how much one check of each category downloads
 *   aktar <veri> <klasör>         add saved feeds of the replay-data branch to the store
 */
/** A story the rules must send ("gitmeli") or leave out ("gitmemeli"): tools/izleme/beklenen.tsv. */
private class Case(val day: LocalDate, val words: List<String>, val send: Boolean, val note: String)
private fun cases(): List<Case> = File(System.getenv("BEKLENEN") ?: "tools/izleme/beklenen.tsv").takeIf { it.exists() }?.readLines().orEmpty()
    .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
    .map { Case(LocalDate.parse(it[0]), lower(it[1]).split(' '), it[2] == "gitmeli", it.getOrElse(3) { "" }) }
private fun lower(s: String) = s.lowercase(java.util.Locale.forLanguageTag("tr"))

fun main(args: Array<String>) {
    val data = File(args[1])
    val dir = File(data, "kayit")
    val now = System.currentTimeMillis()
    val today = dayOf(now)
    val version = System.getenv("KURAL_SURUMU").orEmpty()
    fun day(i: Int) = args.getOrNull(i)?.let(LocalDate::parse) ?: today
    fun load(day: LocalDate) = Store(dir).read(day.minusDays(4), day)
    fun report(store: Store, day: LocalDate, until: Long) {
        val text = Rapor(store, day, until, version, System.getenv("KURAL_UYARISI").orEmpty()).text()
        File(data, "rapor").mkdirs()
        File(data, "rapor/$day.md").writeText(text)
        println(text)
    }
    when (args[0]) {
        "topla" -> {
            val store = load(today)
            val before = store.rows.size
            val round = collect(store, now)
            store.write(today.minusDays(3), cases = cases().mapTo(HashSet()) { it.day })
            println("${hhmm(now)}: Google ${round.top.size}, yeni ${store.rows.size - before}. " +
                round.feeds.filter { it.error.isNotEmpty() }.joinToString(prefix = "Okunamayan: ") { "${it.name} (${it.error})" })
            check(round.feeds.any { it.count > 0 }) { "Hiçbir kaynaktan haber alınamadı" }
            // The categories once an hour: a chosen category's stories come more slowly, and each one is several downloads.
            runCatching {
                val topics = TopicStore(dir).read(today.minusDays(4), today)
                if (topics.rows.values.none { now - it.last < 55 * MIN }) {
                    println("Konular: " + collectTopics(topics, now))
                    topics.write(today.minusDays(3))
                }
            }.onFailure { println("::warning::Konular okunamadı: $it") }
            // The headlines are safe by now; a fault in the report must not lose them.
            runCatching { report(store, today, now) }.onFailure { println("::warning::Rapor yazılamadı: $it"); it.printStackTrace() }
        }
        "rapor" -> { val d = day(2); report(load(d), d, args.getOrNull(3)?.let { h -> d.atTime(h.take(2).toInt(), h.takeLast(2).toInt()).atZone(ISTANBUL).toInstant().toEpochMilli() } ?: minOf(now, d.plusDays(1).start() - 1)) }
        "oynat" -> {
            val days = dir.listFiles().orEmpty().mapNotNull { runCatching { LocalDate.parse(it.name.take(10)) }.getOrNull() }.distinct().sorted()
            for (d in args.getOrNull(2)?.let { listOf(LocalDate.parse(it)) } ?: days) {
                val end = minOf(d.plusDays(1).start() - 1, Store(dir).read(d, d).rounds.maxOfOrNull { it.at } ?: continue)
                val r = Rapor(load(d), d, end)
                for (s in r.sent) println("$d ${hhmm(s.at)}\t${s.kind.tr}\t${s.line}")
                for (c in cases().filter { it.day == d }) {
                    fun about(links: Set<String>) = links.any { l -> r.titles[l]?.let { t -> c.words.all(t::contains) } == true }
                    val known = r.events.any { about(it.links) }
                    val went = r.sent.firstOrNull { it.kind != Kind.DIGEST && about(it.links) }
                    println("$d BEKLENEN ${if (!known) "haber bulunamadı" else if ((went != null) == c.send) "tamam" else "OLMADI"}: ${c.words.joinToString(" ")} ${if (c.send) "gitmeli" else "gitmemeli"}" +
                        (went?.let { ", ${hhmm(it.at)} ${it.kind.tr}: ${it.line}" } ?: ", gitmedi"))
                }
            }
        }
        "buyuk" -> { // A day's biggest stories by outlets, between two hours.
            val d = day(2); val from = d.start() + args[3].toInt() * SAAT; val to = d.start() + args[4].toInt() * SAAT
            for (e in Kontrol.events(load(d), from, to).sortedByDescending { it.outlets }.take(args.getOrNull(5)?.toInt() ?: 15))
                println("${e.outlets}\t${hhmm(e.first)}\t${e.title}")
        }
        "ornek" -> { // Test cases for the same rules in another app: <veri> <gün> <dosya>, headlines only.
            fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace(Regex("\\s+"), " ") + "\""
            fun l(x: List<String>) = x.joinToString(",", "[", "]") { q(it) }
            val d = day(2); val end = minOf(now, d.plusDays(1).start() - 1, Store(dir).read(d, d).rounds.maxOf { it.at }); val out = mutableListOf<String>()
            Phone(View(load(d)), d.start() - 24 * SAAT).apply { watch = { kind, at, list, s, big, fresh, lines ->
                if (at >= d.start() && (kind == Kind.DIGEST || lines.isNotEmpty())) out += "{\"kind\":\"${kind.name}\",\"clock\":\"${hhmm(at)}\",\"now\":$at,\"big\":$big,\"fresh\":$fresh,\"lastDigestAt\":${s.lastDigestAt},\"topics\":${l(s.topics)}," +
                    "\"expected\":${l(lines)},\"sentStories\":${l(s.sentStories)},\"digestSeen\":${l(s.digestSeen)},\"notified\":${l(s.notified)},\"ranked\":" +
                    list.joinToString(",", "[", "]") { a -> "{\"title\":${q(a.title)},\"link\":${q(a.link)},\"source\":${q(a.source)},\"site\":${q(a.site)},\"time\":${a.time},\"summary\":${q(a.summary)}}" } + "}"
            } }.run(end)
            File(args[3]).writeText("[" + out.joinToString(",\n") + "]\n")
        }
        "ozet" -> { val (top, all) = readWithSummaries(now); measureSummaries(top, all, now) } // Reads the feeds; <veri> is not used.
        "olay" -> { // For reading, and for a unit test's headlines.
            val d = day(2); val store = load(d); val end = minOf(now, d.plusDays(1).start() - 1)
            val view = View(store); val phone = Phone(view, d.start() - 24 * SAAT).run(end); val why = Why(view, phone)
            val word = args[3].lowercase(java.util.Locale.forLanguageTag("tr"))
            for (e in Kontrol.events(store, d.start() - 12 * SAAT, end).filter { e -> e.rows.any { word in it.a.title.lowercase(java.util.Locale.forLanguageTag("tr")) } }.sortedByDescending { it.outlets }.take(4)) {
                println("== ${e.title} | ${e.outlets} yayın, 3 saatte ${e.burst}, Google ${e.place}")
                e.rows.sortedBy(Event::at).forEach { println("${hhmm(Event.at(it))}\t${it.a.source}\t${it.a.title}\t${it.a.link}") }
                println("son dakika: ${why.breaking(e.links, e.first, minOf(end, e.first + 10 * SAAT))}")
                println("öne çıkan: ${why.highlight(e.links, e.first, minOf(end, e.first + 10 * SAAT))}")
                why.steps(e.links, e.first, minOf(end, e.first + 10 * SAAT)).forEach { println("  $it") }
                phone.sent.filter { s -> s.links.any { it in e.links } }.forEach { println("gitti: ${hhmm(it.at)} ${it.kind.tr}: ${it.line}") }
            }
        }
        "aktar" -> {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm").apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            for (f in File(args[2]).listFiles { x -> x.name.endsWith("-top.tsv") }!!.sorted()) {
                val at = stamp.parse(f.name.removeSuffix("-top.tsv")).time
                val store = Store(dir).read(dayOf(at).minusDays(4), dayOf(at))
                fun read(x: File) = decode(x.readText()).map { it.copy(link = short(it.link), image = "", summary = if (it.summary.isBlank()) "" else "·") }
                val top = read(f); val outlets = read(File(f.path.replace("-top", "-outlets")))
                store.add(Round(at, top.map { it.link }, outlets.groupBy { it.source }.map { (n, l) -> FeedState(n, l.size, l.maxOf { it.time }, "") }), (top + outlets).distinctBy { it.link })
                store.write(dayOf(at).minusDays(4), keep = 400)
                println("${f.name}: ${store.rows.size}")
            }
        }
        "konu" -> { // The categories' biggest stories of the last day, by outlets: Google's feed alone, with the national outlets, with the trade outlets.
            val d = day(2); val topics = TopicStore(dir).read(d.minusDays(3), d).rows.values; val end = topics.maxOf { it.last }
            val national = load(d).rows.values.map { it.a }.filter { it.time in (end - 24 * SAAT)..end }
            for ((id, rows) in topics.groupBy { it.topic }) {
                val recent = rows.filter { it.a.time in (end - 24 * SAAT)..end }
                val own = recent.mapTo(HashSet()) { it.a.link }; val google = recent.filter { it.google }.mapTo(HashSet()) { it.a.link }
                println("=== $id")
                Breaking.cluster((recent.map { it.a } + national).distinctBy { it.link }, keepAll = true).filter { g -> g.any { it.link in own } }
                    .sortedByDescending { Gundem.sourceCount(it) }.take(args.getOrNull(3)?.toInt() ?: 7).forEach { g ->
                        val nat = national.mapTo(HashSet()) { it.link }
                        println("${Gundem.sourceCount(g)} (G ${Gundem.sourceCount(g.filter { it.link in google })}, U ${Gundem.sourceCount(g.filter { it.link in nat })}) ${hhmm(g.minOf { it.time })}-${hhmm(g.maxOf { it.time })} ${g.first().title}") }
            }
        }
        "telefon" -> { // What a phone with these categories (comma separated, "-" for none) would have sent on a day.
            val d = day(2); val end = minOf(now, d.plusDays(1).start() - 1, Store(dir).read(d, d).rounds.maxOf { it.at })
            val view = View(load(d)); val pages = TopicView(TopicStore(dir).read(d.minusDays(3), d))
            for (choice in args[3].split(';')) {
                val phone = Phone(view, d.start() - 24 * SAAT, topics = listOf("TOP", LATEST) + choice.split(',').filter { it != "-" }, pages = pages).run(end)
                println("== $choice (${phone.topicReads} konu sayfası)")
                println("bugün ${phone.sent.filter { it.at >= d.start() }.distinctBy { it.kind to it.at }.size} bildirim"); phone.sent.filter { it.at >= d.start() || it.kind == Kind.TOPIC }.forEach { println("${if (it.at < d.start()) "dün " else ""}${hhmm(it.at)}\t${it.kind.tr}\t${it.line} (${it.outlets})") }
            }
        }
        "boyut" -> { // How much one check of a category downloads.
            val url = Feeds::class.java.getDeclaredMethod("googleUrl", Region::class.java, Topic::class.java).apply { isAccessible = true }
            fun size(u: String) = ProcessBuilder("curl", "-sL", "--compressed", "-m", "12", "-o", "/dev/null", "-w", "%{size_download} %{http_code}", "-A", "Mozilla/5.0 (Linux; Android) Gozet", u)
                .start().inputStream.bufferedReader().readText().trim().split(' ').let { if (it[1] == "200") it[0].toInt() / 1024 else -1 }
            for (t in PRESET_TOPICS.filter { it.section != null || it.queries != null }) {
                if (t.id == "WORLD") Feeds.outlets(Region.TURKIYE).map { size(it.url) }.let { println("BOYUT 15 dakikalık kontrol: ${it.size} yayın ${it.filter { n -> n > 0 }.sum()} KB") }
                val trade = TRADE_FEEDS[t.id].orEmpty().map { size(it.url) }
                println("BOYUT ${t.id}: Google ${size(url.invoke(Feeds, Region.TURKIYE, t) as String)} KB; yayınlar ${trade.size} adres ${trade.filter { it > 0 }.sum()} KB $trade")
            }
        }
        else -> error("unknown command ${args[0]}")
    }
    System.exit(0)
}
