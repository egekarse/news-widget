package com.ege.newswidget

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.concurrent.TimeUnit

object Breaking {
    private const val CHANNEL = "breaking"
    private const val WORK = "breaking_news"
    private const val HOUR = 3_600_000L

    /** Words outlets put in front of breaking headlines, in each supported language. */
    private val MARKERS = listOf(
        "son dakika", "breaking", "última hora", "ultima hora", "eilmeldung",
        "dernière minute", "derniere minute", "ultim'ora", "ultimora",
    )

    private val STOP = setOf(
        "with", "from", "that", "this", "have", "after", "over", "about", "will", "says", "said", "into", "their",
        "more", "than", "been", "were", "what", "when", "where", "which", "while", "amid", "news", "live",
        "için", "olan", "daha", "sonra", "ilgili", "yeni", "açıklama", "nedeniyle", "kadar", "gibi", "oldu", "büyük",
        "para", "como", "este", "esta", "sobre", "tras", "pero", "desde", "entre", "años",
        "nach", "eine", "einen", "nicht", "über", "sich", "wird",
        "pour", "dans", "avec", "sont", "après", "plus",
        "della", "dopo", "sono", "alla", "nella", "anche",
    )

    fun norm(s: String) = s.replace('İ', 'i').lowercase(Locale.ROOT)

    fun isMarked(title: String) = norm(title).let { t -> MARKERS.any { t.contains(it) } }

    /** Main words of a headline, cut to 6 letters so "Erdoğan'ın" and "Erdoğan" match. */
    private fun words(title: String) = norm(title).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 4 && it !in STOP }.map { it.take(6) }.toSet()

    /** Whether two headlines look like the same story. */
    fun sameStory(a: Article, b: Article): Boolean {
        val wa = words(a.title); val wb = words(b.title)
        return wa.size >= 2 && wb.size >= 2 && similar(wa, wb)
    }

    private fun similar(a: Set<String>, b: Set<String>): Boolean {
        val shared = a.intersect(b).size
        return shared >= 3 || (shared >= 2 && shared.toDouble() / (a + b).size >= 0.25)
    }

    /** Groups headlines that look like the same story, in order. With keepAll, odd ones stand alone. */
    fun cluster(items: List<Article>, keepAll: Boolean = false): List<List<Article>> {
        val groups = mutableListOf<MutableList<Pair<Article, Set<String>>>>()
        for (a in items) {
            val w = words(a.title)
            if (w.size < 2) { if (keepAll) groups += mutableListOf(a to w); continue }
            val g = groups.firstOrNull { grp -> grp.any { it.second.size >= 2 && similar(w, it.second) } }
            if (g != null) g += a to w else groups += mutableListOf(a to w)
        }
        return groups.map { g -> g.map { it.first } }
    }

    /** Breaking stories in one country: marked as breaking, or run by many outlets within the hour. */
    suspend fun find(r: Region, s: AppSettings, now: Long): List<List<Article>> {
        val top = runCatching { Feeds.fetchTopic(r, topicOf("TOP")!!) }.getOrDefault(emptyList())
        val outlets = runCatching { Feeds.fetchLatest(r) }.getOrDefault(emptyList()).filter { s.shows(it) }
        // Many outlets label everyday stories "son dakika", so a label alone isn't enough:
        // the story must also be new and run by at least two outlets.
        val marked = cluster((top + outlets).filter { it.time == 0L || now - it.time < 2 * HOUR })
            .filter { c ->
                c.any { isMarked(it.title) && (it.time == 0L || now - it.time < HOUR) } &&
                    c.map { it.source }.filter { it.isNotBlank() }.distinct().size >= 2
            }
            .map { c -> c.sortedBy { it.time } }
        val widely = cluster(outlets.filter { it.time > 0 && now - it.time < HOUR })
            .filter { c -> c.map { it.source }.distinct().size >= s.sensitivity.outlets }
            .map { c -> c.sortedBy { it.time } }
        val words = s.alertWords.flatMap { w ->
            runCatching { Feeds.search(r, "\"$w\"", "1h") }.getOrDefault(emptyList())
                .filter { norm(it.title).contains(norm(w)) }.take(2).map { listOf(it) }
        }
        return widely + marked + words
    }

    fun schedule(context: Context) {
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val req = PeriodicWorkRequestBuilder<BreakingWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(context: Context, story: List<Article>) {
        val a = story.first()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.breaking_news), NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, a.link.hashCode(), OpenArticle.intent(context, a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val outlets = story.map { it.source }.filter { it.isNotBlank() }.distinct().size
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.breaking_news) + if (a.source.isNotBlank()) " · ${a.source}" else "")
            .setContentText(a.title)
            .setStyle(Notification.BigTextStyle().bigText(a.title))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setWhen(if (a.time > 0) a.time else System.currentTimeMillis())
            .setShowWhen(true)
            .apply { if (outlets > 1) setSubText(context.getString(R.string.outlets_count, outlets)) }
            .build()
        nm.notify(a.link.hashCode(), n)
    }
}

class BreakingWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        Feeds.custom = s.customMap()
        if (!s.breaking || !Breaking.canNotify(ctx)) return Result.success()
        val now = System.currentTimeMillis()
        val seen = s.notified.toHashSet()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val quiet = s.quietNights && (hour >= 23 || hour < 7)
        val fresh = mutableListOf<List<Article>>()
        for (r in s.breakingRegions) {
            for (story in Breaking.find(r, s, now)) {
                val keys = story.map { Breaking.norm(it.title) }
                if (keys.none { it in seen }) {
                    fresh += story
                    seen += keys
                }
            }
        }
        // A burst of stories at once is rarely all breaking: send the three newest.
        // At night stories are only marked as seen, so the morning doesn't start with old alerts.
        if (!quiet) {
            val most = if (s.sensitivity == Sensitivity.HIGH) 3 else 2
            fresh.sortedByDescending { it.maxOf { a -> a.time } }.take(most).forEach { Breaking.notify(ctx, it) }
        }
        if (fresh.isNotEmpty()) {
            ctx.editApp { it.copy(notified = it.notified + fresh.flatten().map { a -> Breaking.norm(a.title) }) }
        }
        return Result.success()
    }
}
