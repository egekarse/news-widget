package com.ege.newswidget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val KEY_ID = "id"
private const val INVALID = AppWidgetManager.INVALID_APPWIDGET_ID

object Refresh {
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun now(context: Context, appWidgetId: Int = INVALID) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setInputData(workDataOf(KEY_ID to appWidgetId))
            .setConstraints(net)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("refresh_$appWidgetId", ExistingWorkPolicy.REPLACE, req)
    }

    fun schedule(context: Context) {
        // Every 30 minutes; UPDATE moves phones that had the hourly schedule onto this one.
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("refresh_hourly", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("refresh_hourly")
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Decisions.current(applicationContext)) return Result.success()
        val ctx = applicationContext
        val mgr = GlanceAppWidgetManager(ctx)
        val only = inputData.getInt(KEY_ID, INVALID)
        val ids = if (only != INVALID) listOf(mgr.getGlanceIdBy(only)) else mgr.getGlanceIds(NewsWidget::class.java)
        val app = ctx.appStore.data.first().appSettings()
        for (id in ids) {
            val s = getAppWidgetState(ctx, PreferencesGlanceStateDefinition, id).widgetSettings()
            val results = s.sections.associateWith { r ->
                runCatching { Feeds.fetchMix(r, s.topicsFor(r), s.count, app.international) {
                    it.source !in app.muted && !Classify.hidden(it, s.topics)
                } }
            }
            updateAppWidgetState(ctx, id) { p ->
                results.forEach { (r, res) -> res.getOrNull()?.let { p[Keys.items(r)] = encode(it) } }
                if (results.values.all { it.isSuccess }) {
                    p[Keys.updatedAt] = System.currentTimeMillis()
                    p.remove(Keys.error)
                } else {
                    p[Keys.error] = "offline"
                }
            }
            if (s.showThumbs) {
                val all = results.values.mapNotNull { it.getOrNull() }.flatten()
                withContext(Dispatchers.IO) { Thumbs.fetch(ctx, all, all.map { Thumbs.urlFor(it) }.toSet()) }
            }
            NewsWidget().update(ctx, id)
        }
        return Result.success()
    }
}
