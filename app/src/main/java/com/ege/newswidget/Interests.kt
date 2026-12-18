package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val scores = HashMap<String, Float>()
    private var lastDecay = 0L
    private var loaded = false
    private const val DAY = 24 * 3_600_000L

    /** How strongly each thing the user does counts. */
    enum class Signal(val weight: Float) { OPEN(1f), READ(1.5f), LISTEN(1f), SAVE(2f), SHARE(2f), LIKE(4f), DISLIKE(-4f), BACK_OUT(-0.5f) }

    private fun file(ctx: Context) = File(ctx.filesDir, "interests.json")

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val j = JSONObject(file(ctx).readText())
            lastDecay = j.optLong("_decay", 0L)
            j.keys().forEach { k -> if (!k.startsWith("_")) scores[k] = j.getDouble(k).toFloat() }
        }
        decay()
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

    private fun save(ctx: Context) {
        val j = JSONObject()
        scores.forEach { (k, v) -> j.put(k, v.toDouble()) }
        j.put("_decay", lastDecay)
        runCatching { file(ctx).writeText(j.toString()) }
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
        features(a).forEach { (k, w) ->
            scores[k] = ((scores[k] ?: 0f) + signal.weight * w).coerceIn(-20f, 20f)
        }
        save(ctx)
        version.value++
    }

    /** Above about 2: the user likes stories like this. Below about -2: they'd rather not see them. */
    @Synchronized
    fun score(a: Article): Float = if (!enabled) 0f else features(a).sumOf { (k, w) -> ((scores[k] ?: 0f) * w).toDouble() }.toFloat()

    /** Reads the scores again, e.g. after they came back from the user's account. */
    @Synchronized
    fun reload(ctx: Context) {
        scores.clear(); loaded = false
        load(ctx)
        version.value++
    }

    @Synchronized
    fun reset(ctx: Context) {
        scores.clear()
        save(ctx)
        version.value++
    }

    /** What it learned, strongest first: liked outlets and words, then disliked ones. */
    @Synchronized
    fun summary(): Pair<List<String>, List<String>> {
        fun label(k: String) = k.substringAfter(':')
        val shown = scores.filter { it.key.startsWith("src:") || it.key.startsWith("kind:") }
        val liked = shown.filter { it.value >= 1.5f }.entries.sortedByDescending { it.value }.take(12).map { label(it.key) }
        val disliked = shown.filter { it.value <= -1.5f }.entries.sortedBy { it.value }.take(12).map { label(it.key) }
        return liked to disliked
    }
}
