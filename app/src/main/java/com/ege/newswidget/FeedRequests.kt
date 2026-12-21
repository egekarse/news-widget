package com.ege.newswidget

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

internal object ManualRefresh : AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<ManualRefresh>
}

/** Reuse parsed RSS between the foreground alert check, tabs and personalised feed. */
internal class FeedRequests(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private class Slot {
        val lock = Mutex()
        @Volatile var revision = 0L
        var at = 0L
        var stories = emptyList<Article>()
        var weight = 0L
    }
    private val slots = LinkedHashMap<String, Slot>(64, .75f, true)
    private var used = 0L

    suspend fun load(key: String, fetch: suspend () -> List<Article>): List<Article> {
        val slot = synchronized(slots) {
            slots.getOrPut(key) { Slot() }.also { trim() }
        }
        val manual = coroutineContext[ManualRefresh.Key] != null
        val revision = slot.revision
        return slot.lock.withLock {
            // A pull still bypasses an older cached response. If another consumer
            // just finished this exact request while we waited, use its fresh result.
            if ((!manual || revision != slot.revision) && slot.stories.isNotEmpty() && now() - slot.at in 0L until 45_000L) {
                return@withLock slot.stories
            }
            val stories = fetch()
            if (stories.isNotEmpty()) {
                val weight = stories.sumOf { a ->
                    128L + a.title.length + a.link.length + a.summary.length + a.content.length +
                        a.source.length + a.image.length + a.site.length
                }
                synchronized(slots) {
                    if (slots[key] === slot && weight <= 1_000_000) {
                        used += weight - slot.weight
                        slot.stories = stories
                        slot.weight = weight
                        slot.at = now()
                        slot.revision++
                        trim()
                    }
                }
            }
            stories
        }
    }

    private fun trim() {
        val it = slots.values.iterator()
        while (slots.size > 80 || used > 4_000_000) {
            used -= it.next().weight
            it.remove()
        }
    }
}

// One retry on an empty cold start. Retain successful source responses in the RSS cache.
internal suspend fun retryColdTop(
    stillEmpty: () -> Boolean,
    pause: suspend () -> Unit = { kotlinx.coroutines.delay(850) },
    fetch: suspend () -> List<Article>,
): List<Article> {
    try {
        val first = fetch()
        if (first.isNotEmpty() || !stillEmpty()) return first
    } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        if (!stillEmpty()) throw failure
    }
    pause()
    return fetch()
}
