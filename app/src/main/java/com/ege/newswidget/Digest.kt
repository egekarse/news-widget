package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** The top 3 stories at set times of day, e.g. 12:00 and 21:00. */
object Digest {
    private const val WORK = "digest"
    private const val CHANNEL = "digest"
    private const val GROUP = "digest"

    /** The country the phone is in, from the mobile network; the home country if unknown. */
    fun regionNow(context: Context, s: AppSettings): Region {
        s.digestRegion?.let { return it }
        val iso = runCatching { context.getSystemService(TelephonyManager::class.java)?.networkCountryIso }
            .getOrNull().orEmpty().uppercase()
        return Region.entries.firstOrNull { it != Region.WORLD && it.gl == iso } ?: s.home
    }

    fun delayToNext(times: List<Int>, now: Calendar = Calendar.getInstance()): Long {
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val next = times.sorted().firstOrNull { it > nowMin } ?: (times.min() + 24 * 60)
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, next)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
    }

    fun schedule(context: Context, s: AppSettings, afterCurrent: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        if (!s.digest || s.digestTimes.isEmpty()) { wm.cancelUniqueWork(WORK); return }
        val req = OneTimeWorkRequestBuilder<DigestWorker>()
            .setInitialDelay(delayToNext(s.digestTimes), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniqueWork(WORK, if (afterCurrent) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, req)
    }

    /** One notification, a line for each story that says the news itself. Posts up to three of [stories] and returns the ones it used. */
    suspend fun post(context: Context, region: Region, stories: List<Article>, home: Region = region): List<Article> {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.digest), NotificationManager.IMPORTANCE_DEFAULT)
        )
        fun open(i: Intent, code: Int) = PendingIntent.getActivity(
            context, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Older versions posted each story on its own; clear those.
        (2001..2003).forEach { nm.cancel(it) }
        // All the digest's gists in one request to Gemini; stories already summarised come from the shared store.
        // Each line is a short whole sentence, so the three read tidily and nothing is cut.
        val texts = stories.map { Breaking.gistText(it, home) }
        val ai = AiSummary.oneLines(stories.mapIndexed { i, a -> AiSummary.Item(a.link, Breaking.cleanTitle(a.title), texts[i]) }, short = true)
        val max = AiSummary.SHORT_MAX
        val short = stories.indices.map { i ->
            val title = Breaking.cleanTitle(stories[i].title)
            ai[i] ?: Breaking.bestSentence(stories[i], texts[i], max).ifBlank { title.takeIf { it.length <= max }.orEmpty() }
        }
        // Stories with a short line come first; only if too few have one does a longer line fill in.
        val order = stories.indices.sortedBy { if (short[it].isBlank()) 1 else 0 }.take(3).sorted()
        val lines = order.map { i ->
            short[i].ifBlank { Breaking.cleanTitle(stories[i].title) }
        }
        val body = bulleted(lines)
        nm.notify(
            2000,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setSubText(context.getString(R.string.digest_title, context.getString(region.labelRes)))
                .setContentText(lines.first())
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(open(Intent(context, MainActivity::class.java), 2000))
                .setAutoCancel(true)
                .build(),
        )
        return order.map { stories[it] }
    }
}

/**
 * Each story as its own bulleted paragraph: a wrapped line starts under the text, not under the bullet,
 * and a small gap sits between stories, so they don't run together.
 */
fun bulleted(lines: List<String>): CharSequence {
    val out = android.text.SpannableStringBuilder()
    lines.forEachIndexed { i, line ->
        if (i > 0) {
            val gap = out.length
            out.append("\n\n")
            out.setSpan(android.text.style.RelativeSizeSpan(0.35f), gap + 1, gap + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val start = out.length
        out.append(line)
        out.setSpan(android.text.style.BulletSpan(24), start, out.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return out
}

class DigestWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        AiSummary.enabled = s.aiSummary
        if (!s.digest) return Result.success()
        try {
            val region = Digest.regionNow(ctx, s)
            val top = Feeds.fetchTopic(region, topicOf("TOP")!!)
            val seen = s.digestSeen.toHashSet()
            val unseen = top.filter { s.shows(it) && Breaking.norm(it.title) !in seen }
            // Prefer stories that broke since the last digest, then fill from the rest of the top list.
            val since = s.lastDigestAt - 30 * 60_000L
            val pick = (unseen.filter { s.lastDigestAt == 0L || it.time == 0L || it.time > since } + unseen)
                .distinctBy { it.link }.take(5)
            val shown = if (pick.isNotEmpty() && Breaking.canNotify(ctx)) Digest.post(ctx, region, pick, s.home) else emptyList()
            ctx.editApp {
                it.copy(lastDigestAt = System.currentTimeMillis(), digestSeen = it.digestSeen + shown.map { a -> Breaking.norm(a.title) })
            }
        } catch (e: Exception) {
            if (runAttemptCount < 3) return Result.retry()
        }
        Digest.schedule(ctx, ctx.appStore.data.first().appSettings(), afterCurrent = true)
        return Result.success()
    }
}
