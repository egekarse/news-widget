package com.ege.newswidget

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FeedSpeedTest {
    private val story = Article("Made in EU görüşmeleri askıya alındı", "https://example.org/a", "A", 100000L)

    @Test fun catalogCoversRegionsAndTopicsWithoutRepeats() {
        val topics = PRESET_TOPICS.map { it.id }.toSet() - setOf(ForYou.ID, "TOP", LATEST, MINE_TOPIC)
        assertEquals(topics, TRADE_FEEDS.keys)
        // Northern Cyprus lost its papers with the KKTC category (Dec 28); the region stays only for old values.
        assertEquals(Region.entries.toSet() - Region.KKTC, PUBLISHERS.keys)
        for (list in PUBLISHERS.values + TRADE_FEEDS.values) {
            assertTrue(list.size >= 2)
            assertEquals(list.size, list.distinctBy { it.url }.size)
            assertEquals(list.size, list.distinctBy { it.name }.size)
            assertTrue(list.all { it.name.isNotBlank() && it.url.startsWith("https://") })
        }
        val tr = Region.TURKIYE
        assertFalse(feedKey("s:ai", tr, listOf(tr)).endsWith("|tr"))
    }

    @Test fun markerPatternsStillDistinguishLabelsFromNewsText() {
        assertTrue(Breaking.isMarked("SON DAKİKA HABERİ | Yeni karar açıklandı"))
        assertTrue(Breaking.isMarked("New decision [Breaking]"))
        assertTrue(Breaking.isMarked("Aviso - Última hora"))
        assertFalse(Breaking.isMarked("Maçın son dakikasında gol geldi"))
        assertFalse(Breaking.isMarked("Breaking the cycle"))
    }

    @Test fun newestSortShowsTheNewestVersionOfEachStory() {
        val update = story.copy(time = 300000L, source = "B")
        val other = story.copy(time = 200000L, title = "Other", link = "https://example.org/b")
        val groups = listOf(listOf(other), listOf(story, update))
        assertEquals(listOf(update, other), SortMode.RECENT.orderStories(groups).map { it.first() })
        assertEquals(listOf(story, update), SortMode.POPULAR.orderStories(groups).first())
        assertEquals(other, SortMode.TOP.orderStories(groups).first().first())
    }

    @Test fun feedFormattingCannotSplitStoredStoriesOrShiftFields() {
        val formatted = story.copy(title = "Bugün\r\nhava", source = "Haber\tAjansı", summary = "Bir\nhaber")
        val stories = decode(encode(listOf(formatted, story)))
        assertEquals(2, stories.size)
        assertEquals("Bugün hava", stories.first().title)
        assertEquals("Haber Ajansı", stories.first().source)
        assertEquals("Bir haber", stories.first().summary)
        assertEquals(story.link, stories.first().link)
        assertEquals(story.time, stories.first().time)
        assertEquals(story, stories.last())
    }

    @Test fun atomFeedsChooseNewsLinksAndKeepPublicationDates() {
        val articles = Feeds.parse("""
            <?xml version="1.0"?>
            <feed xmlns="http://www.w3.org/2005/Atom" xml:base="https://example.org/">
              <entry><title>Example news</title>
                <link rel="self" href="https://example.org/feed"/>
                <link rel="enclosure" type="image/png" href="https://example.org/pic.png"/>
                <link rel="alternate" href="https://example.org/story"/>
                <published>2026-12-18T05:47:05.000Z</published>
                <updated>2026-12-18T23:09:49.000Z</updated>
              </entry>
              <entry><title>More news</title><link href="/news"/>
                <summary type="html">&lt;p&gt;A short summary.&lt;/p&gt;</summary>
                <updated>2026-12-19T03:43:00+01:00</updated>
              </entry>
              <entry><title>No article</title><link rel="enclosure" href="/file.mp3"/></entry>
            </feed>
        """.trimIndent(), google = false)
        assertEquals(listOf("https://example.org/story", "https://example.org/news"), articles.map { it.link })
        assertEquals("https://example.org/pic.png", articles.first().image)
        assertEquals(java.time.Instant.parse("2026-12-18T05:47:05Z").toEpochMilli(), articles.first().time)
        assertEquals("A short summary.", articles.last().summary)
        assertEquals(java.time.Instant.parse("2026-12-19T02:43:00Z").toEpochMilli(), articles.last().time)
    }

    @Test fun manualRefreshAndExpiryBypassSharedCache() = runBlocking {
        var clock = 1L
        val cache = FeedRequests { clock }
        var count = 0
        suspend fun request() = cache.load("a") { count++; listOf(story) }
        request()
        request()
        assertEquals(1, count)
        withContext(ManualRefresh) { request() }
        assertEquals(2, count)
        clock += 45_000
        request()
        assertEquals(3, count)
    }

    @Test fun alertMatchesEvenAfterRetitlingOrReset() {
        val history = Breaking.alertKeys(story)
        val reset = AppSettings(notified = history, onboarded = true).resetSetup()
        val renamed = story.copy(title = "Yeni başlık", link = story.link + "?utm_source=feed")
        assertTrue(Breaking.alertKeys(renamed).any { it in reset.notified })
        val settings = reset.copy(alertsFrom = story.time + 1)
        assertTrue(Breaking.candidates(listOf(story), emptyList(), listOf(story), settings, story.time + 60_000).isEmpty())
        assertFalse(Account.canSync("alerts_from"))
    }

    @Test fun indexedGroupsPreserveFirstMatchAndSourceOrder() {
        val articles = (0..140).map { i ->
            story.copy(link = i.toString(), title = "Kent${i%9} liman${i%7} ortak haber proje${i%4} sonuç${i%5}")
        } + story.copy(title = "Kısa")
        val expected = mutableListOf<MutableList<Article>>()
        for (a in articles) {
            val terms = Breaking.words(a.title)
            val group = expected.firstOrNull { g -> terms.size >= 2 && Breaking.joins(terms, g.map { Breaking.words(it.title) }) }
            if (group == null) expected.add(mutableListOf(a)) else group.add(a)
        }
        assertEquals(expected, Breaking.cluster(articles, keepAll = true))
    }
}
