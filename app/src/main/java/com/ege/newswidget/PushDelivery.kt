package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock

/**
 * What the owner of this phone would still see of a story the server chose: muted outlets, words and categories
 * are taken out first. Null when nothing is left, or when what is left would not have been enough by itself.
 * The server knows none of these choices.
 */
internal fun PushStory.forReader(s: AppSettings, now: Long): List<Article>? {
    if (!s.onboarded || !s.breaking || region !in s.breakingRegions || now - sentAt > PushStory.FRESH) return null
    val kept = articles.filter { it.time >= s.alertsFrom && s.showsStory(articles, it) }
    if (kept.isEmpty()) return null
    if (kept.size == articles.size) return kept
    val leading = if (front) kept.map { it.link }.toSet() else emptySet()
    val enough = Gundem.sourceCount(kept) >= s.sensitivity.outlets ||
        AlertPriority.select(kept, leading, s, now, region.lang).isNotEmpty()
    // The line may only be shown while the headline it comes from is still there.
    return kept.takeIf { enough && articles.first() in kept }
}

/** Runs a server alert through the same checks as the phone's own. */
internal suspend fun receivePush(context: Context, story: PushStory) {
    if (!Decisions.current(context) || !channelAllowed(context, "breaking")) return
    Breaking.checking.withLock {
        val s = context.appStore.data.first().appSettings()
        val now = System.currentTimeMillis()
        val kept = story.forReader(s, now) ?: return
        AlertDelivery.deliver(context, s, listOf(listOf(kept)), now, story)
    }
}

/** The topics this phone should be in. None when breaking alerts are off, here or in Android's settings. */
internal fun pushTopics(s: AppSettings, allowed: Boolean): Set<String> {
    if (!s.onboarded || !s.breaking || !allowed) return emptySet()
    val countries = s.breakingRegions.filter { it in SERVER_REGIONS }.map { PushStory.topic(it, s.sensitivity) }
    return if (countries.isEmpty() || s.quietNights) countries.toSet() else countries.toSet() + PushStory.NIGHT
}

/** Countries the server watches. The phone's own check covers the rest. */
internal val SERVER_REGIONS = setOf(Region.TURKIYE)
