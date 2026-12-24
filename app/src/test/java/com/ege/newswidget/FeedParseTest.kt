package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser
import java.io.File

/** Feeds read the way Android reads them: a pull parser that drops the prefix from every name. */
class FeedParseTest {
    companion object {
        @BeforeClass @JvmStatic fun androidParser() {
            Feeds.pullParser = { KXmlParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) } }
            Feeds.htmlText = { org.jsoup.Jsoup.parse(it).text() }
        }
        private fun rss(items: String, ns: String = "") =
            """<?xml version="1.0" encoding="utf-8"?><rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/" xmlns:dc="http://purl.org/dc/elements/1.1/" $ns><channel><title>Kanal</title>$items</channel></rss>"""
    }

    @Test fun aPictureTitleDoesNotReplaceTheHeadline() {
        // Hürriyet: media:title inside media:content, and a date that ends in a bare Z.
        val a = Feeds.parse(rss("""<item><link>https://www.hurriyet.com.tr/a-1</link><title>Asıl başlık</title><pubDate>Thu, 24 Dec 2026 09:54:25 Z</pubDate><media:content url="https://image.hurimg.com/x.jpg"><media:title></media:title></media:content></item>"""), false).single()
        assertEquals("Asıl başlık", a.title)
        assertEquals(java.time.Instant.parse("2026-12-24T09:54:25Z").toEpochMilli(), a.time)
        assertEquals("https://image.hurimg.com/x.jpg", a.image)
    }

    @Test fun anAtomLinkGivesTheAddressOnlyWhenThereIsNoOther() {
        // Milliyet: only an Atom link. TELE1: a real link and an Atom self link.
        val milliyet = Feeds.parse(rss("""<item><title>Milliyet haberi</title><atom:link href="https://www.milliyet.com.tr/m-7"/><pubDate>Thu, 24 Dec 2026 10:59:54  Z</pubDate></item>"""), false).single()
        assertEquals("https://www.milliyet.com.tr/m-7", milliyet.link)
        val tele1 = Feeds.parse(rss("""<item><title>TELE1 haberi</title><link>https://www.tele1.com.tr/t</link><atom:link rel="self" href="https://www.tele1.com.tr/feed" type="application/rss+xml"/></item>"""), false).single()
        assertEquals("https://www.tele1.com.tr/t", tele1.link)
    }

    @Test fun dublinCoreDatesAndByteOrderMarksAreRead() {
        val dw = """<?xml version="1.0" encoding="UTF-8"?><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/"><item rdf:about="https://www.dw.com/tr/a"><title>DW haberi</title><link>https://www.dw.com/tr/a</link><dc:date>2026-12-24T12:05:11Z</dc:date></item></rdf:RDF>"""
        assertEquals(java.time.Instant.parse("2026-12-24T12:05:11Z").toEpochMilli(), Feeds.parse(dw, false).single().time)
        val aa = "\uFEFF" + rss("""<item><title>AA haberi</title><link>https://www.aa.com.tr/a</link><pubDate>Thu, 24 Dec 2026 14:35:12 +0300</pubDate></item>""")
        assertEquals("AA haberi", Feeds.parse(aa, false).single().title)
    }

    @Test fun aFeedThreeHoursInTheFutureIsMovedBack() {
        val now = java.time.Instant.parse("2026-12-24T12:07:00Z").toEpochMilli()
        val cnn = listOf(Article("a", "https://www.cnnturk.com/a", "CNN Türk", now + 169 * 60_000L), Article("b", "https://www.cnnturk.com/b", "CNN Türk", now + 100 * 60_000L))
        assertEquals(listOf(now - 11 * 60_000L, now - 80 * 60_000L), Feeds.corrected(cnn, now).map { it.time })
        val fine = listOf(Article("c", "https://www.ntv.com.tr/c", "NTV", now - 60_000L))
        assertEquals(fine, Feeds.corrected(fine, now))
    }

    /** With RAW_DIR set (the raw feeds saved by Dump feeds): what the app reads from each outlet. */
    @Test fun rawFeeds() {
        val dir = System.getenv("RAW_DIR")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val at = java.time.Instant.parse(File(dir, "fetched-at").readText().trim().replace("Z", ":00Z")).toEpochMilli()
        // RAW_NAMES maps each file to its outlet's name; with RAW_OUT, what was read is saved for the replay.
        val names = System.getenv("RAW_NAMES")?.let(::File)?.readLines().orEmpty()
            .mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        val read = mutableListOf<Article>()
        val out = StringBuilder("outlet\tread\tno date\tnewest (min)\tfuture\twith picture\twith text\terror\n")
        for (f in dir.listFiles { x -> x.name.endsWith(".xml") }!!.sortedBy { it.name }) {
            val xml = f.readText()
            val r = runCatching { Feeds.corrected(Feeds.parse(xml, false), at) }
            val list = r.getOrDefault(emptyList())
            read += list.filter { it.time in (at - 72 * 3_600_000L)..(at + 15 * 60_000L) }.take(50)
                .map { it.copy(source = names[f.nameWithoutExtension] ?: f.nameWithoutExtension) }
            val dated = list.filter { it.time > 0 }
            out.append(listOf(f.nameWithoutExtension, list.size, list.size - dated.size,
                dated.maxOfOrNull { (it.time - at) / 60_000 } ?: "-", dated.count { it.time > at + 15 * 60_000L },
                list.count { it.image.isNotBlank() }, list.count { it.content.length > 300 },
                r.exceptionOrNull()?.toString()?.take(120).orEmpty()).joinToString("\t")).append('\n')
        }
        File("build/raw-feeds.tsv").writeText(out.toString())
        System.getenv("RAW_OUT")?.let { File(it).writeText(encode(read.map { a -> a.copy(content = "") })) }
        println(out)
        assertTrue(out.isNotEmpty())
    }
}
