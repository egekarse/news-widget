package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class SharedSummariesTest {
    @Test fun aSecondDeviceAndConcurrentOpensReuseTheFirstArticle() = runBlocking {
        val shared = mutableMapOf<String, String>()
        fun device() = SharedSummaries(
            read = { id -> shared[id]?.let { SummaryLookup.Hit(it) } ?: SummaryLookup.Missing },
            publish = { id, text -> shared.getOrPut(id) { text } },
        )
        var calls = 0
        val first = device()
        val key = AiSummary.key("a", "https://www.example.org/story?utm_source=rss")
        val requests = List(4) { async { first.resolve(key) { calls++; yield(); "summary" } } }
        assertEquals(List(4) { "summary" }, requests.awaitAll())
        val second = device()
        assertEquals("summary", second.resolve(AiSummary.key("a", "https://example.org/story#top")) { error("duplicate") })
        assertEquals(1, calls)
    }

    @Test fun failedReadsNeverSpendQuotaOrPoisonTheCache() = runBlocking {
        var online = false
        val repository = SharedSummaries({ if (online) SummaryLookup.Hit("shared") else SummaryLookup.Unavailable },
            { _, _ -> error("unexpected write") })
        assertNull(repository.resolve("story") { error("unexpected generation") })
        online = true
        assertEquals("shared", repository.resolve("story") { error("unexpected generation") })
    }

    @Test fun redirectsAndConcurrentPublishersReuseCommittedText() = runBlocking {
        val redirect = SharedSummaries({ if (it == "google") SummaryLookup.Hit("old") else SummaryLookup.Missing },
            { _, text -> text })
        assertEquals("old", redirect.resolve("direct", "google") { error("unexpected generation") })
        val race = SharedSummaries({ SummaryLookup.Missing }, { _, _ -> "winner" })
        assertEquals("winner", race.resolve("story") { "my draft" })
        assertEquals("winner", race.resolve("story") { error("unexpected generation") })
    }
}
