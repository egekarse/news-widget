package com.ege.newswidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit

/** Saved article texts, so stories open on the subway with no signal. */
object TextCache {
    private fun dir(context: Context) = File(context.filesDir, "texts").apply { mkdirs() }
    private fun file(context: Context, link: String) = dir(context).resolve(link.hashCode().toUInt().toString() + ".txt")

    fun get(context: Context, a: Article): Pair<Article, ReadResult.Text>? = runCatching {
        val f = file(context, a.link)
        if (!f.exists()) return null
        val lines = f.readLines()
        val shown = decode(lines.first()).first()
        val blocks = lines.drop(1).mapNotNull {
            when {
                it.startsWith("P:") -> Block.Para(it.drop(2))
                it.startsWith("I:") -> Block.Img(it.drop(2))
                else -> null
            }
        }
        shown to ReadResult.Text(blocks)
    }.getOrNull()

    fun put(context: Context, original: Article, shown: Article, r: ReadResult.Text) {
        runCatching {
            val body = r.blocks.joinToString("\n") { b ->
                when (b) {
                    is Block.Para -> "P:" + b.text.replace('\n', ' ')
                    is Block.Img -> "I:" + b.url
                }
            }
            file(context, original.link).writeText(encode(listOf(shown)) + "\n" + body)
        }
    }

    fun has(context: Context, a: Article) = file(context, a.link).exists()

    fun cleanup(context: Context) {
        dir(context).listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3 * 86_400_000L }?.forEach { it.delete() }
    }
}

/** Downloads the top stories' texts on Wi-Fi, a few times a day. */
object Offline {
    private const val WORK = "offline"

    fun schedule(context: Context, on: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!on) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<OfflineWorker>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Right now, on any network: the "Download for offline" button. */
    fun now(context: Context) {
        val req = OneTimeWorkRequestBuilder<OfflineWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("offline_now", ExistingWorkPolicy.REPLACE, req)
    }
}

class OfflineWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        Feeds.custom = s.customMap()
        TextCache.cleanup(ctx)
        for (r in s.tabs().take(3)) {
            for (id in listOf("TOP", LATEST)) {
                val list = runCatching { Feeds.fetchTopic(r, topicOf(id)!!) }.getOrDefault(emptyList()).filter { s.shows(it) }
                for (story in Breaking.cluster(list, keepAll = true).take(15)) {
                    val a = story.first()
                    if (TextCache.has(ctx, a)) continue
                    val (shown, res) = runCatching { ArticleText.loadBest(a, story.drop(1), s.home) }.getOrNull() ?: continue
                    if (res is ReadResult.Text) TextCache.put(ctx, a, shown, res)
                }
            }
        }
        return Result.success()
    }
}
