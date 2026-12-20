package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File

/**
 * Learns what the user likes, only on this phone: outlets, kinds of story and headline words get a
 * score from what they open, read to the end, listen to, save, share, like and dislike.
 * Old habits fade a little every day. Scores sync for signed-in users. Reading history stays local.
 */
object Interests {
    /** Changes whenever the scores change, so lists can update. */
    @Volatile var enabled = false
    val version = MutableStateFlow(0)
    private val hearts = StoryLikes()
    private val reduced = StoryLikes()
    private val reducedIds = MutableStateFlow<Set<String>>(emptySet())
    val less = reducedIds.asStateFlow()
    private val likedIds = MutableStateFlow<Set<String>>(emptySet())
    val liked = likedIds.asStateFlow()
    private val scores = HashMap<String, Float>()
    private val writer = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val disk = Mutex()
    private var lastDecay = 0L
    private var loaded = false
    private var hasPenalties = false
    private const val DAY = 24 * 3_600_000L

    /** How strongly each thing the user does counts. */
    enum class Signal(val weight: Float) { OPEN(1f), READ(1.5f), LISTEN(1f), SAVE(2f), SHARE(2f), LIKE(4f), DISLIKE(-4f), BACK_OUT(-0.5f) }

    private fun file(ctx: Context) = File(ctx.filesDir, "interests.json")

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val local = JSONObject(file(ctx).readText())
            read(local)
            reduced.restore(local.optString("_reduced"))
            reducedIds.value = reduced.ids()
            hearts.restore(local.optString("_hearts"))
            likedIds.value = hearts.ids()
        }
        decay()
    }

    private fun read(j: JSONObject) {
        val fresh = mutableMapOf<String, Float>()
        j.keys().forEach { k ->
            if (k.startsWith("src:") || k.startsWith("kind:") || k.startsWith("w:") || k.startsWith("avoid:")) {
                val value = j.optDouble(k).toFloat()
                // Legacy downvotes mixed publisher, category and single-word penalties.
                if (value.isFinite() && (value >= 0 || k.startsWith("avoid:"))) fresh[k] = value.coerceIn(-20f, 20f)
            }
        }
        scores.clear()
        scores.putAll(fresh)
        hasPenalties = fresh.keys.any { it.startsWith("avoid:") }
        lastDecay = j.optLong("_decay", 0L).coerceIn(0L, System.currentTimeMillis())
    }

    private fun decay() {
        val now = System.currentTimeMillis()
        if (lastDecay == 0L) { lastDecay = now; return }
        val days = ((now - lastDecay) / DAY).toInt()
        if (days <= 0) return
        val f = Math.pow(0.97, days.toDouble()).toFloat()
        scores.replaceAll { _, v -> v * f }
        scores.entries.removeIf { kotlin.math.abs(it.value) < 0.05f }
        lastDecay += days * DAY
    }

    /** Copy under the lock. JSON and disk work run outside it, off the UI thread. */
    fun snapshot(ctx: Context): String = snapshot(ctx, local = false)

    private fun snapshot(ctx: Context, local: Boolean): String {
        val (entries, timestamp, likes) = synchronized(this) {
            load(ctx)
            Triple(scores.toMap(), lastDecay, if (local) hearts.encode() to reduced.encode() else null)
        }
        val j = JSONObject()
        if (likes != null) j.put("_hearts", likes.first).put("_reduced", likes.second)
        entries.forEach { (k, v) -> j.put(k, v.toDouble()) }
        return j.put("_decay", timestamp).toString()
    }

    private fun changed(ctx: Context) {
        val app = ctx.applicationContext
        val revision = version.value + 1
        version.value = revision
        writer.launch {
            disk.withLock {
                if (revision != version.value) return@withLock
                val target = file(app)
                val temp = File(app.filesDir, "interests.json.part")
                try {
                    temp.writeText(snapshot(app, local = true))
                    java.nio.file.Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
                } catch (_: java.io.IOException) {
                    // Keep the last complete file. The next signal retries the entire snapshot.
                } finally {
                    temp.delete()
                }
            }
        }
    }

    private fun features(a: Article): List<Pair<String, Float>> =
        listOfNotNull(
            a.source.takeIf { it.isNotBlank() }?.let { "src:$it" to 1f },
            Classify.of(a)?.let { "kind:$it" to 1f },
        ) + Breaking.words(a.title).take(8).map { "w:$it" to 0.4f }

    @Synchronized
    fun record(ctx: Context, a: Article, signal: Signal) {
        if (!enabled) return
        load(ctx)
        if (signal == Signal.DISLIKE || signal == Signal.LIKE) return rate(ctx, a, signal)
        if (signal.weight < 0f) {
            reduceSimilarContent(scores, a.title, signal.weight)
            hasPenalties = true
        } else {
            features(a).forEach { (k, w) ->
                scores[k] = ((scores[k] ?: 0f) + signal.weight * w).coerceIn(-20f, 20f)
            }
        }
        changed(ctx)
    }

    @Synchronized
    fun rate(ctx: Context, article: Article, signal: Signal?) {
        if (!enabled) return
        load(ctx)
        val changedLike = hearts.set(article, signal == Signal.LIKE)
        val changedLess = reduced.set(article, signal == Signal.DISLIKE)
        if (!changedLike && !changedLess) return
        if (changedLike) likedIds.value = hearts.ids()
        if (changedLess) reducedIds.value = reduced.ids()
        changed(ctx)
    }

    /** Above about 2: the user likes stories like this. Below about -2: they'd rather not see them. */
    @Synchronized
    fun score(a: Article): Float {
        if (!enabled) return 0f
        val positive = features(a).sumOf { (k, w) -> ((scores[k] ?: 0f) * w).toDouble() }.toFloat()
        val penalty = if (hasPenalties) contentPenalty(scores, a.title) else 0f
        return positive + penalty + hearts.bonus(a.title) - (2f * reduced.bonus(a.title)).coerceAtMost(6f)
    }

    @Synchronized
    fun restore(ctx: Context, raw: String) {
        load(ctx)
        read(JSONObject(raw))
        loaded = true
        decay()
        changed(ctx)
    }

    @Synchronized
    fun preferredSources(): List<String> = scores.entries.asSequence()
        .filter { it.key.startsWith("src:") && it.value >= 1.5f }
        .sortedByDescending { it.value }.map { it.key.removePrefix("src:") }.toList()

    // Removing a preference never mutes a publisher or deletes reading history.
    @Synchronized
    fun applySources(ctx: Context, before: List<String>, after: List<String>, clear: Boolean) {
        load(ctx)
        if (clear) {
            val app = ctx.applicationContext
            writer.launch {
                try { app.clearNotificationVotes() } catch (_: java.io.IOException) { /* Storage unavailable. */ }
            }
            reduced.restore("")
            reducedIds.value = emptySet()
            hearts.restore("")
            likedIds.value = emptySet()
            scores.clear()
            hasPenalties = false
            lastDecay = System.currentTimeMillis()
        }
        updateSourceScores(scores, if (clear) emptyList() else before, after)
        changed(ctx)
    }
}

