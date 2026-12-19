package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.telephony.TelephonyManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** The top 3 stories at set times of day, e.g. 12:00 and 21:00. */
object Digest {
    private const val WORK = "digest"
    private const val CHANNEL = "digest"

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

    internal data class Entry(val article: Article, val line: String, val related: List<Article>)

    /** Keep Gündem order within each tier. Use source text only, never a generated status or placeholder. */
    internal fun choose(ranked: List<Article>, s: AppSettings, now: Long = System.currentTimeMillis()): List<Entry> {
        val seen = (s.digestSeen + s.notified).toHashSet()
        val recent = Breaking.recentStories(s)
        val since = maxOf(now - 12 * 3600_000L, s.lastDigestAt - 30 * 60_000L)
        val groups = Breaking.cluster(ranked.filter { a ->
            a.link.isNotBlank() && a.time in (now - 24 * 3600_000L)..(now + 15 * 60_000L) && s.shows(a)
        }, keepAll = true)
        val entries = groups.mapNotNull { group ->
            if (group.any { a -> Breaking.alertKeys(a).any { it in seen } }) return@mapNotNull null
            if (group.any { a ->
                val words = Breaking.words(Breaking.cleanTitle(a.title))
                recent.any { Breaking.sameStory(words, it) }
            }) return@mapNotNull null
            val headline = group.mapNotNull { a ->
                val line = Breaking.cleanTitle(a.title)
                if (line.length in 12..95 && Breaking.usableLine(line)) Entry(a, line, group) else null
            }.minByOrNull { if (it.line.length <= 70) 0 else 1 }
            headline ?: group.firstNotNullOfOrNull { a ->
                val line = Breaking.bestSentence(a, a.summary)
                if (line.isBlank() || !s.shows(a.copy(title = line))) null else Entry(a, line, group)
            }
        }
        return entries.filterNot { Breaking.norm(it.line) in seen }.map { entry ->
            val fresh = entry.related.any { it.time > since }
            val coverage = entry.related.size.coerceAtMost(6) // Gündem already collapsed publisher aliases.
            val variants = entry.related.distinctBy { Breaking.norm(Breaking.cleanTitle(it.title)) }.size.coerceAtMost(3)
            val relevance = when {
                coverage > 1 && Gundem.publicOutcome(entry.line) -> 5
                Gundem.highImpact(entry.line) -> 1
                else -> 0
            }
            val score = (if (fresh) 6 else 0) + coverage + variants + relevance
            score to entry
        }.sortedByDescending { it.first }.map { it.second }.distinctBy { Breaking.norm(it.line) }.take(3)
    }

    internal fun post(context: Context, region: Region, entries: List<Entry>) {
        if (entries.isEmpty()) return
        val lines = entries.map { it.line }
        val first = entries.first().article
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.digest), NotificationManager.IMPORTANCE_DEFAULT)
        )
        (2001..2003).forEach { nm.cancel(it) }
        val turkish = region == Region.TURKIYE || region == Region.KKTC
        val body = bulleted(if (turkish) lines.map(::hyphenate) else lines)
        val big = android.widget.RemoteViews(context.packageName, R.layout.digest_big).apply {
            setTextViewText(R.id.digest_text, body)
        }
        nm.notify(
            2000,
            Notification.Builder(context, "digest")
                .setSmallIcon(R.drawable.ic_notification)
                .setSubText(if (lines.size == 3) context.getString(R.string.digest_title, context.getString(region.labelRes))
                        else context.getString(R.string.digest))
                .setContentText(lines.first())
                .setStyle(Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(big)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, 2000, OpenArticle.intent(context, first, reader = true),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setAutoCancel(true)
                .build(),
        )
    }
}

/**
 * Marks where a long Turkish word may be split, between syllables (a soft hyphen before a consonant that
 * starts the next syllable), so a long name wraps as "Oosterwol-de'nin" instead of leaving a gap.
 */
fun hyphenate(text: String): String = text.split(' ').joinToString(" ") { w ->
    if (w.length < 9) return@joinToString w
    val vowels = "aeıioöuüâîûAEIİOÖUÜ"
    val b = StringBuilder()
    for (i in w.indices) {
        val next = w.getOrNull(i + 1)
        // A break before w[i] when w[i] is a consonant followed by a vowel, at least 2 letters in and 3 from the end.
        if (i >= 2 && i <= w.length - 3 && w[i].isLetter() && w[i] !in vowels && next != null && next in vowels &&
            w.substring(0, i).any { it in vowels } && w[i - 1].isLetter()
        ) b.append('\u00AD')
        b.append(w[i])
    }
    b.toString()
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
        if (!s.digest || !s.onboarded) return Result.success()
        try {
            val region = Digest.regionNow(ctx, s)
            Feeds.custom = s.customMap()
            val ranked = Feeds.topWithOutlets(region)
            // A breaking scan may finish while the feeds are downloading. Check the latest history
            // under the same lock, without holding up a breaking alert for network work here.
            Breaking.checking.withLock {
                val latest = ctx.appStore.data.first().appSettings()
                if (!latest.digest || !latest.onboarded || !Breaking.canNotify(ctx) ||
                    Digest.regionNow(ctx, latest) != region) return@withLock
                val entries = Digest.choose(ranked, latest)
                if (entries.isNotEmpty()) {
                    val keys = entries.flatMap { it.related }.flatMap(Breaking::alertKeys) +
                        entries.map { Breaking.norm(it.line) }
                    ctx.editApp { it.copy(lastDigestAt = System.currentTimeMillis(), digestSeen = it.digestSeen + keys.distinct()) }
                    Digest.post(ctx, region, entries)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) return Result.retry()
        }
        Digest.schedule(ctx, ctx.appStore.data.first().appSettings(), afterCurrent = true)
        return Result.success()
    }
}
