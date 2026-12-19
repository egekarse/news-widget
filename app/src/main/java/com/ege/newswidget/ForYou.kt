package com.ege.newswidget

import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope

/**
 * Bana özel: a feed made only from what this person follows and what Pulse learned they read (outlets, kinds of
 * story, words), across all their country tabs. No top stories are added for being top; a little variety is kept
 * so one outlet or one subject doesn't fill the list. It all runs on the phone.
 */
object ForYou {
    const val ID = "FORYOU"

    internal class Cand(val a: Article, val score: Float, val why: String)

    suspend fun build(ctx: android.content.Context, s: AppSettings, show: (List<Article>) -> Unit = {}): List<Article> = coroutineScope {
        val now = System.currentTimeMillis()
        val keywords = (s.topics.filter { it.startsWith("k:") }.map { it.removePrefix("k:") } + s.alertWords)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { Breaking.norm(it) }.take(8)
        val followed = s.topics.filter { !it.startsWith("k:") && it != "TOP" && it != LATEST && it != ID }
        val custom = s.customOutlets.mapNotNull { it.split('\t').getOrNull(1) }.toSet()
        val home = s.home
        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<Cand>>>()
        val partial = mutableListOf<Cand>()
        var previewStarted = false
        fun offer(batch: List<Cand>) {
            if (previewStarted) return
            partial += batch.filter { s.shows(it.a) && it.a.link !in s.read }.take(12)
            if (partial.size < 3) return
            previewStarted = true
            val snapshot = partial.toList()
            launch {
                val first = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    if (s.personalize) Interests.load(ctx)
                    rank(snapshot, s, now, keywords, Interests::score)
                }
                if (first.isNotEmpty()) show(first)
                else { partial.clear(); previewStarted = false }
            }
        }
        keywords.forEach { k ->
            jobs += async { runCatching { Feeds.search(home, k, "2d") }.getOrDefault(emptyList()).take(8).map { Cand(it, 6f, "k") } }
        }
        val favourites = if (s.personalize) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Interests.load(ctx)
            Interests.preferredSources()
        } else emptyList()
        val sample = TopicSample(s.muted, favourites, now)
        followed.forEach { id ->
            val t = topicOf(id) ?: return@forEach
            jobs += async {
                fun candidates(list: List<Article>) = list.take(12).map { Cand(it, 2.5f, "t:$id") }
                val list = runCatching {
                    Feeds.fetchTopic(home, t, s.international, sample) { offer(candidates(it)) }
                }.getOrDefault(emptyList())
                candidates(list)
            }
        }
        s.tabs().forEach { r ->
            jobs += async {
                fun candidate(a: Article) = Cand(a, if (a.source in custom) 3f else 0f, "o:${r.name}")
                val list = runCatching {
                    Feeds.fetchLatest(r) { offer(it.take(12).map(::candidate)) }
                }.getOrDefault(emptyList())
                list.take(60).map(::candidate)
            }
        }
        val pool = jobs.withPreview(preview = ::offer, checkpoint = { batches ->
            if (show is FeedPreview) {
                val ranked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    if (s.personalize) Interests.load(ctx)
                    rank(batches.flatten(), s, now, keywords, Interests::score)
                }
                if (ranked.isNotEmpty()) show.update(ranked)
            }
        }).flatten()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            if (s.personalize) Interests.load(ctx)
            rank(pool, s, now, keywords, Interests::score)
        }
    }

    internal fun rank(
        pool: List<Cand>, s: AppSettings, now: Long, keywords: List<String>, learnedScore: (Article) -> Float,
    ): List<Article> {
        val read = s.read.toHashSet()
        val terms = keywords.map(Breaking::norm)
        // One vote per URL even if an outlet, a topic and a keyword all surfaced it.
        val byLink = pool.asSequence().filter {
            it.a.link.isNotBlank() && s.shows(it.a) &&
                (it.a.time == 0L || it.a.time in (now - 48 * 3_600_000L)..(now + 15 * 60_000L))
        }.groupBy { it.a.link }.mapValues { (_, candidates) -> candidates.maxBy { it.score } }
        val groups = Breaking.cluster(byLink.values.map { it.a }, keepAll = true)
        val ranked = groups.mapNotNull { stories ->
            // Reading one version also covers alternate headlines for this event.
            if (stories.any { it.link in read }) return@mapNotNull null
            val coverage = (Gundem.sourceCount(stories) - 1).coerceAtMost(4) * 0.2f
            val scored = stories.map { a ->
                val c = byLink.getValue(a.link)
                val hours = if (a.time == 0L) 12f else (now - a.time).coerceAtLeast(0L) / 3_600_000f
                val learned = if (s.personalize) learnedScore(a).coerceIn(-6f, 6f) else 0f
                val title = Breaking.norm(a.title)
                val match = if (terms.any { it in title }) 3f else 0f
                Cand(a, c.score + learned * 1.2f + match - hours * 0.12f + coverage, c.why)
            }
            val best = scored.maxBy { it.score }
            if (best.score <= -2f) null else best to stories
        }.sortedByDescending { it.first.score }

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
        return out.flatten()
    }
}
