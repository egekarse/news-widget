package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Bana özel: a feed made only from what this person follows and what Pulse learned they read (outlets, kinds of
 * story, words), across all their country tabs. No top stories are added for being top; a little variety is kept
 * so one outlet or one subject doesn't fill the list. It all runs on the phone.
 */
object ForYou {
    const val ID = "FORYOU"

    private class Cand(val a: Article, var score: Float, val why: String)

    suspend fun build(ctx: android.content.Context, s: AppSettings): List<Article> = coroutineScope {
        val now = System.currentTimeMillis()
        val keywords = (s.topics.filter { it.startsWith("k:") }.map { it.removePrefix("k:") } + s.alertWords)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { Breaking.norm(it) }.take(8)
        val followed = s.topics.filter { !it.startsWith("k:") && it != "TOP" && it != LATEST && it != ID }.take(8)
        val custom = s.customOutlets.mapNotNull { it.split('\t').getOrNull(1) }.toSet()
        val home = s.home
        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<Cand>>>()
        keywords.forEach { k ->
            jobs += async { runCatching { Feeds.search(home, k, "2d") }.getOrDefault(emptyList()).take(8).map { Cand(it, 6f, "k") } }
        }
        followed.forEach { id ->
            val t = topicOf(id) ?: return@forEach
            jobs += async { runCatching { Feeds.fetchTopic(home, t) }.getOrDefault(emptyList()).take(12).map { Cand(it, 2.5f, "t:$id") } }
        }
        // Every country tab's own outlets: the pool the learned interests choose from.
        s.tabs().forEach { r ->
            jobs += async {
                runCatching { Feeds.fetchLatest(r) }.getOrDefault(emptyList()).take(60)
                    .map { Cand(it, if (it.source in custom) 3f else 0f, "o:${r.name}") }
            }
        }
        val read = s.read.toHashSet()
        val all = jobs.awaitAll().flatten()
            .filter { it.a.link !in read && s.shows(it.a) && (it.a.time == 0L || it.a.time > now - 48 * 3_600_000L) }
        Interests.load(ctx)

        // One entry per story; the strongest reason wins.
        val groups = Breaking.cluster(all.map { it.a }, keepAll = true)
        val byLink = all.groupBy { it.a.link }
        val ranked = groups.map { g ->
            val best = g.flatMap { byLink[it.link].orEmpty() }.maxBy { it.score }
            val hours = if (best.a.time == 0L) 12f else (now - best.a.time) / 3_600_000f
            val learned = Interests.score(best.a).coerceIn(-6f, 6f)
            val kw = keywords.any { Breaking.norm(best.a.title).contains(Breaking.norm(it)) }
            Cand(best.a, best.score + learned * 1.2f + (if (kw) 3f else 0f) - hours * 0.12f + (g.map { it.source }.distinct().size - 1) * 0.2f, best.why) to g
        }.filter { it.first.score > -2f }.sortedByDescending { it.first.score }

        // Variety: each further story from the same outlet or subject counts a little less.
        val seenSource = HashMap<String, Int>(); val seenKind = HashMap<String, Int>()
        val left = ranked.toMutableList()
        val out = mutableListOf<List<Article>>()
        while (left.isNotEmpty() && out.size < 60) {
            val pick = left.maxBy { (c, _) ->
                c.score - (seenSource[c.a.source] ?: 0) * 1.2f - (seenKind[c.why] ?: 0) * 0.5f
            }
            left.remove(pick)
            out += listOf(pick.first.a) + pick.second.filter { it.link != pick.first.a.link }.take(4)
            seenSource.merge(pick.first.a.source, 1, Int::plus)
            seenKind.merge(pick.first.why, 1, Int::plus)
        }
        out.flatten()
    }
}