internal fun updateSourceScores(scores: MutableMap<String, Float>, before: List<String>, after: List<String>) {
    val removed = before.toSet() - after.toSet()
    val added = after.toSet() - before.toSet()
    removed.forEach { scores.remove("src:$it") }
    added.filter { it.isNotBlank() }.forEach { scores["src:$it"] = Interests.Signal.LIKE.weight }
}

private val genericTerms = setOf("dakika", "resmi", "açıkla", "gelişm", "haberi", "sonucu", "bugün",
            "hakkın", "kararı", "belli", "yapıld", "sonuçl", "geliyo", "geldi", "yayıml", "başlad", "edildi")

internal fun contentTerms(title: String) = Breaking.words(Breaking.cleanTitle(title)).filterTo(mutableSetOf()) {
    it !in genericTerms && it.none(Char::isDigit)
}

// Match two terms from the same downvoted story, even with a different publisher or word order.
// Never deduct from a publisher, a whole category or a single shared word.
private inline fun contentPairs(title: String, visit: (String) -> Unit) =
    termPairs(contentTerms(title).take(7).sorted(), visit)

private inline fun termPairs(words: List<String>, visit: (String) -> Unit) {
    for (i in words.indices) for (j in i + 1 until words.size) visit("avoid:${words[i]}|${words[j]}")
}

internal fun reduceSimilarContent(scores: MutableMap<String, Float>, title: String, weight: Float) {
    contentPairs(title) { key -> scores[key] = ((scores[key] ?: 0f) + weight).coerceIn(-6f, 0f) }
    val negatives = scores.keys.filter { it.startsWith("avoid:") }
    if (negatives.size > 768) negatives.sortedByDescending { scores[it] }.take(negatives.size - 768).forEach(scores::remove)
}

internal fun contentPenalty(scores: Map<String, Float>, title: String): Float {
    var penalty = 0f
    contentPairs(title) { key -> penalty = minOf(penalty, scores[key] ?: 0f) }
    return penalty
}

// Local only. Keep the original terms so undoing a heart works even after a headline changes.
// The bonus is independent of reading scores and never changes an outlet's standing.
internal fun heartId(link: String): String = java.util.Base64.getUrlEncoder().withoutPadding()
    .encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(link.toByteArray()))

internal class StoryLikes {
    private val stories = linkedMapOf<String, List<String>>()
    private val matches = mutableMapOf<String, Int>()
    private val limit = 500

    fun ids() = stories.keys.toSet()

    fun set(article: Article, value: Boolean): Boolean {
        val id = heartId(article.link)
        if (stories.containsKey(id) == value) return false
        if (value) {
            if (stories.size == limit) remove(stories.keys.first())
            add(id, contentTerms(article.title).take(7).sorted())
        } else remove(id)
        return true
    }

    private fun add(id: String, words: List<String>) {
        stories[id] = words
        termPairs(words) { matches[it] = (matches[it] ?: 0) + 1 }
    }

    private fun remove(id: String) {
        val words = stories.remove(id) ?: return
        termPairs(words) {
            val count = matches.getValue(it)
            if (count == 1) matches.remove(it) else matches[it] = count - 1
        }
    }

    fun bonus(title: String): Float {
        if (matches.isEmpty()) return 0f
        var best = 0
        contentPairs(title) { best = maxOf(best, matches[it] ?: 0) }
        return minOf(best, 2) * 2f
    }

    fun encode() = stories.entries.joinToString("\n") { (id, words) -> id + " " + words.joinToString(" ") }

    fun restore(raw: String) {
        stories.clear()
        matches.clear()
        raw.lineSequence().take(limit).forEach { line ->
            val id = line.substringBefore(' ')
            if (id.length == 43 && id !in stories) {
                add(id, line.substringAfter(' ', "").split(' ').filter { it.isNotBlank() }.take(7))
            }
        }
    }
}
