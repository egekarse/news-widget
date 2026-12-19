package com.ege.newswidget

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FeedWarmupTest {
    private val s = AppSettings(topics = listOf("TECHNOLOGY", "TOP", WORLD_TOPIC, LATEST, "s:gaming"),
        regions = listOf(Region.TURKIYE, Region.USA), translate = true)

    @Test fun queueSkipsVisibleAndUnselectedListsAndSharesGlobalPages() {
        val visible = feedKey("TOP", Region.USA, s.tabs(), true)
        val queue = upcomingFeeds(s, visible, Region.USA)
        assertFalse(queue.any { it.key == visible })
        assertEquals("TURKIYE|TOP", queue.first().key)
        assertEquals(1, queue.count { it.topic.id == WORLD_TOPIC })
        assertEquals(1, queue.count { it.topic.id == ForYou.ID })
        assertEquals(9, queue.distinctBy { it.key }.size)
        assertEquals(listOf(Region.USA, Region.TURKIYE), queue.filter { it.topic.id == LATEST }.map { it.region })
        assertFalse(queue.any { it.topic.id == "s:politics" })
        assertFalse(upcomingFeeds(s, personalKey(s), s.home).any { it.topic.id == ForYou.ID })
        assertFalse(upcomingFeeds(s, worldKey(s), s.home).any { it.topic.id == WORLD_TOPIC })
    }

    @Test fun skipsCachedPagesAndRecoversAfterFailedPage() = runBlocking {
        val queue = upcomingFeeds(s, personalKey(s), s.home)
        val loaded = mutableListOf<String>()
        warmSequentially(queue, { it == queue.first().key }) {
            assertNotNull(currentCoroutineContext()[FeedWarmup.Key])
            loaded += it.key
            if (loaded.size == 1) error("timeout")
        }
        assertEquals(queue.drop(1).map { it.key }, loaded)
    }

    @Test fun navigatingAwayStopsTheQueue() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var calls = 0
        val job = launch {
            warmSequentially(upcomingFeeds(s, personalKey(s), s.home), { false }) {
                calls++
                started.complete(Unit)
                awaitCancellation()
            }
        }
        started.await()
        job.cancelAndJoin()
        assertEquals(1, calls)
    }
}
