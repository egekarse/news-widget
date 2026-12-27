package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * "Öne çıkan": like Bundle's featured alert, the day's most widely carried story that has not gone out
 * as breaking news or in Günün Özeti. At most five a day, 09:00 to 22:00, an hour and a half apart.
 * Bundle picks from what its readers read most; Gözet uses Google's top stories, how many outlets carry
 * a story and the reader's own interests.
 */
object Highlights {
    private const val WORK = "highlights"
    internal const val CHANNEL = "highlights"
    // Five a day on the same bar as before: a fourth or fifth goes only as strong as the first three (Ege, Dec 27:
    // "Bizim ülkede 3 sınır biraz mütevazi").
    internal const val PER_DAY = 5
    // Two hours held Bahçeli's call back until 11:00 behind a 09:00 one; 90 minutes adds none to the replayed days (Dec 27).
    private const val GAP = 90 * 60_000L
    internal const val MIN_OUTLETS = 3
    private const val FRESH = 4 * 3_600_000L
    // A much bigger story still goes out when the day's ones are used up or the last went out recently: many
    // outlets in the last four hours, an hour after the last notification, at most two such a day. No word lists.
    // The fourth and fifth of a day need 6 or more outlets in the last four hours (Dec 27).
    internal const val LATE_OUTLETS = 6
    private const val AFTER_ALERT = 30 * 60_000L
    internal const val BIG_OUTLETS = 8
    internal const val BIG_EXTRA = 2
    private const val BIG_GAP = 3_600_000L

    // phone-only: the server build (server/) leaves this block out
    fun schedule(context: Context) {
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val req = PeriodicWorkRequestBuilder<HighlightWorker>(30, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    // end phone-only

    private fun today(times: List<Long>, now: Calendar): Int {
        val midnight = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return times.count { it >= midnight }
    }
    private fun awake(now: Calendar) = now.get(Calendar.HOUR_OF_DAY).let { it in 9..21 }

    /** Whether another ordinary one may go out now: an hour and a half after the last, half an hour after a breaking alert. */
    internal fun due(times: List<Long>, now: Calendar = Calendar.getInstance(), perDay: Int = PER_DAY,
                     alerts: List<Long> = emptyList()): Boolean =
        awake(now) && today(times, now) < perDay && times.none { now.timeInMillis - it in 0 until GAP } &&
            alerts.none { now.timeInMillis - it in 0 until AFTER_ALERT }

    /** The outlets an ordinary one needs in the last four hours now: more once three have gone out today. */
    internal fun minFresh(times: List<Long>, now: Calendar = Calendar.getInstance()) = if (today(times, now) >= 3) LATE_OUTLETS else 0

    /** Whether a much bigger story may still go out now (see [BIG_OUTLETS]): an hour after any notification. */
    internal fun bigDue(times: List<Long>, now: Calendar = Calendar.getInstance(), perDay: Int = PER_DAY,
                        others: List<Long> = emptyList()): Boolean =
        awake(now) && today(times, now) < perDay + BIG_EXTRA && (times + others).none { now.timeInMillis - it in 0 until BIG_GAP }

    /** Outlets that carried the story in the last four hours. */
    internal fun freshOutlets(e: Digest.Entry, now: Long) = Gundem.sourceCount(e.related.filter { now - it.time in 0..FRESH })

    /**
     * A disaster that put people at risk needs one outlet fewer to be the day's fourth or fifth (Ege, Dec 27: the
     * Antalya flood waited two hours for its sixth). An ordinary accident doesn't.
     */
    private fun atRisk(e: Digest.Entry) = e.related.count { AlertPriority.disaster(it.title) } >= 2

    /** The best story not yet sent in any notification, carried by several outlets in the last hours. */
    internal fun pick(ranked: List<Article>, s: AppSettings, now: Long = System.currentTimeMillis(),
                      preferences: NotificationPreferences = NotificationPreferences.NONE,
                      interest: (Article) -> Float = { 0f }, language: String = "tr", big: Boolean = false,
                      fresh: Int = 0): Digest.Entry? =
        // Bana Özel's interests lift stories the reader tends to read; ones they'd rather not see are skipped.
        Digest.choose(ranked, s, now, preferences, interest, language, highlight = true).firstOrNull { entry ->
            Gundem.sourceCount(entry.related) >= MIN_OUTLETS && entry.related.any { now - it.time in 0..FRESH } &&
                freshOutlets(entry, now) >= (if (big) BIG_OUTLETS else if (atRisk(entry)) fresh - 1 else fresh) &&
                (!s.personalize || interest(entry.article) > -2f)
        }

    // phone-only: the server build (server/) leaves this block out
    internal suspend fun post(context: Context, entry: Digest.Entry, feedback: Boolean = false) {
        val a = entry.article
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.highlights_title), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, a.link.hashCode(), OpenArticle.intent(context, a, reader = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // A whole headline or source sentence, never cut.
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.highlights))
            .setContentText(entry.line)
            .setStyle(Notification.BigTextStyle().bigText(entry.line))
            .setContentIntent(open)
            .setAutoCancel(true)
            .brand(context)
        context.postNotice(a.link.hashCode(), n, NoticeKind.HIGHLIGHT, listOf(a to entry.line), feedback)
    }
    // end phone-only
}

// phone-only: the server build (server/) leaves this block out

class HighlightWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!Decisions.current(ctx)) return Result.success()
        val s = ctx.appStore.data.first().appSettings()
        if (!s.onboarded || !s.highlights || !channelAllowed(ctx, Highlights.CHANNEL) ||
            !(Highlights.due(s.highlightTimes, alerts = s.alertTimes) || Highlights.bigDue(s.highlightTimes, others = s.alertTimes + s.lastDigestAt))) return Result.success()
        return try {
            // The news language's first edition (davranis.md, 1): English top stories for English readers.
            val region = s.home
            Feeds.custom = s.customMap()
            val ranked = Feeds.topWithOutlets(region)
            // Same lock as breaking alerts and the digest, so one story never goes out twice.
            Breaking.checking.withLock {
                val latest = ctx.appStore.data.first().appSettings()
                if (!latest.onboarded || !latest.highlights) return@withLock
                val ordinary = Highlights.due(latest.highlightTimes, alerts = latest.alertTimes)
                if (!ordinary && !Highlights.bigDue(latest.highlightTimes, others = latest.alertTimes + latest.lastDigestAt)) return@withLock
                Interests.enabled = latest.personalize
                if (latest.personalize) Interests.load(ctx)
                val entry = Highlights.pick(ranked, latest, preferences = ctx.notificationPreferences(latest.personalize), language = region.lang,
                    interest = Interests::score, big = !ordinary, fresh = Highlights.minFresh(latest.highlightTimes))
                    ?: return@withLock
                val now = System.currentTimeMillis()
                val keys = entry.related.flatMap(Breaking::alertKeys) + Breaking.norm(entry.line)
                // Shared with the digest's history: breaking alerts and Günün Özeti skip it from now on.
                ctx.editApp {
                    it.copy(digestSeen = it.digestSeen + keys.distinct(),
                        highlightTimes = (it.highlightTimes + now).filter { t -> now - t < 2 * 86_400_000L })
                }
                Highlights.post(ctx, entry, feedback = latest.personalize)
            }
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success()
        }
    }
}
// end phone-only
