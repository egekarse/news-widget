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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
        // Every 15 minutes, the shortest period Android allows; UPDATE moves phones on the older schedules onto it.
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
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
            val state = getAppWidgetState(ctx, PreferencesGlanceStateDefinition, id)
            val s = state.widgetSettings()
            if (s.forYou) { forYou(ctx, id, s, app, state, asked = only != INVALID); continue }
            // Countries are fetched side by side, so a widget with several takes as long as the slowest one.
            val results = coroutineScope {
                s.sections.map { r ->
                    r to async {
                        runCatching { Feeds.fetchMix(r, s.topicsFor(r), s.count, app.international) {
                            it.source !in app.muted && !Classify.hidden(it, s.topics) && !Gundem.foreign(it.title, r.lang)
                        } }
                    }
                }.associate { (r, job) -> r to job.await() }
            }
            updateAppWidgetState(ctx, id) { p ->
                results.forEach { (r, res) -> res.getOrNull()?.let { p[Keys.items(r)] = encode(it) } }
                p.remove(Keys.refreshing)
                if (results.values.all { it.isSuccess }) {
                    p[Keys.updatedAt] = System.currentTimeMillis()
                    p.remove(Keys.error)
                } else {
                    p[Keys.error] = "offline"
                }
            }
            // Show the new headlines and time at once; pictures follow when they have downloaded.
            NewsWidget().update(ctx, id)
            if (s.showThumbs) {
                val all = results.values.mapNotNull { it.getOrNull() }.flatten()
                withContext(Dispatchers.IO) { Thumbs.fetch(ctx, all, all.map { Thumbs.urlFor(it) }.toSet()) }
                NewsWidget().update(ctx, id)
            }
        }
        return Result.success()
    }

    /**
     * Bana Özel on the widget: the same feed as the app's, built on the phone from what the person follows and reads,
     * with hidden outlets and words left out. It asks many feeds, so a scheduled refresh rebuilds it once an hour;
     * a tap on refresh or a change in the widget's settings does it at once. Nothing to show: Gündem instead.
     */
    private suspend fun forYou(ctx: Context, id: androidx.glance.GlanceId, s: WidgetSettings, app: AppSettings,
                               state: androidx.datastore.preferences.core.Preferences, asked: Boolean) {
        val r = s.sections.first()
        val fresh = System.currentTimeMillis() - (state[Keys.updatedAt] ?: 0L) < 60 * 60_000L
        if (!asked && fresh && state[Keys.items(r)] != null) return
        val res = runCatching {
            // The feed lists each story with its other outlets behind it: one row per story, in the feed's order.
            val all = ForYou.build(ctx, app).filter { app.shows(it) && !Gundem.foreign(it.title, r.lang) }.distinctBy { it.link }
            val at = all.withIndex().associate { (i, a) -> a.link to i }
            Breaking.cluster(all, keepAll = true).map { g -> g.minBy { at.getValue(it.link) } }
                .sortedBy { at.getValue(it.link) }.take(s.count)
                .ifEmpty { Feeds.fetchMix(r, listOf("TOP"), s.count, app.international) { app.shows(it) } }
        }
        updateAppWidgetState(ctx, id) { p ->
            res.getOrNull()?.let { p[Keys.items(r)] = encode(it) }
            p.remove(Keys.refreshing)
            if (res.isSuccess) { p[Keys.updatedAt] = System.currentTimeMillis(); p.remove(Keys.error) } else p[Keys.error] = "offline"
        }
        NewsWidget().update(ctx, id)
        val list = res.getOrNull().orEmpty()
        if (s.showThumbs && list.isNotEmpty()) {
            withContext(Dispatchers.IO) { Thumbs.fetch(ctx, list, list.map { Thumbs.urlFor(it) }.toSet()) }
            NewsWidget().update(ctx, id)
        }
    }
}
