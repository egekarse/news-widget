package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The morning briefing: a spoken run-through of the last 24 hours, made from what this person
 * follows (keywords, topics, their own outlets, updates on saved stories), ranked by what Pulse
 * learned they like, with the day's top national stories only where those leave room.
 *
 * It's made early (at the time they set), saved on the phone and read by the phone's own voice,
 * so it plays without a connection. Summaries come from the shared store; the few that nobody
 * has made yet are asked from Gemini in a single request, the rest use the article's own start.
 */
object Morning {
    private const val WORK = "morning"
    private const val CHANNEL = "morning"
    private const val NOTE_ID = 2100

    /** One spoken piece: the intro, a story, or the closing words. */
    data class Part(val title: String, val text: String, val link: String = "", val source: String = "")
    data class Script(val day: String, val parts: List<Part>, val minutes: Int, val stories: Int, val pos: Int)

    private fun file(ctx: Context) = File(ctx.filesDir, "morning.json")
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun load(ctx: Context): Script? = runCatching {
        val o = JSONObject(file(ctx).readText())
        val arr = o.getJSONArray("parts")
        Script(
            o.getString("day"),
            (0 until arr.length()).map { i ->
                arr.getJSONObject(i).let { Part(it.getString("t"), it.getString("x"), it.optString("l"), it.optString("s")) }
            },
            o.getInt("min"), o.getInt("n"), o.optInt("pos"),
        )
    }.getOrNull()

    /** Today's briefing, if it was made today. */
    fun todays(ctx: Context): Script? = load(ctx)?.takeIf { it.day == today() }

    private fun save(ctx: Context, s: Script) {
        val arr = JSONArray()
        s.parts.forEach { arr.put(JSONObject().put("t", it.title).put("x", it.text).put("l", it.link).put("s", it.source)) }
        file(ctx).writeText(JSONObject().put("day", s.day).put("parts", arr).put("min", s.minutes).put("n", s.stories).put("pos", s.pos).toString())
    }

    /** Where listening stopped, to carry on from there next time. */
    fun savePos(ctx: Context, pos: Int) {
        load(ctx)?.let { save(ctx, it.copy(pos = pos)) }
    }

    private class Pick(val a: Article, var weight: Float, val why: String, val label: String)

    /** Seconds the phone's voice takes for a text at the user's speed. */
    private fun seconds(text: String, speed: Int) = text.split(Regex("\\s+")).size / 2.4f * 100f / speed.coerceAtLeast(50)

    private fun spoken(bullets: String) = bullets.lines().map { it.trim().removePrefix("•").trim() }
        .filter { it.isNotBlank() }.joinToString(" ") { if (it.last() in ".!?") it else "$it." }

