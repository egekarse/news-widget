package com.ege.newswidget

import android.content.Context
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

// Reserve the majority of the connection slots for the visible page and alerts.
internal object FeedWarmup : AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<FeedWarmup>
    private val slots = Semaphore(3)

    suspend fun <T> request(block: suspend () -> T): T =
        if (coroutineContext[Key] != null) slots.withPermit { block() } else block()
}

internal data class UpcomingFeed(val key: String, val topic: Topic, val region: Region) {
    suspend fun fetch(context: Context, s: AppSettings): List<Article> = when (topic.id) {
        ForYou.ID -> ForYou.build(context, s)
        "TOP" -> Feeds.topWithOutlets(region)
        else -> Feeds.fetchTopic(region, topic, s.international)
    }
}

// Never infer a country from the display language. Personal and world feeds are shared across tabs.
internal fun upcomingFeeds(s: AppSettings, visible: String, current: Region): List<UpcomingFeed> {
    val tabs = s.tabs()
    val countries = (listOf(current) + tabs).distinct().filter { it in tabs }
    val selected = (s.topics + ForYou.ID).distinct()
    val order = (listOf("TOP", LATEST, ForYou.ID, WORLD_TOPIC) + selected).distinct().filter { it in selected }
    return buildList {
        for (id in order) {
            val topic = topicOf(id) ?: continue
            when (id) {
                ForYou.ID -> add(UpcomingFeed(personalKey(s), topic, s.home))
                WORLD_TOPIC -> add(UpcomingFeed(worldKey(s), topic, Region.TURKIYE))
                else -> for (r in countries) add(UpcomingFeed(feedKey(id, r, tabs, s.translate), topic, r))
            }
        }
    }.filterNot { it.key == visible }
}

internal suspend fun warmSequentially(
    queue: List<UpcomingFeed>,
    fresh: suspend (String) -> Boolean,
    load: suspend (UpcomingFeed) -> Unit,
) {
    for (feed in queue) {
        coroutineContext.ensureActive()
        if (fresh(feed.key)) continue
        try {
            withContext(FeedWarmup) { load(feed) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep the last good copy. Opening the page will retry this one.
        }
    }
}
