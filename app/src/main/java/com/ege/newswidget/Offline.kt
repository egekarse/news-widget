package com.ege.newswidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit

/** Saved article texts, so stories open on the subway with no signal. */
object TextCache {
    private fun dir(context: Context) = File(context.filesDir, "texts").apply { mkdirs() }
    private fun file(context: Context, link: String) = dir(context).resolve(AiSummary.key("text", link) + ".txt")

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
        if (blocks.none { it is Block.Para && it.text.isNotBlank() }) return null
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
            // Never expose a partially written story to a reader or player.
            val target = file(context, original.link)
            val tmp = File.createTempFile("article-", ".part", target.parentFile)
            try {
                tmp.writeText(encode(listOf(shown)) + "\n" + body)
                java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } finally {
                tmp.delete()
            }
        }
    }

    fun has(context: Context, a: Article) = file(context, a.link).length() > 0

    fun cleanup(context: Context, saved: List<Article>) {
        val keep = saved.map { file(context, it.link).name }.toSet()
        dir(context).listFiles()?.filter { it.name !in keep && System.currentTimeMillis() - it.lastModified() > 3 * 86_400_000L }?.forEach { it.delete() }
    }
}

/** Saved items are independent of the optional daily digest. */
object Offline {
    fun schedule(context: Context, s: AppSettings, afterCurrent: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("offline") // retire the old three-hour job
        if (!s.offlineAuto) { wm.cancelUniqueWork("daily_text"); return }
        val request = OneTimeWorkRequestBuilder<OfflineWorker>()
            .setInitialDelay(Digest.delayToNext(listOf(s.offlineTime)), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresStorageNotLow(true).build()).build()
        wm.enqueueUniqueWork("daily_text", if (afterCurrent) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, request)
    }

    fun saved(context: Context) {
        val req = OneTimeWorkRequestBuilder<OfflineWorker>()
            .setInputData(androidx.work.workDataOf("saved" to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true).build()).build()
        WorkManager.getInstance(context).enqueueUniqueWork("saved_text", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }
}

class OfflineWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Decisions.current(applicationContext)) return Result.success()
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        val savedOnly = inputData.getBoolean("saved", false)
        TextCache.cleanup(ctx, s.saved)
        if (!savedOnly && !s.offlineAuto) return Result.success()
        Feeds.custom = s.customMap()
        val groups = if (savedOnly) s.saved.filterNot { TextCache.has(ctx, it) }.map { listOf(it) }
        else {
            val list = runCatching { Feeds.topWithOutlets(s.home) }.getOrDefault(emptyList())
            Breaking.cluster(list.filter(s::shows), keepAll = true).take(10)
        }
        val ready = mutableListOf<Article>()
        var failed = false
        for (story in groups) {
            if (isStopped) return Result.success()
            val a = story.first()
            if (!TextCache.has(ctx, a)) {
                val loaded = runCatching { ArticleText.loadBest(a, story.drop(1), s.home) }.getOrNull()
                val text = loaded?.second as? ReadResult.Text
                if (loaded != null && text != null) TextCache.put(ctx, a, loaded.first, text)
                else if (loaded?.second !is ReadResult.Paywalled) failed = true
            }
            if (TextCache.has(ctx, a)) ready += a
        }
        if (savedOnly) return if (failed && runAttemptCount < 2) Result.retry() else Result.success()
        if (ready.isEmpty() && runAttemptCount < 2) return Result.retry()
        ctx.editApp { if (it.offlineAuto && it.offlineTime == s.offlineTime) it.copy(downloaded = ready) else it }
        val latest = ctx.appStore.data.first().appSettings()
        if (latest.offlineAuto && latest.offlineTime == s.offlineTime) Offline.schedule(ctx, latest, true)
        return Result.success()
    }
}
