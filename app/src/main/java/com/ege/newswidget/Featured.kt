package com.ege.newswidget

import kotlin.math.exp
import kotlin.math.ln

/**
 * The story at the top of Gündem and the categories (OLCULER.md, "Öne çıkan haberin kuralı"): the one most widely carried
 * lately, with no hard time window (Ege, Dec 29: "1 saatlik süre akışkan olmalı"). Each outlet counts once, and its weight
 * fades with the age of its newest piece on the story. The story on top stays until another is clearly ahead of it, or it
 * fades below [Balance.keep]. Gözet collects no reading data, so this is never called "most read".
 */
internal object Featured {
    private const val MIN = 60_000L

    /** The balance, tuned on the stored days (OLCULER.md). */
    data class Balance(
        /** An outlet's weight halves this long after its newest piece on the story. */
        val half: Long = 60 * MIN,
        /** A story needs this much weight, and [least] outlets in [span], to be featured. */
        val enter: Float = 2.2f,
        val least: Int = 3,
        val span: Long = 6 * 60 * MIN,
        /** The story on top keeps its place while it has this much weight. */
        val keep: Float = 1.0f,
        /** In a quiet hour (no story has [enter]), it keeps its place down to this weight: about 3 hours after its last piece. */
        val rest: Float = 0.1f,
        /** Another story takes the place when it has [ratio] times the weight of the one on top, plus [extra]. */
        val ratio: Float = 1.25f,
        val extra: Float = 0.5f,
    )

    val BALANCE = Balance()

    /** A story's weight now: each outlet once, by its newest piece, halving every [Balance.half]. */
    fun weight(story: List<Article>, now: Long, b: Balance = BALANCE): Float {
        val newest = HashMap<String, Long>()
        for (a in story) {
            if (a.time <= 0L || a.time > now + 5 * MIN) continue
            val k = Gundem.sourceKey(a)
            if (k.isEmpty()) continue
            if (a.time > (newest[k] ?: 0L)) newest[k] = a.time
        }
        val rate = ln(2.0) / b.half
        return newest.values.sumOf { exp(-rate * (now - it).coerceAtLeast(0L)) }.toFloat()
    }

    private fun outlets(story: List<Article>, now: Long, span: Long) =
        Gundem.sourceCount(story.filter { it.time > 0L && now - it.time in -5 * MIN..span })

    /** The stories with the featured one first, and the links to keep for the next refresh (empty: nothing to keep). */
    class Choice(val stories: List<List<Article>>, val held: Set<String>)

    /**
     * [held] holds the links of the story featured at the last refresh of the same list (kept on the phone only). A story
     * that shares one of them is that story, however its group changed since.
     */
    fun choose(stories: List<List<Article>>, now: Long = System.currentTimeMillis(), held: Set<String> = emptySet(),
               b: Balance = BALANCE): Choice {
        if (stories.size < 2) return Choice(stories, emptySet())
        val usable = stories.filterNot { Gundem.filler(Breaking.cleanTitle(it.first().title)) }
        val scored = usable.map { it to weight(it, now, b) }
        val best = scored.filter { (s, w) -> w >= b.enter && outlets(s, now, b.span) >= b.least }
            .maxWithOrNull(compareBy<Pair<List<Article>, Float>> { it.second }.thenBy { p -> p.first.maxOf { it.time } })
        // A quiet hour: the freshest of the stories two outlets carried today.
        val today = if (best != null) emptyList() else scored.filter { (s, _) -> outlets(s, now, 24 * 60 * MIN) >= 2 }
        val challenger = best ?: today.maxWithOrNull(compareBy<Pair<List<Article>, Float>> { it.second }.thenBy { p -> p.first.maxOf { it.time } })
        val kept = if (held.isEmpty()) null else scored.firstOrNull { (s, _) -> s.any { it.link in held } }
        // The story on top stays while it still carries weight (less in a quiet hour) and nothing is clearly ahead.
        val stays = kept != null && (kept.second >= b.keep || best == null && kept.second >= b.rest && today.any { it.first === kept.first }) &&
            (challenger == null || challenger.first === kept.first || challenger.second < kept.second * b.ratio + b.extra)
        val pick = (if (stays) kept!! else challenger)?.first ?: return Choice(stories, emptySet())
        return Choice(listOf(pick) + stories.filter { it !== pick }, pick.map { it.link }.take(40).toSet())
    }

    fun first(stories: List<List<Article>>, now: Long = System.currentTimeMillis()) = choose(stories, now).stories
}

/** The featured story of each list, kept on this phone only (never synced), so the top doesn't flicker between refreshes. */
internal object FeaturedMemory {
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("featured", android.content.Context.MODE_PRIVATE)
    fun get(context: android.content.Context, feed: String): Set<String> = prefs(context).getStringSet(feed, null).orEmpty()
    fun put(context: android.content.Context, feed: String, links: Set<String>) {
        prefs(context).edit().apply { if (links.isEmpty()) remove(feed) else putStringSet(feed, links) }.apply()
    }
}
