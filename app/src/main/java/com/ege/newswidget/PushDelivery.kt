package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.Calendar

/**
 * What the owner of this phone would still see of a story the server chose: muted outlets, words and categories
 * are taken out first. Null when nothing is left, or when what is left would not have been enough by itself.
 * The server knows none of these choices.
 */
internal fun PushStory.forReader(s: AppSettings, now: Long): List<Article>? {
    if (!s.onboarded || !s.breaking || region !in s.breakingRegions || now - sentAt > kind.fresh) return null
    val kept = articles.filter { it.time >= s.alertsFrom && s.showsStory(articles, it) }
    if (kept.isEmpty()) return null
    if (kept.size == articles.size) return kept
    val leading = if (front) kept.map { it.link }.toSet() else emptySet()
    val enough = Gundem.sourceCount(kept) >= s.sensitivity.outlets ||
        AlertPriority.select(kept, leading, s, now, region.lang).isNotEmpty()
    // The line may only be shown while the headline it comes from is still there.
    return kept.takeIf { enough && articles.first() in kept }
}

/**
 * A server's Öne çıkan as this phone's owner would see it, or null. The server keeps the day's limits for everyone; this
 * phone's own history can still be fuller (its own check found one, a breaking alert just went out, a digest said it).
 * Gaps are counted from when the server chose a story, so one that arrives late never blocks the next.
 */
internal fun PushStory.asHighlight(s: AppSettings, now: Long, interest: (Article) -> Float = { 0f }): Digest.Entry? {
    if (!s.onboarded || !s.highlights || region != s.home || now - sentAt > kind.fresh) return null
    fun clock(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
    val ordinary = Highlights.due(s.highlightTimes, clock(sentAt)) && Highlights.due(emptyList(), clock(now), alerts = s.alertTimes)
    val big = fresh >= Highlights.BIG_OUTLETS && Highlights.bigDue(s.highlightTimes, clock(sentAt)) &&
        Highlights.bigDue(emptyList(), clock(now), others = s.alertTimes + s.lastDigestAt)
    if (!big && !(ordinary && fresh >= Highlights.minFresh(s.highlightTimes, clock(sentAt)))) return null
    val lead = articles.first()
    val kept = articles.filter(s::shows)
    // The line may only be shown while the headline it comes from is still there, and with enough outlets left.
    if (lead !in kept || !s.shows(lead.copy(title = line)) || (kept.size < articles.size && Gundem.sourceCount(kept) < Highlights.MIN_OUTLETS)) return null
    val seen = (s.notified + s.digestSeen).toHashSet()
    val recent = Breaking.recentStories(s)
    if (Breaking.norm(line) in seen || kept.any { a -> Breaking.alertKeys(a).any { it in seen } ||
            Breaking.words(Breaking.cleanTitle(a.title)).let { w -> recent.any { Breaking.sameStory(w, it) } } }) return null
    return Digest.Entry(lead, line, kept).takeIf { !s.personalize || interest(lead) > -2f }
}

private suspend fun receiveHighlight(context: Context, story: PushStory) {
    if (!Decisions.current(context) || !channelAllowed(context, Highlights.CHANNEL)) return
    // The lock and history of the phone's own check (HighlightWorker), so neither repeats the other.
    Breaking.checking.withLock {
        val s = context.appStore.data.first().appSettings()
        Interests.enabled = s.personalize
        if (s.personalize) Interests.load(context)
        val entry = story.asHighlight(s, System.currentTimeMillis(), Interests::score) ?: return
        val keys = entry.related.flatMap(Breaking::alertKeys) + Breaking.norm(entry.line)
        context.editApp {
            it.copy(digestSeen = it.digestSeen + keys.distinct(),
                highlightTimes = (it.highlightTimes + story.sentAt).filter { t -> story.sentAt - t < 2 * 86_400_000L })
        }
        Highlights.post(context, entry, feedback = s.personalize)
    }
}

/** Runs a server message through the same checks as the phone's own. */
internal suspend fun receivePush(context: Context, story: PushStory) {
    when (story.kind) {
        PushKind.BREAKING -> receiveBreaking(context, story)
        PushKind.HIGHLIGHT -> receiveHighlight(context, story)
        // Waits for the app's own rule for chosen categories (kural/...); until then no phone joins their topics.
        PushKind.CATEGORY -> Unit
    }
}

private suspend fun receiveBreaking(context: Context, story: PushStory) {
    if (!Decisions.current(context) || !channelAllowed(context, "breaking")) return
    Breaking.checking.withLock {
        val s = context.appStore.data.first().appSettings()
        val now = System.currentTimeMillis()
        val kept = story.forReader(s, now) ?: return
        AlertDelivery.deliver(context, s, listOf(listOf(kept)), now, story)
    }
}

/** The topics this phone should be in: none for a kind that is off, here or in Android's settings. */
internal fun pushTopics(s: AppSettings, breaking: Boolean, highlights: Boolean): Set<String> {
    if (!s.onboarded) return emptySet()
    val topics = mutableSetOf<String>()
    if (s.breaking && breaking) {
        topics += s.breakingRegions.filter { it in SERVER_REGIONS }.map { PushStory.topic(it, s.sensitivity) }
        if (topics.isNotEmpty() && !s.quietNights) topics += PushStory.NIGHT
    }
    if (s.highlights && highlights && s.home in SERVER_REGIONS) topics += PushStory.highlights(s.home)
    return topics
}

/** Countries the server watches. The phone's own check covers the rest. */
internal val SERVER_REGIONS = setOf(Region.TURKIYE)
