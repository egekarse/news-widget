package com.ege.newswidget

/**
 * The story at the top of Gündem and the categories (OLCULER.md, "Öne çıkan haberin kuralı"): the one most outlets
 * wrote about in the last two hours. Gözet collects no reading data, so this is never called "most read".
 */
internal object Featured {
    private const val HOUR = 3_600_000L

    fun first(stories: List<List<Article>>, now: Long = System.currentTimeMillis()): List<List<Article>> {
        if (stories.size < 2) return stories
        val usable = stories.filterNot { Gundem.filler(Breaking.cleanTitle(it.first().title)) }
        fun outlets(story: List<Article>, window: Long) =
            Gundem.sourceCount(story.filter { it.time > 0L && now - it.time in 0..window })
        fun newest(story: List<Article>) = story.maxOf { it.time }
        fun best(window: Long, least: Int) = usable.map { it to outlets(it, window) }.filter { it.second >= least }
            .maxWithOrNull(compareBy<Pair<List<Article>, Int>> { it.second }.thenBy { newest(it.first) })?.first
        val pick = best(2 * HOUR, 3) ?: best(24 * HOUR, 2) ?: return stories
        return listOf(pick) + stories.filter { it !== pick }
    }
}
