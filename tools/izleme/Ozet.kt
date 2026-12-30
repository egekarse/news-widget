package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

/**
 * One reading of the feeds with the summaries they give, only in memory: would looking at them too have changed what goes out
 * (Ege, Dec 30: the e-Devlet sign-in story)? Prints headlines, times and counts, never a summary, and saves nothing.
 */
private val sentenceEnd = Regex("""(?<=[.!?…])\s+""")
private fun sentences(a: Article) = a.summary.split(sentenceEnd).map { it.trim() }.filter { it.length >= 25 }
private fun title(a: Article) = Breaking.cleanTitle(a.title)

internal fun readWithSummaries(now: Long): Pair<List<Article>, List<Article>> = runBlocking {
    Feeds.pullParser = { KXmlParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) } }
    Feeds.htmlText = { org.jsoup.Jsoup.parse(it).text() }
    val top = runCatching { Feeds.fetchTopic(Region.TURKIYE, topicOf("TOP")!!) }.getOrDefault(emptyList())
    val lists = coroutineScope { Feeds.outlets(Region.TURKIYE).map { p -> async { p to runCatching { Feeds.publisher(p) } } }.awaitAll() }
    for ((p, r) in lists) { val l = r.getOrDefault(emptyList())
        println("${p.name}\t${l.size} haber\t${l.count { sentences(it).isNotEmpty() }} özetli\ten eski ${l.filter { it.time > 0 }.minOfOrNull { it.time }?.let { "${dayOf(it)} ${hhmm(it)}" }}" + (r.exceptionOrNull()?.let { "\tHATA ${it.message?.take(60)}" } ?: "")) }
    top.map { it.copy(content = "", image = "") } to lists.flatMap { it.second.getOrDefault(emptyList()) }.filter { it.time in (now - 24 * SAAT)..(now + 15 * MIN) }.distinctBy { it.link }.map { it.copy(content = "", image = "") }
}

internal fun measureSummaries(top: List<Article>, all: List<Article>, now: Long) {
    val s = AppSettings(onboarded = true)
    val login = Regex("""e-? ?devlet""")
    println("\n===== E-DEVLET (başlıkta / özette)")
    for (a in all.sortedBy { it.time }) { val t = login.containsMatchIn(Breaking.norm(a.title)); val b = login.containsMatchIn(Breaking.norm(a.summary))
        val social = "sosyal medya" in Breaking.norm(a.title + " " + a.summary)
        if ((t || b) && social) println("${dayOf(a.time)} ${hhmm(a.time)}\t${a.source}\t${if (t) "BAŞLIK" else "-"}\t${if (b) "ÖZET" else "-"}\t${a.title}") }
    println("\n===== GÜRLEK (özeti var mı, özette sosyal medya geçiyor mu)")
    for (a in all.sortedBy { it.time }) if ("gürlek" in Breaking.norm(a.title + " " + a.summary))
        println("${dayOf(a.time)} ${hhmm(a.time)}\t${a.source}\t${sentences(a).size} cümle\t${if ("sosyal medya" in Breaking.norm(a.summary)) "VAR" else "yok"}\t${a.title}")

    val usable = all.filter { s.shows(it) && !Gundem.filler(title(it)) }
    val words = usable.associateWith { Breaking.words(title(it)) }
    val said = usable.associateWith { a -> sentences(a).map { it to Breaking.words(it) } }
    println("\n${usable.size} haber, ${said.count { it.value.isNotEmpty() }} özetli")

    // 1. Headline and summary as one text.
    val byTitle = Breaking.cluster(usable, keepAll = true)
    val whole = Breaking.cluster(usable.map { a -> a.copy(title = title(a) + ". " + a.summary) }, keepAll = true)
    val real = usable.associateBy { it.link }; val home = HashMap<String, Int>(); byTitle.forEachIndexed { i, g -> g.forEach { home[it.link] = i } }
    println("\n===== 1) BAŞLIK + ÖZET TEK METİN: başlıkla ${byTitle.size} haber, özetle ${whole.size}; en az 2 yayınlı ${byTitle.count { Gundem.sourceCount(it) >= 2 }} / ${whole.count { Gundem.sourceCount(it) >= 2 }}")
    val glued = whole.map { g -> g.groupBy { home[it.link]!! } }.filter { it.size > 1 }
    println("birden çok başlık grubunu birleştiren: ${glued.size}")
    glued.sortedByDescending { m -> m.values.sumOf { it.size } }.take(15).forEach { m -> println("- ${m.size} grup, ${m.values.sumOf { it.size }} başlık"); m.values.sortedByDescending { it.size }.take(6).forEach { g -> println("    (${g.size}) ${real[g.first().link]!!.title.take(120)}") } }

    // 2. Stories stay as they are; an outlet whose summary has a sentence telling the same counts as one more.
    fun extra(g: List<Article>): List<Article> { val mine = g.mapTo(HashSet()) { it.link }; val lines = g.map { words[it]!! }
        return said.entries.mapNotNull { (a, list) -> if (a.link in mine) null else list.firstOrNull { (_, w) -> lines.any { Breaking.sameStory(it, w) } }?.let { a.copy(title = it.first.take(105)) } } }
    println("\n===== 2) ÖZETTEKİ CÜMLE YAYIN SAYAR: gün boyunca en çok yayın kazananlar")
    byTitle.map { it to extra(it) }.filter { it.second.isNotEmpty() }.map { (g, x) -> Triple(g, x, Gundem.sourceCount(g + x) - Gundem.sourceCount(g)) }.filter { it.third > 0 }
        .also { println("yayın kazanan ${it.size} haber, 3 yayın sınırını geçen ${it.count { (g, x, _) -> Gundem.sourceCount(g) < 3 && Gundem.sourceCount(g + x) >= 3 }}, 5'i geçen ${it.count { (g, x, _) -> Gundem.sourceCount(g) < 5 && Gundem.sourceCount(g + x) >= 5 }}") }
        .sortedByDescending { it.third }.take(25).forEach { (g, x, n) -> println("+$n (${Gundem.sourceCount(g)} yayındı) ${g.first().title.take(110)}"); x.distinctBy { it.source }.take(5).forEach { println("      ${it.source}: ${real[it.link]!!.title.take(110)}") } }

    println("\n===== 3) SON DAKİKA KARARI, 07:00'den beri 15 dakikada bir (Google sırası bilinmiyor sayılır)")
    val seen = HashSet<String>(); var t = dayOf(now).start() + 7 * SAAT
    while (t <= now) {
        val hour = usable.filter { it.time in (t - SAAT)..t }; val soon = hour.mapTo(HashSet()) { it.link }
        for (g in Breaking.cluster(hour, keepAll = true)) {
            val before = AlertPriority.select(g, emptySet(), s, t, "tr").isNotEmpty(); val x = extra(g).filter { it.link in soon }
            val after = before || (x.isNotEmpty() && AlertPriority.select(g + x, emptySet(), s, t, "tr").isNotEmpty())
            if (after && seen.add(home[g.first().link].toString() + before)) println("${hhmm(t)} ${if (before) "zaten" else "YENİ"} ${Gundem.sourceCount(g)}+${Gundem.sourceCount(g + x) - Gundem.sourceCount(g)}\t${g.first().title}")
        }
        t += 15 * MIN
    }
}