    /** Keyword for searching follow-ups to a saved story. */
    private fun followQuery(title: String) = Breaking.cleanTitle(title).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 4 }.take(5).joinToString(" ")

    suspend fun prepare(ctx: Context, s: AppSettings): Script? = withContext(Dispatchers.IO) {
        AiSummary.enabled = s.aiSummary
        Interests.load(ctx)
        val r = s.home
        val now = System.currentTimeMillis()
        val since = now - 24 * 3_600_000L
        val custom = s.customOutlets.mapNotNull { it.split('\t').getOrNull(1) }.toSet()
        val keywords = (s.topics.filter { it.startsWith("k:") }.map { it.removePrefix("k:") } + s.alertWords)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { Breaking.norm(it) }.take(6)
        val topicIds = s.topics.filter { !it.startsWith("k:") && it != "TOP" && it != LATEST }.take(8)

        val picks: List<Pick> = coroutineScope {
            val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<Pick>>>()
            keywords.forEach { k ->
                jobs += async { runCatching { Feeds.search(r, k, "1d") }.getOrDefault(emptyList()).take(4).map { Pick(it, 8f, "k", k) } }
            }
            s.saved.filter { it.time == 0L || it.time > now - 7 * 86_400_000L }.take(3).forEach { old ->
                jobs += async {
                    val q = followQuery(old.title)
                    if (q.isBlank()) emptyList() else runCatching { Feeds.search(r, q, "1d") }.getOrDefault(emptyList())
                        .filter { it.link != old.link && Breaking.sameStory(it, old) && it.time > old.time }
                        .take(1).map { Pick(it, 7f, "saved", "") }
                }
            }
            topicIds.forEach { id ->
                val t = topicOf(id) ?: return@forEach
                jobs += async { runCatching { Feeds.fetchTopic(r, t) }.getOrDefault(emptyList()).take(6).mapIndexed { i, a -> Pick(a, 4f - i * 0.3f, "topic", t.label(ctx)) } }
            }
            if (custom.isNotEmpty()) jobs += async {
                runCatching { Feeds.fetchLatest(r) }.getOrDefault(emptyList()).filter { it.source in custom }.take(8).map { Pick(it, 4f, "outlet", it.source) }
            }
            jobs += async {
                runCatching { Feeds.fetchTopic(r, topicOf("TOP")!!) }.getOrDefault(emptyList()).take(12).mapIndexed { i, a -> Pick(a, 2f - i * 0.1f, "top", "") }
            }
            jobs.awaitAll().flatten()
        }

        // One entry per story: the strongest reason wins, and many outlets on it adds a little.
        val groups = mutableListOf<MutableList<Pick>>()
        picks.filter { (it.a.time == 0L || it.a.time > since) && s.shows(it.a) }.forEach { p ->
            groups.firstOrNull { g -> g.any { it.a.link == p.a.link || Breaking.sameStory(it.a, p.a) } }?.add(p) ?: groups.add(mutableListOf(p))
        }
        val ranked = groups.map { g ->
            val best = g.maxBy { it.weight }
            val outlets = g.map { it.a.source }.distinct().size
            best.weight += (outlets - 1) * 0.4f + Interests.score(best.a).coerceIn(-3f, 3f)
            best
        }.sortedByDescending { it.weight }

        // Fill the time the user chose; each story is read as a headline and a short summary.
        val budget = s.morningMinutes * 60f
        val chosen = mutableListOf<Pair<Pick, String>>()
        val needAi = mutableListOf<Int>()
        val texts = mutableListOf<String>()
        var used = 25f
        for (batch in ranked.take(40).chunked(4)) {
            if (used >= budget || chosen.size >= 30) break
            val loaded = coroutineScope {
                batch.map { p ->
                    async {
                        val existing = AiSummary.existing(p.a.link)
                        val text = if (existing != null) "" else withTimeoutOrNull(9_000) {
                            runCatching { ArticleText.loadBest(p.a, emptyList(), r).second }.getOrNull()
                        }.let { res -> (res as? ReadResult.Text)?.paragraphs?.take(6)?.joinToString("\n").orEmpty() }
                        Triple(p, existing, text)
                    }
                }.awaitAll()
            }
            for ((p, existing, text) in loaded) {
                if (used >= budget || chosen.size >= 30) break
                // Without a summary: the feed's description or the article's first lines.
                val body = existing?.let { spoken(it) } ?: run {
                    val start = (listOf(p.a.summary) + text.lines()).map { it.trim() }.filter { it.length > 40 }
                        .distinct().joinToString(" ")
                    if (start.isBlank()) "" else start.take(420).substringBeforeLast(". ", start.take(420)).let { if (it.endsWith(".")) it else "$it." }
                }
                if (body.length < 40 && p.a.title.length < 20) continue
                if (existing == null && text.length >= 400) needAi += chosen.size
                chosen += p to body
                texts += text
                used += seconds(Breaking.cleanTitle(p.a.title) + " " + body, s.speechRate) + 3f
            }
        }
        if (chosen.isEmpty()) return@withContext null

        // Summaries for the stories nobody had summarised yet: one request, at most 8 stories.
        val ask = needAi.take(8)
        if (ask.isNotEmpty()) {
            val got = AiSummary.articles(ask.map { i -> AiSummary.Item(chosen[i].first.a.link, Breaking.cleanTitle(chosen[i].first.a.title), texts[i]) })
            ask.forEachIndexed { n, i -> got[n]?.let { chosen[i] = chosen[i].first to spoken(it) } }
        }

        val minutes = ((chosen.sumOf { (p, b) -> seconds(Breaking.cleanTitle(p.a.title) + " " + b, s.speechRate).toDouble() } + 40) / 60).toInt().coerceAtLeast(1)
        val date = SimpleDateFormat("d MMMM EEEE", Locale.getDefault()).format(Date())
        val parts = mutableListOf(Part(ctx.getString(R.string.morning), ctx.getString(R.string.morning_intro, date, chosen.size, minutes)))
        var lastLabel = ""
        val fillers = listOf(R.string.morning_next1, R.string.morning_next2, R.string.morning_next3)
        chosen.forEachIndexed { i, (p, body) ->
            val lead = when {
                p.why == "k" -> ctx.getString(R.string.morning_keyword, p.label)
                p.why == "saved" -> ctx.getString(R.string.morning_saved)
                p.why == "topic" && p.label != lastLabel -> ctx.getString(R.string.morning_topic, p.label)
                p.why == "top" && lastLabel != "top" -> ctx.getString(R.string.morning_top)
                i == 0 -> ""
                else -> ctx.getString(fillers[i % fillers.size])
            }
            lastLabel = if (p.why == "top") "top" else p.label
            val title = Breaking.cleanTitle(p.a.title).trimEnd('.')
            val head = if (p.a.source.isNotBlank()) ctx.getString(R.string.morning_source, p.a.source, title) else "$title."
            parts += Part(title, listOf(lead, head, body).filter { it.isNotBlank() }.joinToString(" "), p.a.link, p.a.source)
        }
        parts += Part(ctx.getString(R.string.morning), ctx.getString(R.string.morning_outro))
        // The natural Turkish voice: downloaded once, on Wi-Fi, so the briefing can use it.
        if (s.emaVoice && EmaVoice.unmetered(ctx)) runCatching { EmaVoice.ensure(ctx) }
        Script(today(), parts, minutes, chosen.size, 0).also { save(ctx, it) }
    }

    fun schedule(context: Context, s: AppSettings, afterCurrent: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        if (!s.morning) { wm.cancelUniqueWork(WORK); return }
        val req = OneTimeWorkRequestBuilder<MorningWorker>()
            .setInitialDelay(Digest.delayToNext(listOf(s.morningTime)), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniqueWork(WORK, if (afterCurrent) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, req)
    }

    /** Starts playing today's briefing, from where the user left off. */
    fun play(context: Context): Boolean {
        val sc = todays(context) ?: return false
        Briefing.startScript(context, sc.parts, if (sc.pos in 1 until sc.parts.size - 1) sc.pos else 0)
        return true
    }

    fun notifyReady(ctx: Context, sc: Script) {
        if (!Breaking.canNotify(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.morning), NotificationManager.IMPORTANCE_DEFAULT))
        val play = Intent(ctx, BriefingService::class.java).setAction(BriefingService.PLAY_MORNING)
        val playPi = if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(ctx, 41, play, PendingIntent.FLAG_IMMUTABLE)
        else PendingIntent.getService(ctx, 41, play, PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(
            ctx, 42, Intent(ctx, MainActivity::class.java).putExtra("morning", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.morning_ready))
            .setContentText(ctx.getString(R.string.morning_ready_text, sc.stories, sc.minutes))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.morning_listen), playPi).build())
            .setAutoCancel(true)
            .build()
        nm.notify(NOTE_ID, n)
    }

    fun clearNote(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID)
}

class MorningWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        if (!s.morning) return Result.success()
        val sc = runCatching { Morning.prepare(ctx, s) }.getOrNull()
        if (sc == null && runAttemptCount < 2) return Result.retry()
        sc?.let { Morning.notifyReady(ctx, it) }
        Morning.schedule(ctx, ctx.appStore.data.first().appSettings(), afterCurrent = true)
        return Result.success()
    }
}
